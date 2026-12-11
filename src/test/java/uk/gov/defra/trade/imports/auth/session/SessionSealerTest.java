package uk.gov.defra.trade.imports.auth.session;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class SessionSealerTest {

  @Test
  void seal_givesTheKeyVersionAndAValueThatOpensToTheSessionKey() throws Exception {
    String sealingKey =
        Base64.getEncoder()
            .encodeToString("unit-test-sealing-key-of-32-byte".getBytes(StandardCharsets.US_ASCII));
    SessionProperties sessionSettings =
        new SessionProperties(Duration.ofHours(8), Duration.ofHours(24), sealingKey, "2");

    String sealed = new SessionSealer(sessionSettings).seal("session-key-1");

    assertThat(sealed).startsWith("2.");
    assertThat(SealedValues.open(sealingKey, sealed)).isEqualTo("session-key-1");
  }
}
