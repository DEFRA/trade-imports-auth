package uk.gov.defra.trade.imports.auth.session;

import java.util.Arrays;
import java.util.Locale;

/**
 * The browser's request that a session check is made for, as its fetch metadata and Accept
 * headers describe it. Any of them may be missing.
 *
 * @param fetchSite the browser's {@code Sec-Fetch-Site}
 * @param fetchMode the browser's {@code Sec-Fetch-Mode}
 * @param fetchDest the browser's {@code Sec-Fetch-Dest}
 * @param accept the browser's {@code Accept}
 */
public record BrowserRequest(String fetchSite, String fetchMode, String fetchDest, String accept) {

  /**
   * Whether the request is the user's own page load: a navigation to a document whose fetch site
   * is {@code none} or {@code same-origin}, and which accepts HTML. A {@code same-site} fetch site,
   * or a missing fetch metadata header, is not.
   *
   * @return true for the user's own page load
   */
  public boolean isOwnPageLoad() {
    return ("none".equals(fetchSite) || "same-origin".equals(fetchSite))
        && "navigate".equals(fetchMode)
        && "document".equals(fetchDest)
        && acceptsHtml();
  }

  private boolean acceptsHtml() {
    return accept != null
        && Arrays.stream(accept.split(","))
            .map(mediaRange -> mediaRange.split(";", 2)[0].strip().toLowerCase(Locale.ROOT))
            .anyMatch("text/html"::equals);
  }
}
