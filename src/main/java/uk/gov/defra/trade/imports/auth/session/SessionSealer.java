package uk.gov.defra.trade.imports.auth.session;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Seals a session key with AES-256-GCM, authenticating the key version as associated data, and
 * opens what it sealed. A sealed value is {@code <key version>.<Base64url of the IV, ciphertext
 * and tag>}.
 */
@Component
public class SessionSealer {

  private static final SecureRandom RANDOM = new SecureRandom();
  private static final String CIPHER = "AES/GCM/NoPadding";
  private static final int IV_BYTES = 12;
  private static final int TAG_BITS = 128;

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

  /**
   * Opens a value this service sealed with its current key.
   *
   * @param sealedValue the sealed value, {@code <key version>.<Base64url payload>}
   * @return the session key, or why the value did not open: sealed under another key version,
   *     malformed, or altered
   */
  public OpeningResult open(String sealedValue) {
    int tagBytes = TAG_BITS / Byte.SIZE;
    String[] versionAndSealed = sealedValue.split("\\.", 2);
    if (versionAndSealed.length != 2) {
      return new OpeningResult.Refused("it has no key version");
    }
    if (!versionAndSealed[0].equals(keyVersion)) {
      return new OpeningResult.Refused(
          "it was sealed under " + keyVersionNamed(versionAndSealed[0]) + ", not " + keyVersion);
    }
    byte[] ivAndSealed;
    try {
      ivAndSealed = Base64.getUrlDecoder().decode(versionAndSealed[1]);
    } catch (IllegalArgumentException e) {
      return new OpeningResult.Refused("it is not Base64url after its key version");
    }
    if (ivAndSealed.length < IV_BYTES + tagBytes) {
      return new OpeningResult.Refused("it is too short to hold an IV and a tag");
    }
    try {
      Cipher cipher = Cipher.getInstance(CIPHER);
      cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, ivAndSealed, 0, IV_BYTES));
      cipher.updateAAD(keyVersion.getBytes(StandardCharsets.US_ASCII));
      byte[] sessionKey = cipher.doFinal(ivAndSealed, IV_BYTES, ivAndSealed.length - IV_BYTES);
      return new OpeningResult.SessionKey(new String(sessionKey, StandardCharsets.US_ASCII));
    } catch (AEADBadTagException e) {
      return new OpeningResult.Refused("it fails its integrity check: altered, or sealed with another key");
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Could not open a sealed value", e);
    }
  }

  private static String keyVersionNamed(String version) {
    int longestVersionShown = 16;
    boolean isPrintableVersion =
        version.length() <= longestVersionShown && version.matches("[!-\\-/-~]+");
    return isPrintableVersion ? "key version " + version : "a key version too long or unprintable to show";
  }
}
