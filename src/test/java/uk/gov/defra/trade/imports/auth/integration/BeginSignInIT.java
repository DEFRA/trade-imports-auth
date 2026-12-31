package uk.gov.defra.trade.imports.auth.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.defra.trade.imports.auth.SignInTestSupport.queryOf;
import static uk.gov.defra.trade.imports.auth.Sha256.base64Url;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import uk.gov.defra.trade.imports.auth.signin.SignInRoundTrip;
import uk.gov.defra.trade.imports.auth.signin.SignInRoundTripRepository;

class BeginSignInIT extends IntegrationBase {

  @Autowired private SignInRoundTripRepository roundTrips;

  private IdmStub idm;

  @BeforeEach
  void startWithNoRoundTripsAndIdmServingDiscovery() {
    roundTrips.deleteAll();
    idm = new IdmStub(usingStub(), MOCK_SERVER_CONTAINER.getEndpoint());
    idm.serveDiscoveryAndKeys();
  }

  private void beginSignInExpectingIdmUnusableAndNothingKept() throws Exception {
    mockMvc
        .perform(
            post("/sign-ins").contentType(MediaType.APPLICATION_JSON).content("{\"returnPath\":\"/\"}"))
        .andExpect(status().isBadGateway())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.code").value("idm-unavailable"));

    assertThat(roundTrips.count()).isZero();
  }

  private void beginSignInExpectingRefusalWith400AndNothingKept(String body) throws Exception {
    mockMvc
        .perform(post("/sign-ins").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

    assertThat(roundTrips.count()).isZero();
  }

  @Test
  void begin_shouldKeepTheRoundTripAndAnswerWithTheBrowserFacingAuthorizeUrlAndBindingValue()
      throws Exception {

    JsonNode begun = beginSignIn("{\"returnPath\":\"/gbn-ag/notifications/123?tab=documents\"}");

    URI authorizeUrl = URI.create(begun.get("authorizeUrl").asText());
    Map<String, String> query = queryOf(authorizeUrl);
    SignInRoundTrip roundTrip = roundTrips.findById(query.get("state")).orElseThrow();

    assertThat(authorizeUrl.getScheme() + "://" + authorizeUrl.getAuthority() + authorizeUrl.getPath())
        .isEqualTo("http://idm.browser.test" + IdmStub.AUTHORIZE_PATH);
    assertThat(query)
        .containsEntry("client_id", IdmStub.CLIENT_ID)
        .containsEntry("redirect_uri", "http://localhost:3004/auth/next/callback")
        .containsEntry("response_type", "code")
        .containsEntry("response_mode", "query")
        .containsEntry("scope", "openid offline_access " + IdmStub.CLIENT_ID)
        .containsEntry("p", "b2c_1a_signupsignin")
        .containsEntry("serviceId", "service-1")
        .containsEntry("nonce", roundTrip.nonce())
        .containsEntry("code_challenge", base64Url(roundTrip.codeVerifier()))
        .containsEntry("code_challenge_method", "S256")
        .doesNotContainKeys("relationshipId", "forceReselection");
    assertThat(roundTrip.bindingValueHash())
        .isEqualTo(base64Url(begun.get("bindingValue").asText()));
    assertThat(roundTrip.returnPath()).isEqualTo("/gbn-ag/notifications/123?tab=documents");
    assertThat(Duration.between(roundTrip.beganAt(), roundTrip.deleteAt()))
        .isEqualTo(Duration.ofMinutes(10));
    assertThat(
            Instant.parse(begun.get("bindingExpiresAt").asText()).truncatedTo(ChronoUnit.MILLIS))
        .isEqualTo(roundTrip.deleteAt());
  }

  @Test
  void begin_shouldAskIdmToPreSelectTheRelationshipAndShowItsPickerAgain() throws Exception {

    JsonNode begun =
        beginSignIn(
            "{\"returnPath\":\"/\",\"relationshipId\":\"relationship-1\",\"forceReselection\":true}");

    assertThat(queryOf(URI.create(begun.get("authorizeUrl").asText())))
        .containsEntry("relationshipId", "relationship-1")
        .containsEntry("forceReselection", "true");
  }

  @Test
  void begin_shouldBeginWithoutShowingThePickerAgain_whenTheBodyLeavesOutForceReselection()
      throws Exception {

    JsonNode begun =
        beginSignIn("{\"returnPath\":\"/\",\"relationshipId\":\"relationship-1\"}");

    Map<String, String> query = queryOf(URI.create(begun.get("authorizeUrl").asText()));
    assertThat(query)
        .containsEntry("relationshipId", "relationship-1")
        .doesNotContainKey("forceReselection");
    assertThat(roundTrips.existsById(query.get("state"))).isTrue();
  }

  @Test
  void begin_shouldGiveEachSignInItsOwnStateAndBindingValue() throws Exception {

    JsonNode first = beginSignIn("{\"returnPath\":\"/\"}");
    JsonNode second = beginSignIn("{\"returnPath\":\"/\"}");

    assertThat(roundTrips.count()).isEqualTo(2);
    assertThat(second.get("bindingValue").asText())
        .isNotEqualTo(first.get("bindingValue").asText());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{}",
        "{\"returnPath\":\"\"}",
        "{\"returnPath\":\"gbn-ag\"}",
        "{\"returnPath\":\"//evil.example/\"}",
        "{\"returnPath\":\"/\\\\evil.example/\"}",
        "{\"returnPath\":\"https://evil.example/\"}"
      })
  void begin_shouldRefuseWith400AndKeepNothing_whenReturnPathIsMissingOrNotASinglySlashedPath(
      String body) throws Exception {
    beginSignInExpectingRefusalWith400AndNothingKept(body);
  }

