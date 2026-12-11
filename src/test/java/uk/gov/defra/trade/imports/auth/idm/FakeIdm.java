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
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

final class FakeIdm {

  static final URI DISCOVERY_URL = URI.create("http://idm.test/discovery");
  static final URI KEYS_URL = URI.create("http://idm.test/keys");
  static final IdmDiscovery.Document KEYS_ONLY_DOCUMENT =
      new IdmDiscovery.Document("i", null, null, KEYS_URL);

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
    return new IdmProperties(
        DISCOVERY_URL,
        null,
        "client-1",
        "client-secret-1",
        "service-1",
        "b2c_1a_signupsignin",
        URI.create("http://localhost:3004/auth/next/callback"),
        metadataCacheTtl);
  }

  static RSAKey keyNamed(String keyId) throws JOSEException {
    return new RSAKeyGenerator(2048).keyID(keyId).generate().toPublicJWK();
  }

  static JWKSelector selecting(String keyId) {
    return new JWKSelector(new JWKMatcher.Builder().keyID(keyId).build());
  }
}
