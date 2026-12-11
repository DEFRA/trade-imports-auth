package uk.gov.defra.trade.imports.auth.idm;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLDecoder;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AuthorizeRequestTest {

  private static final URI AUTHORIZATION_ENDPOINT =
      URI.create("http://host.docker.internal:3200/b2c_1a_signupsignin/oauth2/v2.0/authorize");

  private static IdmProperties idmReachedOn(String browserFacingOrigin) {
    return new IdmProperties(
        URI.create("http://host.docker.internal:3200/discovery"),
        browserFacingOrigin,
        "client-1",
        "client-secret-1",
        "service-1",
        "b2c_1a_signupsignin",
        URI.create("http://localhost:3004/auth/next/callback"),
        Duration.ofMinutes(5));
  }

  private static Map<String, String> queryOf(URI url) {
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

  @Test
  void urlFor_asksIdmForACodeWithPkceStateAndNonce() {
    URI url =
        new AuthorizeRequest("state-1", "nonce-1", "challenge-1", null, false)
            .urlFor(AUTHORIZATION_ENDPOINT, idmReachedOn(""));

    assertThat(url.getScheme() + "://" + url.getAuthority() + url.getPath())
        .isEqualTo(AUTHORIZATION_ENDPOINT.toString());
    assertThat(queryOf(url))
        .containsExactlyInAnyOrderEntriesOf(
            Map.ofEntries(
                Map.entry("client_id", "client-1"),
                Map.entry("redirect_uri", "http://localhost:3004/auth/next/callback"),
                Map.entry("response_type", "code"),
                Map.entry("response_mode", "query"),
                Map.entry("scope", "openid offline_access client-1"),
                Map.entry("p", "b2c_1a_signupsignin"),
                Map.entry("serviceId", "service-1"),
                Map.entry("state", "state-1"),
                Map.entry("nonce", "nonce-1"),
                Map.entry("code_challenge", "challenge-1"),
                Map.entry("code_challenge_method", "S256")));
  }

  @Test
  void urlFor_movesTheEndpointToTheBrowserFacingOrigin() {
    URI url =
        new AuthorizeRequest("state-1", "nonce-1", "challenge-1", null, false)
            .urlFor(AUTHORIZATION_ENDPOINT, idmReachedOn("http://localhost:3200"));

    assertThat(url.getScheme() + "://" + url.getAuthority() + url.getPath())
        .isEqualTo("http://localhost:3200/b2c_1a_signupsignin/oauth2/v2.0/authorize");
  }

  @Test
  void urlFor_encodesEachValueSoItArrivesAtIdmUnchanged() {
    String awkward = "{x} a+b&c=d";

    URI url =
        new AuthorizeRequest(awkward, "nonce-1", "challenge-1", awkward, false)
            .urlFor(AUTHORIZATION_ENDPOINT, idmReachedOn(""));

    assertThat(queryOf(url))
        .containsEntry("state", awkward)
        .containsEntry("relationshipId", awkward)
        .containsEntry("scope", "openid offline_access client-1");
  }

  @Test
  void urlFor_asksIdmToPreSelectTheRelationshipAndShowItsPickerAgain() {
    URI url =
        new AuthorizeRequest("state-1", "nonce-1", "challenge-1", "relationship-1", true)
            .urlFor(AUTHORIZATION_ENDPOINT, idmReachedOn(""));

    assertThat(queryOf(url))
        .containsEntry("relationshipId", "relationship-1")
        .containsEntry("forceReselection", "true");
  }
}
