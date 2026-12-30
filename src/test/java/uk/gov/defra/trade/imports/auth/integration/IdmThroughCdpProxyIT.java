package uk.gov.defra.trade.imports.auth.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import uk.gov.defra.trade.imports.auth.idm.IdmDiscovery;
import uk.gov.defra.trade.imports.auth.idm.IdmUnusable;
import uk.gov.defra.trade.imports.auth.testsupport.ContainerImages;

@SpringBootTest
@ActiveProfiles("integration-test")
@DirtiesContext
class IdmThroughCdpProxyIT {

  private static final String UNREACHABLE_IDM_HOST = "idm.invalid";
  private static final int SQUID_PORT = 3128;
  private static final String ACCESS_LOG = "/var/log/squid/access.log";

  @SuppressWarnings("resource")
  private static final GenericContainer<?> SQUID =
      new GenericContainer<>(ContainerImages.named("squid"))
          .withExposedPorts(SQUID_PORT)
          .withCopyToContainer(Transferable.of("""
              http_port %d
              http_access allow all
              cache deny all
              access_log stdio:%s
              """.formatted(SQUID_PORT, ACCESS_LOG)), "/etc/squid/squid.conf")
          .waitingFor(Wait.forListeningPort());

  static {
    SQUID.start();
  }

  @DynamicPropertySource
  static void registerCdpIdmPath(DynamicPropertyRegistry registry) {
    registry.add("idm.discovery-url",
        () -> "https://" + UNREACHABLE_IDM_HOST + IdmStub.DISCOVERY_PATH);
    registry.add("idm.client-id", () -> IdmStub.CLIENT_ID);
    registry.add("idm.client-secret", () -> IdmStub.CLIENT_SECRET);
    registry.add("spring.data.mongodb.uri", IntegrationBase.MONGO_CONTAINER::getReplicaSetUrl);
    registry.add("HTTP_PROXY",
        () -> "http://%s:%d".formatted(SQUID.getHost(), SQUID.getMappedPort(SQUID_PORT)));
  }

  @Autowired private IdmDiscovery idmDiscovery;

  @Test
  void startup_withHttpProxySet_leavesTheJvmWideProxySettingsUnset() {
    assertThat(List.of("http.proxyHost", "http.proxyPort", "https.proxyHost", "https.proxyPort"))
        .allSatisfy(property -> assertThat(System.getProperty(property)).as(property).isNull());
    assertThat(ProxySelector.getDefault().select(URI.create("https://" + UNREACHABLE_IDM_HOST)))
        .containsExactly(Proxy.NO_PROXY);
  }

  @Test
  void document_shouldOpenAConnectTunnelToIdmThroughTheProxy() {
    assertThatThrownBy(() -> idmDiscovery.document()).isInstanceOf(IdmUnusable.class);

    await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
        assertThat(squidAccessLog())
            .anyMatch(line -> line.contains("CONNECT " + UNREACHABLE_IDM_HOST + ":443")));
  }

  private static List<String> squidAccessLog() throws IOException, InterruptedException {
    return SQUID.execInContainer("cat", ACCESS_LOG).getStdout().lines().toList();
  }
}
