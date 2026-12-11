package uk.gov.defra.trade.imports.auth.idm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.twice;
import static uk.gov.defra.trade.imports.auth.idm.FakeIdm.DISCOVERY_URL;
import static uk.gov.defra.trade.imports.auth.idm.FakeIdm.answering;
import static uk.gov.defra.trade.imports.auth.idm.FakeIdm.idmSettingsKeepingMetadataFor;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class IdmDiscoveryTest {

  private static final String DOCUMENT =
      """
      {"issuer":"http://idm.test","authorization_endpoint":"http://idm.test/authorize",
       "token_endpoint":"http://idm.test/token","jwks_uri":"http://idm.test/keys"}""";

  @Test
  void document_shouldFetchOnce_whileTheDocumentKeptIsFresh() {
    FakeIdm.Answering idm = answering(DISCOVERY_URL, once(), DOCUMENT);
    IdmDiscovery discovery =
        new IdmDiscovery(idm.restClient(), idmSettingsKeepingMetadataFor(Duration.ofMinutes(5)));

    IdmDiscovery.Document first = discovery.document();
    IdmDiscovery.Document second = discovery.document();

    idm.server().verify();
    assertThat(second).isEqualTo(first);
  }

  @Test
  void document_shouldFetchAgain_whenNothingIsKept() {
    FakeIdm.Answering idm = answering(DISCOVERY_URL, twice(), DOCUMENT);
    IdmDiscovery discovery =
        new IdmDiscovery(idm.restClient(), idmSettingsKeepingMetadataFor(Duration.ZERO));

    discovery.document();
    discovery.document();

    idm.server().verify();
  }
}
