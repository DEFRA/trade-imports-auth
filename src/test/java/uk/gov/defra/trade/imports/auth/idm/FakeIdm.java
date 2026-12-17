package uk.gov.defra.trade.imports.auth.idm;

import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKMatcher;
import com.nimbusds.jose.jwk.JWKSelector;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import java.net.URI;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

final class FakeIdm {

  static final URI DISCOVERY_URL = URI.create("http://idm.test/discovery");
  static final URI KEYS_URL = URI.create("http://idm.test/keys");
  static final IdmDiscovery.Document KEYS_ONLY_DOCUMENT =
      new IdmDiscovery.Document(null, null, null, KEYS_URL);
  private static final String CLIENT_ID = "client-1";
  private static final String CLIENT_SECRET = "client-secret-1";
  private static final String SERVICE_ID = "service-1";
  private static final String POLICY = "b2c_1a_signupsignin";
  private static final URI REDIRECT_URL = URI.create("http://localhost:3004/auth/next/callback");

  record Answering(MockRestServiceServer server, RestClient restClient) {}

  private FakeIdm() {}

  static Answering answering(URI url, ExpectedCount count, String body) {
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    server.expect(count, requestTo(url)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
    return new Answering(server, builder.build());
  }

  static Answering answeringInTurn(URI url, String... bodies) {
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    for (String body : bodies) {
      server.expect(once(), requestTo(url)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
    }
    return new Answering(server, builder.build());
  }

  static IdmProperties idmSettingsKeepingMetadataFor(Duration metadataCacheTtl) {
    return idmSettingsWith(null, metadataCacheTtl);
  }

  static IdmProperties idmSettingsWithBrowserFacingOrigin(URI browserFacingOrigin) {
    return idmSettingsWith(browserFacingOrigin, Duration.ofMinutes(5));
  }

  static Map<String, String> idmSettingsAsConfiguration(String browserFacingOrigin) {
    Map<String, String> settings = new HashMap<>();
    settings.put("idm.discovery-url", DISCOVERY_URL.toString());
    settings.put("idm.browser-facing-origin", browserFacingOrigin);
    settings.put("idm.client-id", CLIENT_ID);
    settings.put("idm.client-secret", CLIENT_SECRET);
    settings.put("idm.service-id", SERVICE_ID);
    settings.put("idm.policy", POLICY);
    settings.put("idm.redirect-url", REDIRECT_URL.toString());
    settings.put("idm.metadata-cache-ttl", "PT5M");
    return settings;
  }

  private static IdmProperties idmSettingsWith(URI browserFacingOrigin, Duration metadataCacheTtl) {
    return new IdmProperties(
        DISCOVERY_URL,
        browserFacingOrigin,
        CLIENT_ID,
        CLIENT_SECRET,
        SERVICE_ID,
        POLICY,
        REDIRECT_URL,
        metadataCacheTtl);
  }

  static RSAKey keyNamed(String keyId) throws JOSEException {
    return new RSAKeyGenerator(2048).keyID(keyId).generate().toPublicJWK();
  }

  static JWKSelector selecting(String keyId) {
    return new JWKSelector(new JWKMatcher.Builder().keyID(keyId).build());
  }
}
