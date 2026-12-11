package uk.gov.defra.trade.imports.auth.session;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.Base64;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * How long a session lasts, and the key its value is sealed with.
 *
 * @param idleLifetime how long after it was last used a session ends
 * @param absoluteLifetime how long after sign-in a session ends
 * @param deletionDelay how long after a session ends its record is kept
 * @param sealingKey the AES-256 sealing key, 32 bytes in Base64
 * @param sealingKeyVersion the version written beside each value sealed with {@code sealingKey}:
 *     printable ASCII with no {@code .}
 */
@Validated
@ConfigurationProperties(prefix = "session")
public record SessionProperties(
    @NotNull Duration idleLifetime,
    @NotNull Duration absoluteLifetime,
    @NotNull Duration deletionDelay,
    String sealingKey,
    String sealingKeyVersion) {

  public SessionProperties {
    sealingKeyBytesOf(sealingKey);
    if (sealingKeyVersion == null || !sealingKeyVersion.matches("[!-\\-/-~]+")) {
      throw new IllegalArgumentException(
          "session.sealing-key-version must be printable ASCII with no '.', not '"
              + sealingKeyVersion
              + "'");
    }
  }

  /**
   * The sealing key's bytes.
   *
   * @return the 32 bytes {@code sealingKey} holds in Base64
   */
  public byte[] sealingKeyBytes() {
    return sealingKeyBytesOf(sealingKey);
  }

  private static byte[] sealingKeyBytesOf(String sealingKey) {
    int keyLength = 32;
    byte[] decoded;
    try {
      decoded = Base64.getDecoder().decode(sealingKey == null ? "" : sealingKey);
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("session.sealing-key must be Base64", e);
    }
    if (decoded.length != keyLength) {
      throw new IllegalArgumentException(
          "session.sealing-key must be " + keyLength + " bytes in Base64, not " + decoded.length);
    }
    return decoded;
  }
}
