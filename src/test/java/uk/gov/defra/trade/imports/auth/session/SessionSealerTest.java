package uk.gov.defra.trade.imports.auth.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class SessionSealerTest {

  private static String keyOf(String phrase) {
    return Base64.getEncoder().encodeToString(phrase.getBytes(StandardCharsets.US_ASCII));
  }

  private static SessionProperties sealingWith(String sealingKey) {
    return new SessionProperties(Duration.ofHours(8), Duration.ofHours(24), sealingKey, "2");
  }

  @Test
  void seal_givesTheKeyVersionAndAValueThatOpensToTheSessionKey() throws Exception {
    String sealingKey = keyOf("unit-test-sealing-key-of-32-byte");

    String sealed = new SessionSealer(sealingWith(sealingKey)).seal("session-key-1");

    assertThat(sealed).startsWith("2.");
    assertThat(SealedValues.open(sealingKey, sealed)).isEqualTo("session-key-1");
  }

  @Test
  void constructor_refusesASealingKeyThatIsNot32Bytes() {
    SessionProperties sixteenBytes = sealingWith(keyOf("sixteen-byte-key"));

    assertThatThrownBy(() -> new SessionSealer(sixteenBytes))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("32 bytes");
  }
}
