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
 * Seals a session key with AES-256-GCM, authenticating the key version as associated data. A
 * sealed value is {@code <key version>.<Base64url of the IV, ciphertext and tag>}.
 */
@Component
public class SessionSealer {

  private static final SecureRandom RANDOM = new SecureRandom();

  private final SecretKeySpec key;
  private final String keyVersion;

  public SessionSealer(SessionProperties sessionSettings) {
    this.key = new SecretKeySpec(sessionSettings.sealingKeyBytes(), "AES");
    this.keyVersion = sessionSettings.sealingKeyVersion();
  }

  /**
   * Seals a session key.
   *
   * @param sessionKey the session key
   * @return the sealed value, {@code <key version>.<Base64url payload>}
   */
  public String seal(String sessionKey) {
    int ivBytes = 12;
    int tagBits = 128;
    try {
      byte[] iv = new byte[ivBytes];
      RANDOM.nextBytes(iv);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(tagBits, iv));
      cipher.updateAAD(keyVersion.getBytes(StandardCharsets.US_ASCII));
      byte[] sealed = cipher.doFinal(sessionKey.getBytes(StandardCharsets.US_ASCII));
      byte[] ivAndSealed = ByteBuffer.allocate(ivBytes + sealed.length).put(iv).put(sealed).array();
      return keyVersion + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(ivAndSealed);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Could not seal a session key", e);
    }
  }
}
