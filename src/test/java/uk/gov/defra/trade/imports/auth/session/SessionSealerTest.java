package uk.gov.defra.trade.imports.auth.session;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.defra.trade.imports.auth.session.TestSessionProperties.KEY_OF_32_BYTES;
import static uk.gov.defra.trade.imports.auth.session.TestSessionProperties.keyOf;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SessionSealerTest {

  private static final OpeningResult FAILS_ITS_INTEGRITY_CHECK =
      new OpeningResult.Refused("it fails its integrity check: altered, or sealed with another key");

  private final SessionSealer sealer =
      new SessionSealer(TestSessionProperties.withSealingKey(KEY_OF_32_BYTES, "2"));

  @Test
  void seal_shouldGiveAValueThatStartsWithTheKeyVersion() {
    String sealed = sealer.seal("session-key-1");

    assertThat(sealed).startsWith("2.");
  }

  @Test
  void seal_shouldGiveADifferentValue_whenItSealsTheSameSessionKeyAgain() {
    assertThat(sealer.seal("session-key-1")).isNotEqualTo(sealer.seal("session-key-1"));
  }

  @Test
  void open_shouldGiveTheSessionKeyItSealed() {
    assertThat(sealer.open(sealer.seal("session-key-1")))
        .isEqualTo(new OpeningResult.SessionKey("session-key-1"));
  }

  @Test
  void open_shouldRefuseAsFailingItsIntegrityCheck_whenAnotherKeySealedTheValue() {
    SessionSealer sealerWithAnotherKey =
        new SessionSealer(
            TestSessionProperties.withSealingKey(keyOf("another-sealing-key-of-32-bytes!"), "2"));

    assertThat(sealer.open(sealerWithAnotherKey.seal("session-key-1")))
        .isEqualTo(FAILS_ITS_INTEGRITY_CHECK);
  }

  @Test
  void open_shouldRefuseNamingBothKeyVersions_whenTheValueCarriesAnotherKeyVersion() {
    String sealed = sealer.seal("session-key-1");

    assertThat(sealer.open("3" + sealed.substring(1)))
        .isEqualTo(new OpeningResult.Refused("it was sealed under key version 3, not 2"));
  }

  @Test
  void open_shouldRefuseAsFailingItsIntegrityCheck_whenAValueSealedUnderAnotherVersionIsRelabelledWithThisOne() {
    SessionSealer sealerAtVersion3 =
        new SessionSealer(TestSessionProperties.withSealingKey(KEY_OF_32_BYTES, "3"));
    String sealedUnder2 = sealer.seal("session-key-1");

    assertThat(sealerAtVersion3.open("3" + sealedUnder2.substring(1)))
        .isEqualTo(FAILS_ITS_INTEGRITY_CHECK);
  }

  @Test
  void open_shouldRefuseAsFailingItsIntegrityCheck_whenThePayloadIsChanged() {
    String sealed = sealer.seal("session-key-1");
    int middle = sealed.length() / 2;
    char changed = sealed.charAt(middle) == 'A' ? 'B' : 'A';

    assertThat(sealer.open(sealed.substring(0, middle) + changed + sealed.substring(middle + 1)))
        .isEqualTo(FAILS_ITS_INTEGRITY_CHECK);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      emptyValue = "",
      value = {
        "''|it has no key version",
        "2|it has no key version",
        "no-version-dot|it has no key version",
        "2.|it is too short to hold an IV and a tag",
        "2.AAAA|it is too short to hold an IV and a tag",
        "2.not base64!|it is not Base64url after its key version",
        "abcdefghijklmnop.AAAA|it was sealed under key version abcdefghijklmnop, not 2",
        "abcdefghijklmnopq.AAAA|it was sealed under a key version too long or unprintable to show, not 2",
        "v 1.AAAA|it was sealed under a key version too long or unprintable to show, not 2"
      })
  void open_shouldRefuseNamingWhatIsWrong_whenTheValueIsMalformed(String sealedValue, String reason) {
    assertThat(sealer.open(sealedValue)).isEqualTo(new OpeningResult.Refused(reason));
  }
}
