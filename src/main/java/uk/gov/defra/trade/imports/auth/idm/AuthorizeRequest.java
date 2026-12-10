package uk.gov.defra.trade.imports.auth.idm;

import java.net.URI;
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
   * @param idm this service's IDM settings; a browser-facing origin replaces the endpoint's
   * @return the authorize URL
   */
  public URI urlFor(URI authorizationEndpoint, IdmProperties idm) {
    UriComponentsBuilder url = UriComponentsBuilder.fromUri(authorizationEndpoint);
    if (idm.browserFacingOrigin() != null && !idm.browserFacingOrigin().isBlank()) {
      URI origin = URI.create(idm.browserFacingOrigin());
      url.scheme(origin.getScheme()).host(origin.getHost()).port(origin.getPort());
    }
    url.queryParam("client_id", idm.clientId())
        .queryParam("redirect_uri", idm.redirectUrl())
        .queryParam("response_type", "code")
        .queryParam("response_mode", "query")
        .queryParam("scope", "openid offline_access " + idm.clientId())
        .queryParam("p", idm.policy())
        .queryParam("serviceId", idm.serviceId())
        .queryParam("state", state)
        .queryParam("nonce", nonce)
        .queryParam("code_challenge", codeChallenge)
        .queryParam("code_challenge_method", "S256");
    if (relationshipId != null) {
      url.queryParam("relationshipId", relationshipId);
    }
    if (forceReselection) {
      url.queryParam("forceReselection", true);
    }
    return url.encode().build().toUri();
  }
}
