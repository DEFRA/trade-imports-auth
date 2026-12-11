package uk.gov.defra.trade.imports.auth.session;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.defra.trade.imports.auth.session.TestSessionSettings.KEY_OF_32_BYTES;
import static uk.gov.defra.trade.imports.auth.session.TestSessionSettings.keyOf;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SessionSealerTest {

  private static final OpenedValue FAILS_ITS_INTEGRITY_CHECK =
      new OpenedValue.Refused("it fails its integrity check: altered, or sealed with another key");

  private final SessionSealer sealer =
      new SessionSealer(TestSessionSettings.withSealingKey(KEY_OF_32_BYTES, "2"));

  @Test
  void seal_givesTheKeyVersionAndAValueThatOpensToTheSessionKey() throws Exception {
    String sealed = sealer.seal("session-key-1");

    assertThat(sealed).startsWith("2.");
    assertThat(SealedValues.open(KEY_OF_32_BYTES, sealed)).isEqualTo("session-key-1");
  }

  @Test
  void seal_givesADifferentValue_whenItSealsTheSameSessionKeyAgain() {
    assertThat(sealer.seal("session-key-1")).isNotEqualTo(sealer.seal("session-key-1"));
  }

  @Test
  void open_givesTheSessionKeyItSealed() {
    assertThat(sealer.open(sealer.seal("session-key-1")))
        .isEqualTo(new OpenedValue.SessionKey("session-key-1"));
  }

  @Test
  void open_refusesAsFailingItsIntegrityCheck_whenAnotherKeySealedTheValue() {
    SessionSealer otherKey =
        new SessionSealer(
            TestSessionSettings.withSealingKey(keyOf("another-sealing-key-of-32-bytes!"), "2"));

    assertThat(sealer.open(otherKey.seal("session-key-1"))).isEqualTo(FAILS_ITS_INTEGRITY_CHECK);
  }

  @Test
  void open_refusesNamingBothKeyVersions_whenTheValueWasSealedUnderAnotherVersion() {
    String sealed = sealer.seal("session-key-1");

    assertThat(sealer.open("3" + sealed.substring(1)))
        .isEqualTo(new OpenedValue.Refused("it was sealed under key version 3, not 2"));
  }

  @Test
  void open_refusesAsFailingItsIntegrityCheck_whenAValueSealedUnderAnotherVersionIsRelabelledWithThisOne() {
    SessionSealer version3 =
        new SessionSealer(TestSessionSettings.withSealingKey(KEY_OF_32_BYTES, "3"));
    String sealedUnder2 = sealer.seal("session-key-1");

    assertThat(version3.open("3" + sealedUnder2.substring(1))).isEqualTo(FAILS_ITS_INTEGRITY_CHECK);
  }

  @Test
  void open_refusesAsFailingItsIntegrityCheck_whenThePayloadIsChanged() {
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
        "a version far too long.AAAA|it was sealed under a key version that is not one, not 2",
        "v 1.AAAA|it was sealed under a key version that is not one, not 2"
      })
  void open_refusesNamingWhatIsWrong_whenTheValueIsMalformed(String sealedValue, String reason) {
    assertThat(sealer.open(sealedValue)).isEqualTo(new OpenedValue.Refused(reason));
  }
}
