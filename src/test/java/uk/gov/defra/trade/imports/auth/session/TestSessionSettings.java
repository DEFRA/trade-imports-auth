package uk.gov.defra.trade.imports.auth.session;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

/** Session settings with the lifetimes the service runs with, for unit tests. */
final class TestSessionSettings {

  static final String KEY_OF_32_BYTES = keyOf("unit-test-sealing-key-of-32-byte");

  private TestSessionSettings() {}

  static String keyOf(String phrase) {
    return Base64.getEncoder().encodeToString(phrase.getBytes(StandardCharsets.US_ASCII));
  }

  static SessionProperties withSealingKey(String sealingKey, String sealingKeyVersion) {
    return new SessionProperties(
        Duration.ofMinutes(30),
        Duration.ofHours(8),
        Duration.ofHours(24),
        sealingKey,
        sealingKeyVersion);
  }
}
