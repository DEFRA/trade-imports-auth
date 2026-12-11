package uk.gov.defra.trade.imports.auth.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static uk.gov.defra.trade.imports.auth.session.TestSessionSettings.KEY_OF_32_BYTES;
import static uk.gov.defra.trade.imports.auth.session.TestSessionSettings.keyOf;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class SessionPropertiesTest {

  private static SessionProperties sessionSettings(String sealingKey, String sealingKeyVersion) {
    return TestSessionSettings.withSealingKey(sealingKey, sealingKeyVersion);
  }

  @Test
  void sealingKeyBytes_shouldBeTheKeysDecodedBytes() {
    assertThat(sessionSettings(KEY_OF_32_BYTES, "1").sealingKeyBytes())
        .isEqualTo("unit-test-sealing-key-of-32-byte".getBytes(StandardCharsets.US_ASCII));
  }

  @Test
  void constructor_shouldRefuseASealingKey_whenItIsNot32Bytes() {
    String sixteenBytes = keyOf("sixteen-byte-key");

    assertThatThrownBy(() -> sessionSettings(sixteenBytes, "1"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("session.sealing-key must be 32 bytes in Base64, not 16");
  }

  @Test
  void constructor_shouldRefuseASealingKey_whenItIsNotBase64() {
    assertThatThrownBy(() -> sessionSettings("not base64!", "1"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("session.sealing-key must be Base64");
  }

  @ParameterizedTest
  @NullAndEmptySource
  void constructor_shouldRefuseASealingKey_whenItIsMissing(String sealingKey) {
    assertThatThrownBy(() -> sessionSettings(sealingKey, "1"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("session.sealing-key must be 32 bytes in Base64, not 0");
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"1.2", "é", "a b"})
  void constructor_shouldRefuseAKeyVersion_whenItIsNotPrintableAsciiWithoutADot(String version) {
    assertThatThrownBy(() -> sessionSettings(KEY_OF_32_BYTES, version))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageStartingWith("session.sealing-key-version must be printable ASCII with no '.'");
  }

  @ParameterizedTest
  @ValueSource(strings = {"1", "v2-2026_12", "!~/"})
  void constructor_shouldAcceptAKeyVersion_whenItIsPrintableAsciiWithoutADot(String version) {
    assertThat(sessionSettings(KEY_OF_32_BYTES, version).sealingKeyVersion()).isEqualTo(version);
  }
}
