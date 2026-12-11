package uk.gov.defra.trade.imports.auth.idm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.twice;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKMatcher;
import com.nimbusds.jose.jwk.JWKSelector;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class IdmMetadataCacheTest {

  private static final URI DISCOVERY_URL = URI.create("http://idm.test/discovery");
  private static final URI KEYS_URL = URI.create("http://idm.test/keys");
  private static final String DOCUMENT =
      """
      {"issuer":"http://idm.test","authorization_endpoint":"http://idm.test/authorize",
       "token_endpoint":"http://idm.test/token","jwks_uri":"http://idm.test/keys"}""";

  private static IdmProperties idmKeptFor(Duration lifetime) {
    return new IdmProperties(
        DISCOVERY_URL,
        Optional.empty(),
        "client-1",
        "client-secret-1",
        "service-1",
        "b2c_1a_signupsignin",
        URI.create("http://localhost:3004/auth/next/callback"),
        lifetime);
  }

  private record Idm(MockRestServiceServer server, RestClient restClient) {}

  private static Idm idmAnswering(URI url, String body, ExpectedCount count) {
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    server
        .expect(count, requestTo(url))
        .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
    return new Idm(server, builder.build());
  }

  @Test
  void document_fetchesOnceWhileTheDocumentKeptIsFresh() {
    Idm idm = idmAnswering(DISCOVERY_URL, DOCUMENT, once());
    IdmDiscovery discovery = new IdmDiscovery(idm.restClient(), idmKeptFor(Duration.ofMinutes(5)));

    IdmDiscovery.Document first = discovery.document();
    IdmDiscovery.Document second = discovery.document();

    idm.server().verify();
    assertThat(second).isEqualTo(first);
  }

  @Test
  void document_fetchesAgainWhenNothingIsKept() {
    Idm idm = idmAnswering(DISCOVERY_URL, DOCUMENT, twice());
    IdmDiscovery discovery = new IdmDiscovery(idm.restClient(), idmKeptFor(Duration.ZERO));

    discovery.document();
    discovery.document();

    idm.server().verify();
  }

  @Test
  void keys_fetchesOnceWhileTheKeySetKeptIsFresh() throws Exception {
    Idm idm = idmAnswering(KEYS_URL, new JWKSet(keyNamed("key-1")).toString(), once());
    IdmKeys keys = new IdmKeys(idm.restClient(), idmKeptFor(Duration.ofMinutes(5)));
    IdmDiscovery.Document document = new IdmDiscovery.Document("i", null, null, KEYS_URL);

    keys.keys(document);
    keys.keys(document);

    idm.server().verify();
  }

  private static RSAKey keyNamed(String keyId) throws JOSEException {
    return new RSAKeyGenerator(2048).keyID(keyId).generate().toPublicJWK();
  }

  private static JWKSelector selecting(String keyId) {
    return new JWKSelector(new JWKMatcher.Builder().keyID(keyId).build());
  }

  @Test
  void source_fetchesTheKeySetAgainOnceWhenTheKeptSetHoldsNoKeyTheTokenAsksFor()
      throws Exception {
    RSAKey before = keyNamed("key-before");
    RSAKey after = keyNamed("key-after");
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    server
        .expect(once(), requestTo(KEYS_URL))
        .andRespond(withSuccess(new JWKSet(before).toString(), MediaType.APPLICATION_JSON));
    server
        .expect(once(), requestTo(KEYS_URL))
        .andRespond(withSuccess(new JWKSet(after).toString(), MediaType.APPLICATION_JSON));
    IdmKeys keys = new IdmKeys(builder.build(), idmKeptFor(Duration.ofMinutes(5)));
    IdmDiscovery.Document document = new IdmDiscovery.Document("i", null, null, KEYS_URL);

    List<JWK> beforeRotation = keys.source(document).get(selecting("key-before"), null);
    List<JWK> afterRotation = keys.source(document).get(selecting("key-after"), null);

    server.verify();
    assertThat(beforeRotation).extracting(JWK::getKeyID).containsExactly("key-before");
    assertThat(afterRotation).extracting(JWK::getKeyID).containsExactly("key-after");
  }

  @Test
  void source_fetchesTheKeySetAgainOnlyOnceAndFindsNoKey_whenTheFreshSetStillHoldsNoKeyTheTokenAsksFor()
      throws Exception {
    Idm idm = idmAnswering(KEYS_URL, new JWKSet(keyNamed("key-other")).toString(), twice());
    IdmKeys keys = new IdmKeys(idm.restClient(), idmKeptFor(Duration.ofMinutes(5)));
    IdmDiscovery.Document document = new IdmDiscovery.Document("i", null, null, KEYS_URL);

    List<JWK> found = keys.source(document).get(selecting("key-missing"), null);

    idm.server().verify();
    assertThat(found).isEmpty();
  }

  @Test
  void source_fetchesNothingMoreWhenTheKeptSetHoldsTheKeyTheTokenAsksFor() throws Exception {
    RSAKey held = keyNamed("key-held");
    Idm idm = idmAnswering(KEYS_URL, new JWKSet(held).toString(), once());
    IdmKeys keys = new IdmKeys(idm.restClient(), idmKeptFor(Duration.ofMinutes(5)));
    IdmDiscovery.Document document = new IdmDiscovery.Document("i", null, null, KEYS_URL);

    keys.source(document).get(selecting("key-held"), null);
    keys.source(document).get(selecting("key-held"), null);

    idm.server().verify();
  }

  @Test
  void keys_fetchesAgainWhenNothingIsKept() throws Exception {
    Idm idm = idmAnswering(KEYS_URL, new JWKSet(keyNamed("key-1")).toString(), twice());
    IdmKeys keys = new IdmKeys(idm.restClient(), idmKeptFor(Duration.ZERO));
    IdmDiscovery.Document document = new IdmDiscovery.Document("i", null, null, KEYS_URL);

    keys.keys(document);
    keys.keys(document);

    idm.server().verify();
  }
}
