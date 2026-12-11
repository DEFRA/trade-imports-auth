package uk.gov.defra.trade.imports.auth.session;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Opens a value {@link SessionSealer} sealed, for tests. */
public final class SealedValues {

  private static final int IV_BYTES = 12;
  private static final int TAG_BITS = 128;

  private SealedValues() {}

  /**
   * Opens a sealed value.
   *
   * @param sealingKey the AES-256 key, in Base64, it was sealed with
   * @param sealedValue {@code <key version>.<Base64url of the IV, ciphertext and tag>}
   * @return the session key
   */
  public static String open(String sealingKey, String sealedValue) throws GeneralSecurityException {
    String[] versionAndSealed = sealedValue.split("\\.", 2);
    byte[] ivAndSealed = Base64.getUrlDecoder().decode(versionAndSealed[1]);
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(
        Cipher.DECRYPT_MODE,
        new SecretKeySpec(Base64.getDecoder().decode(sealingKey), "AES"),
        new GCMParameterSpec(TAG_BITS, ivAndSealed, 0, IV_BYTES));
    cipher.updateAAD(versionAndSealed[0].getBytes(StandardCharsets.US_ASCII));
    byte[] sessionKey = cipher.doFinal(ivAndSealed, IV_BYTES, ivAndSealed.length - IV_BYTES);
    return new String(sessionKey, StandardCharsets.US_ASCII);
  }
}
