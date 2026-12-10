package uk.gov.defra.trade.imports.auth.session;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Seals a session key for the session cookie with AES-256-GCM.
 * A sealed value is {@code <key version>.<Base64url of the IV, ciphertext and tag>}.
 */
@Component
public class SessionSealer {

  private static final String CIPHER = "AES/GCM/NoPadding";
  private static final int KEY_BYTES = 32;
  private static final int IV_BYTES = 12;
  private static final int TAG_BITS = 128;
  private static final SecureRandom RANDOM = new SecureRandom();

  private final SecretKeySpec key;
  private final String keyVersion;

  public SessionSealer(SessionProperties session) {
    byte[] keyBytes = Base64.getDecoder().decode(session.sealingKey());
    if (keyBytes.length != KEY_BYTES) {
      throw new IllegalStateException(
          "session.sealing-key must be " + KEY_BYTES + " bytes in Base64, not " + keyBytes.length);
    }
    this.key = new SecretKeySpec(keyBytes, "AES");
    this.keyVersion = session.sealingKeyVersion();
  }

  /**
   * Seals a session key.
   *
   * @param sessionKey the session key
   * @return the sealed value the cookie carries
   */
  public String seal(String sessionKey) {
    try {
      byte[] iv = new byte[IV_BYTES];
      RANDOM.nextBytes(iv);
      Cipher cipher = Cipher.getInstance(CIPHER);
      cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
      cipher.updateAAD(keyVersion.getBytes(StandardCharsets.US_ASCII));
      byte[] sealed = cipher.doFinal(sessionKey.getBytes(StandardCharsets.US_ASCII));
      byte[] ivAndSealed = ByteBuffer.allocate(IV_BYTES + sealed.length).put(iv).put(sealed).array();
      return keyVersion + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(ivAndSealed);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Could not seal a session key", e);
    }
  }
}
