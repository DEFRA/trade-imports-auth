package uk.gov.defra.trade.imports.auth.idm;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * One sign-in's request to IDM's authorize endpoint.
 *
 * @param state ties IDM's callback to this sign-in
 * @param nonce ties the ID token to this sign-in
 * @param codeChallenge the S256 PKCE challenge
 * @param relationshipId the relationship IDM pre-selects, or null
 * @param forceReselection whether IDM shows its organisation picker again
 */
public record AuthorizeRequest(
    String state,
    String nonce,
    String codeChallenge,
    String relationshipId,
    boolean forceReselection) {

  /**
   * Builds the URL the browser is sent to.
   *
   * @param authorizationEndpoint IDM's authorize endpoint, from its discovery document
   * @param idmSettings this service's IDM settings; a browser-facing origin replaces the
   *     endpoint's
   * @return the authorize URL
   */
  public URI urlFor(URI authorizationEndpoint, IdmProperties idmSettings) {
    UriComponentsBuilder url = UriComponentsBuilder.fromUri(authorizationEndpoint);
    URI browserFacingOrigin = idmSettings.browserFacingOrigin();
    if (browserFacingOrigin != null) {
      url.scheme(browserFacingOrigin.getScheme())
          .host(browserFacingOrigin.getHost())
          .port(browserFacingOrigin.getPort());
    }
    Map<String, String> query = new LinkedHashMap<>();
    query.put("client_id", idmSettings.clientId());
    query.put("redirect_uri", idmSettings.redirectUrl().toString());
    query.put("response_type", "code");
    query.put("response_mode", "query");
    query.put("scope", "openid offline_access " + idmSettings.clientId());
    query.put("p", idmSettings.policy());
    query.put("serviceId", idmSettings.serviceId());
    query.put("state", state);
    query.put("nonce", nonce);
    query.put("code_challenge", codeChallenge);
    query.put("code_challenge_method", "S256");
    if (relationshipId != null) {
      query.put("relationshipId", relationshipId);
    }
    if (forceReselection) {
      query.put("forceReselection", "true");
    }
    query.forEach((name, value) -> url.queryParam(name, encoded(value)));
    return url.build(true).toUri();
  }

  private static String encoded(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
  }
}
