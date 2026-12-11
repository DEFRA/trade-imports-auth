package uk.gov.defra.trade.imports.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/** Hashes values with SHA-256. */
public final class Sha256 {

  private Sha256() {}

  /**
   * Hashes a value with SHA-256.
   *
   * @param value an ASCII value
   * @return the hash in Base64url, without padding
   */
  public static String base64Url(String value) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
      return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }
}
