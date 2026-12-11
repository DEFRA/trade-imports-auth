package uk.gov.defra.trade.imports.auth;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

public final class SignInTestSupport {

  private SignInTestSupport() {}

  public static Map<String, String> queryOf(URI url) {
    Map<String, String> query = new LinkedHashMap<>();
    Arrays.stream(url.getRawQuery().split("&"))
        .map(pair -> pair.split("=", 2))
        .forEach(
            pair ->
                query.put(
                    URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
                    URLDecoder.decode(pair[1], StandardCharsets.UTF_8)));
    return query;
  }

  public static String sha256Base64Url(String value) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
      return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
