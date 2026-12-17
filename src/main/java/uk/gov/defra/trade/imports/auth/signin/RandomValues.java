package uk.gov.defra.trade.imports.auth.signin;

import java.security.SecureRandom;
import java.util.Base64;

final class RandomValues {

  private static final SecureRandom RANDOM = new SecureRandom();

  private RandomValues() {}

  static String newValue() {
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }
}
