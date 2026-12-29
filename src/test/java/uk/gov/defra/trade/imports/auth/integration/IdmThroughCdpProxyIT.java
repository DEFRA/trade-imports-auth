package uk.gov.defra.trade.imports.auth.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.URI;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import java.util.List;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockserver.client.MockServerClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.mockserver.MockServerContainer;
import uk.gov.defra.trade.imports.auth.testsupport.ContainerImages;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
@DirtiesContext
class IdmThroughCdpProxyIT {

  private static final String IDM_TLS_HOST = "idm.cdp-path.test";
  private static final int IDM_PORT = 1080;
  private static final int SQUID_PORT = 3128;
  private static final String IDM_ENDPOINT = "https://" + IDM_TLS_HOST + ":" + IDM_PORT;
  private static final String MOCK_SERVER_CA =
      "/org/mockserver/socket/CertificateAuthorityCertificate.pem";

  private static final Network NETWORK = Network.newNetwork();

  @SuppressWarnings("resource")
  private static final MockServerContainer IDM =
      new MockServerContainer(ContainerImages.mockServerOfClientRelease())
          .withNetwork(NETWORK)
          .withNetworkAliases(IDM_TLS_HOST)
          .withEnv("MOCKSERVER_SSL_SUBJECT_ALTERNATIVE_NAME_DOMAINS", IDM_TLS_HOST);

  @SuppressWarnings("resource")
  private static final GenericContainer<?> SQUID =
      new GenericContainer<>(ContainerImages.named("squid"))
          .withNetwork(NETWORK)
          .withExposedPorts(SQUID_PORT)
          .withCopyToContainer(Transferable.of("""
              http_port 3128
              http_access allow all
              cache deny all
              access_log stdio:/var/log/squid/access.log
              read_timeout 2 seconds
              """), "/etc/squid/squid.conf")
          .waitingFor(Wait.forLogMessage(".*Accepting HTTP Socket connections.*", 1));

  private static final SSLContext JVM_DEFAULT_SSL_CONTEXT = jvmDefaultSslContext();

  @Autowired private MockMvc mockMvc;

  static {
    Startables.deepStart(IDM, SQUID).join();
    SSLContext.setDefault(trustingOnly(MOCK_SERVER_CA));
  }

  @DynamicPropertySource
  static void registerCdpIdmPath(DynamicPropertyRegistry registry) {
    registry.add("idm.discovery-url", () -> IDM_ENDPOINT + IdmStub.DISCOVERY_PATH);
    registry.add("idm.client-id", () -> IdmStub.CLIENT_ID);
    registry.add("idm.client-secret", () -> IdmStub.CLIENT_SECRET);
    registry.add("spring.data.mongodb.uri", IntegrationBase.MONGO_CONTAINER::getReplicaSetUrl);
    registry.add("HTTP_PROXY",
        () -> "http://%s:%d".formatted(SQUID.getHost(), SQUID.getMappedPort(SQUID_PORT)));
  }

  @AfterAll
  static void restoreJvmDefaultSslContext() {
    SSLContext.setDefault(JVM_DEFAULT_SSL_CONTEXT);
  }

  @BeforeEach
  void serveIdmDiscovery() {
    MockServerClient idmClient = new MockServerClient(IDM.getHost(), IDM.getServerPort());
    idmClient.reset();
    new IdmStub(idmClient, IDM_ENDPOINT).serveDiscoveryAndKeys();
  }

  @Test
  void startup_withHttpProxySet_leavesTheJvmWideProxySettingsUnset() {
    assertThat(List.of("http.proxyHost", "http.proxyPort", "https.proxyHost", "https.proxyPort"))
        .allSatisfy(property -> assertThat(System.getProperty(property)).as(property).isNull());
    assertThat(ProxySelector.getDefault().select(URI.create(IDM_ENDPOINT)))
        .containsExactly(Proxy.NO_PROXY);
  }

  @Test
  void begin_shouldReadIdmsDiscoveryDocumentOverHttpsThroughTheProxy() throws Exception {
    long tunnelsBefore = tunnelsToIdm();

    mockMvc
        .perform(
            post("/sign-ins").contentType(MediaType.APPLICATION_JSON).content("{\"returnPath\":\"/\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.authorizeUrl").value(
            containsString(IdmStub.AUTHORIZE_PATH)));

    await().atMost(Duration.ofSeconds(30))
        .untilAsserted(() -> assertThat(tunnelsToIdm()).isGreaterThan(tunnelsBefore));
  }

  private static long tunnelsToIdm() throws IOException, InterruptedException {
    return SQUID.execInContainer("cat", "/var/log/squid/access.log").getStdout().lines()
        .filter(line -> line.contains("TCP_TUNNEL/200")
            && line.contains("CONNECT " + IDM_TLS_HOST + ":" + IDM_PORT))
        .count();
  }

  private static SSLContext jvmDefaultSslContext() {
    try {
      return SSLContext.getDefault();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private static SSLContext trustingOnly(String caResource) {
    try (InputStream caPem = IdmThroughCdpProxyIT.class.getResourceAsStream(caResource)) {
      KeyStore trustStore = KeyStore.getInstance("PKCS12");
      trustStore.load(null, null);
      trustStore.setCertificateEntry(
          "mockserver-ca", CertificateFactory.getInstance("X.509").generateCertificate(caPem));
      TrustManagerFactory trustManagers =
          TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
      trustManagers.init(trustStore);
      SSLContext context = SSLContext.getInstance("TLS");
      context.init(null, trustManagers.getTrustManagers(), null);
      return context;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }
}