  @Test
  void begin_shouldRefuseWith400AndKeepNothing_whenReturnPathIsLongerThan2048Characters()
      throws Exception {
    beginSignInExpectingRefusalWith400AndNothingKept("{\"returnPath\":\"/" + "a".repeat(2048) + "\"}");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"12345678901234567890123456789012345678901234567890123456789012345", "{x}"})
  void begin_shouldRefuseWith400AndKeepNothing_whenRelationshipIdIsLongerThan64OrNotLettersDigitsAndHyphens(
      String relationshipId) throws Exception {
    beginSignInExpectingRefusalWith400AndNothingKept(
        "{\"returnPath\":\"/\",\"relationshipId\":\"" + relationshipId + "\"}");
  }

  @Test
  void begin_shouldRefuseWith400AndKeepNothing_whenTheBodyIsNotJson() throws Exception {
    beginSignInExpectingRefusalWith400AndNothingKept("not json");
  }

  @Test
  void begin_shouldAnswerIdmUnusableAndKeepNothing_whenIdmsDiscoveryDocumentFails()
      throws Exception {
    idm.failDiscovery();

    beginSignInExpectingIdmUnusableAndNothingKept();
  }

  @Test
  void begin_shouldAnswerIdmUnusableAndKeepNothing_whenIdmsDiscoveryDocumentIsEmpty()
      throws Exception {
    idm.serveDiscoveryBody("");

    beginSignInExpectingIdmUnusableAndNothingKept();
  }

  @ParameterizedTest
  @ValueSource(strings = {"issuer", "authorization_endpoint", "token_endpoint", "jwks_uri"})
  void begin_shouldAnswerIdmUnusableAndKeepNothing_whenIdmsDiscoveryDocumentLacksAValue(
      String missingField) throws Exception {
    idm.serveDiscoveryWithout(missingField);

    beginSignInExpectingIdmUnusableAndNothingKept();
  }

  @ParameterizedTest
  @ValueSource(strings = {"issuer", "authorization_endpoint", "token_endpoint", "jwks_uri"})
  void begin_shouldAnswerIdmUnusableAndKeepNothing_whenAValueInIdmsDiscoveryDocumentIsBlank(
      String blankField) throws Exception {
    idm.serveDiscoveryWithBlank(blankField);

    beginSignInExpectingIdmUnusableAndNothingKept();
  }
}
