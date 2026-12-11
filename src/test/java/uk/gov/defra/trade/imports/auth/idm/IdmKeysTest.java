package uk.gov.defra.trade.imports.auth.idm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.twice;
import static uk.gov.defra.trade.imports.auth.idm.FakeIdm.KEYS_ONLY_DOCUMENT;
import static uk.gov.defra.trade.imports.auth.idm.FakeIdm.KEYS_URL;
import static uk.gov.defra.trade.imports.auth.idm.FakeIdm.answering;
import static uk.gov.defra.trade.imports.auth.idm.FakeIdm.answeringInTurn;
import static uk.gov.defra.trade.imports.auth.idm.FakeIdm.idmSettingsKeepingMetadataFor;
import static uk.gov.defra.trade.imports.auth.idm.FakeIdm.keyNamed;
import static uk.gov.defra.trade.imports.auth.idm.FakeIdm.selecting;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class IdmKeysTest {

  private static final Duration FIVE_MINUTES = Duration.ofMinutes(5);

  @Test
  void keys_shouldFetchOnce_whileTheKeySetKeptIsFresh() throws Exception {
    FakeIdm.Answering idm =
        answering(KEYS_URL, once(), new JWKSet(keyNamed("key-1")).toString());
    IdmKeys keys = new IdmKeys(idm.restClient(), idmSettingsKeepingMetadataFor(FIVE_MINUTES));

    keys.keys(KEYS_ONLY_DOCUMENT);
    keys.keys(KEYS_ONLY_DOCUMENT);

    idm.server().verify();
  }

  @Test
  void keys_shouldFetchAgain_whenNothingIsKept() throws Exception {
    FakeIdm.Answering idm =
        answering(KEYS_URL, twice(), new JWKSet(keyNamed("key-1")).toString());
    IdmKeys keys = new IdmKeys(idm.restClient(), idmSettingsKeepingMetadataFor(Duration.ZERO));

    keys.keys(KEYS_ONLY_DOCUMENT);
    keys.keys(KEYS_ONLY_DOCUMENT);

    idm.server().verify();
  }

  @Test
  void source_shouldFetchTheKeySetAgainOnce_whenTheKeptSetHoldsNoKeyTheTokenAsksFor()
      throws Exception {
    FakeIdm.Answering idm =
        answeringInTurn(
            KEYS_URL,
            new JWKSet(keyNamed("key-before")).toString(),
            new JWKSet(keyNamed("key-after")).toString());
    IdmKeys keys = new IdmKeys(idm.restClient(), idmSettingsKeepingMetadataFor(FIVE_MINUTES));

    List<JWK> beforeRotation = keys.source(KEYS_ONLY_DOCUMENT).get(selecting("key-before"), null);
    List<JWK> afterRotation = keys.source(KEYS_ONLY_DOCUMENT).get(selecting("key-after"), null);

    idm.server().verify();
    assertThat(beforeRotation).extracting(JWK::getKeyID).containsExactly("key-before");
    assertThat(afterRotation).extracting(JWK::getKeyID).containsExactly("key-after");
  }

  @Test
  void source_shouldFetchTheKeySetAgainOnlyOnceAndFindNoKey_whenTheFreshSetStillHoldsNoKeyTheTokenAsksFor()
      throws Exception {
    FakeIdm.Answering idm =
        answering(KEYS_URL, twice(), new JWKSet(keyNamed("key-other")).toString());
    IdmKeys keys = new IdmKeys(idm.restClient(), idmSettingsKeepingMetadataFor(FIVE_MINUTES));

    List<JWK> found = keys.source(KEYS_ONLY_DOCUMENT).get(selecting("key-missing"), null);

    idm.server().verify();
    assertThat(found).isEmpty();
  }

  @Test
  void source_shouldFetchNothingMore_whenTheKeptSetHoldsTheKeyTheTokenAsksFor()
      throws Exception {
    FakeIdm.Answering idm =
        answering(KEYS_URL, once(), new JWKSet(keyNamed("key-held")).toString());
    IdmKeys keys = new IdmKeys(idm.restClient(), idmSettingsKeepingMetadataFor(FIVE_MINUTES));

    keys.source(KEYS_ONLY_DOCUMENT).get(selecting("key-held"), null);
    keys.source(KEYS_ONLY_DOCUMENT).get(selecting("key-held"), null);

    idm.server().verify();
  }
}
