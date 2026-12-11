package uk.gov.defra.trade.imports.auth.idm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.twice;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.URI;
import java.time.Duration;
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
  private static final String KEY_SET = "{\"keys\":[]}";

  private static IdmProperties idmKeptFor(Duration lifetime) {
    return new IdmProperties(
        DISCOVERY_URL,
        "",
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
  void keys_fetchesOnceWhileTheKeySetKeptIsFresh() {
    Idm idm = idmAnswering(KEYS_URL, KEY_SET, once());
    IdmKeys keys = new IdmKeys(idm.restClient(), idmKeptFor(Duration.ofMinutes(5)));
    IdmDiscovery.Document document = new IdmDiscovery.Document("i", null, null, KEYS_URL);

    keys.keys(document);
    keys.keys(document);

    idm.server().verify();
  }

  @Test
  void keys_fetchesAgainWhenNothingIsKept() {
    Idm idm = idmAnswering(KEYS_URL, KEY_SET, twice());
    IdmKeys keys = new IdmKeys(idm.restClient(), idmKeptFor(Duration.ZERO));
    IdmDiscovery.Document document = new IdmDiscovery.Document("i", null, null, KEYS_URL);

    keys.keys(document);
    keys.keys(document);

    idm.server().verify();
  }
}
