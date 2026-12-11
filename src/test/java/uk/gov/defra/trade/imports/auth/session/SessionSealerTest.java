package uk.gov.defra.trade.imports.auth.session;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.defra.trade.imports.auth.session.TestSessionSettings.KEY_OF_32_BYTES;
import static uk.gov.defra.trade.imports.auth.session.TestSessionSettings.keyOf;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

class SessionSealerTest {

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
    assertThat(sealer.open(sealer.seal("session-key-1"))).contains("session-key-1");
  }

  @Test
  void open_givesNothing_whenAnotherKeySealedTheValue() {
    SessionSealer otherKey =
        new SessionSealer(
            TestSessionSettings.withSealingKey(keyOf("another-sealing-key-of-32-bytes!"), "2"));

    assertThat(sealer.open(otherKey.seal("session-key-1"))).isEmpty();
  }

  @Test
  void open_givesNothing_whenTheKeyVersionIsChanged() {
    String sealed = sealer.seal("session-key-1");

    assertThat(sealer.open("3" + sealed.substring(1))).isEmpty();
  }

  @Test
  void open_givesNothing_whenAValueSealedUnderAnotherVersionIsRelabelledWithThisOne() {
    SessionSealer version3 =
        new SessionSealer(TestSessionSettings.withSealingKey(KEY_OF_32_BYTES, "3"));
    String sealedUnder2 = sealer.seal("session-key-1");

    assertThat(version3.open("3" + sealedUnder2.substring(1))).isEmpty();
  }

  @Test
  void open_givesNothing_whenThePayloadIsChanged() {
    String sealed = sealer.seal("session-key-1");
    int middle = sealed.length() / 2;
    char changed = sealed.charAt(middle) == 'A' ? 'B' : 'A';

    assertThat(sealer.open(sealed.substring(0, middle) + changed + sealed.substring(middle + 1)))
        .isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "2", "2.", "2.not base64!", "2.AAAA", "no-version-dot"})
  void open_givesNothing_whenTheValueIsMalformed(String sealedValue) {
    assertThat(sealer.open(sealedValue)).isEmpty();
  }
}
