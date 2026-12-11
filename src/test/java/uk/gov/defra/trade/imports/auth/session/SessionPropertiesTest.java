package uk.gov.defra.trade.imports.auth.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static uk.gov.defra.trade.imports.auth.session.TestSessionProperties.KEY_OF_32_BYTES;
import static uk.gov.defra.trade.imports.auth.session.TestSessionProperties.keyOf;
import static uk.gov.defra.trade.imports.auth.session.TestSessionProperties.withSealingKey;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class SessionPropertiesTest {

  @Test
  void sealingKeyBytes_shouldBeTheKeysDecodedBytes() {
    assertThat(withSealingKey(KEY_OF_32_BYTES, "1").sealingKeyBytes())
        .isEqualTo("unit-test-sealing-key-of-32-byte".getBytes(StandardCharsets.US_ASCII));
  }

  @Test
  void constructor_shouldRefuseASealingKey_whenItIsNot32Bytes() {
    String sixteenBytes = keyOf("sixteen-byte-key");

    assertThatThrownBy(() -> withSealingKey(sixteenBytes, "1"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("session.sealing-key must be 32 bytes in Base64, not 16");
  }

  @Test
  void constructor_shouldRefuseASealingKey_whenItIsNotBase64() {
    assertThatThrownBy(() -> withSealingKey("not base64!", "1"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("session.sealing-key must be Base64");
  }

  @ParameterizedTest
  @NullAndEmptySource
  void constructor_shouldRefuseASealingKey_whenItIsMissing(String sealingKey) {
    assertThatThrownBy(() -> withSealingKey(sealingKey, "1"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("session.sealing-key must be 32 bytes in Base64, not 0");
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"1.2", "é", "a b"})
  void constructor_shouldRefuseAKeyVersion_whenItIsNotPrintableAsciiWithoutADot(String version) {
    assertThatThrownBy(() -> withSealingKey(KEY_OF_32_BYTES, version))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageStartingWith("session.sealing-key-version must be printable ASCII with no '.'");
  }

  @ParameterizedTest
  @ValueSource(strings = {"1", "v2-2026_12", "!~/"})
  void constructor_shouldAcceptAKeyVersion_whenItIsPrintableAsciiWithoutADot(String version) {
    assertThat(withSealingKey(KEY_OF_32_BYTES, version).sealingKeyVersion()).isEqualTo(version);
  }
}
