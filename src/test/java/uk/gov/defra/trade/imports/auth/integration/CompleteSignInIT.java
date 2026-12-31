package uk.gov.defra.trade.imports.auth.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockserver.model.HttpRequest.request;
import static org.mockserver.model.Parameter.param;
import static org.mockserver.model.ParameterBody.params;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.defra.trade.imports.auth.SignInTestSupport.queryOf;
import static uk.gov.defra.trade.imports.auth.Sha256.base64Url;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockserver.verify.VerificationTimes;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.ResultActions;
import uk.gov.defra.trade.imports.auth.session.OpeningResult;
import uk.gov.defra.trade.imports.auth.session.SessionSealer;
import uk.gov.defra.trade.imports.auth.session.Session;
import uk.gov.defra.trade.imports.auth.session.SessionRepository;
import uk.gov.defra.trade.imports.auth.signin.SignInRoundTrip;
import uk.gov.defra.trade.imports.auth.signin.SignInRoundTripRepository;

class CompleteSignInIT extends IntegrationBase {

  private static final String CODE = "code-1";
  private static final String RETURN_PATH = "/gbn-ag/notifications/123";

  @Autowired private SignInRoundTripRepository roundTrips;
  @Autowired private SessionRepository sessions;

  @Autowired private SessionSealer sealer;

  private IdmStub idm;

  private record Begun(String state, String bindingValue, SignInRoundTrip roundTrip) {}

  @BeforeEach
  void startWithNoSignInsOrSessionsAndIdmServingItsKeys() {
    roundTrips.deleteAll();
    sessions.deleteAll();
    idm = new IdmStub(usingStub(), MOCK_SERVER_CONTAINER.getEndpoint());
    idm.serveDiscoveryAndKeys();
  }

  private Begun beginSignIn() throws Exception {
    JsonNode begun = beginSignIn("{\"returnPath\":\"" + RETURN_PATH + "\"}");
    String state = queryOf(URI.create(begun.get("authorizeUrl").asText())).get("state");
    return new Begun(
        state, begun.get("bindingValue").asText(), roundTrips.findById(state).orElseThrow());
  }

  private MockHttpServletRequestBuilder completion(Map<String, String> body) {
    ObjectNode json = objectMapper.createObjectNode();
    body.forEach(json::put);
    return post("/sign-ins/completions")
        .contentType(MediaType.APPLICATION_JSON)
        .content(json.toString());
  }

  private ResultActions complete(Map<String, String> body) throws Exception {
    return mockMvc.perform(completion(body));
  }

  private ResultActions completeWithCode(Begun begun) throws Exception {
    return complete(
        Map.of("state", begun.state(), "code", CODE, "bindingValue", begun.bindingValue()));
  }

  private static void expectRefusal(ResultActions result, int status, String code)
      throws Exception {
    result
        .andExpect(status().is(status))
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.code").value(code));
  }

  private String sessionKeyIn(String sealedValue) {
    return ((OpeningResult.SessionKey) sealer.open(sealedValue)).sessionKey();
  }

  @Test
  void complete_shouldCreateTheSessionAtTheChosenOrganisationWithItsApprovedRoles() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce()).build());

    String answer =
        completeWithCode(begun)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.returnPath").value(RETURN_PATH))
            .andReturn()
            .getResponse()
            .getContentAsString();

    String sealedValue = objectMapper.readTree(answer).get("sealedSessionValue").asText();
    Session session =
        sessions.findById(base64Url(sessionKeyIn(sealedValue))).orElseThrow();
    assertThat(sealedValue).startsWith("1.");
    assertThat(session.subject()).isEqualTo("sub-luke");
    assertThat(session.provider()).isEqualTo("IDM");
    assertThat(session.displayName()).isEqualTo("Luke Skywalker");
    assertThat(session.organisationId()).isEqualTo("org-rebels");
    assertThat(session.organisationName()).isEqualTo("Rebels");
    assertThat(session.currentRelationshipId()).isEqualTo("rel-rebels");
    assertThat(session.roles()).containsExactly("Notifier");
    assertThat(session.lastSeenAt()).isEqualTo(session.createdAt());
    assertThat(Duration.between(session.createdAt(), session.absoluteExpiresAt()))
        .isEqualTo(Duration.ofHours(8));
    assertThat(Duration.between(session.absoluteExpiresAt(), session.deleteAt()))
        .isEqualTo(Duration.ofHours(24));
    assertThat(
            Instant.parse(objectMapper.readTree(answer).get("sessionAbsoluteExpiresAt").asText())
                .truncatedTo(ChronoUnit.MILLIS))
        .isEqualTo(session.absoluteExpiresAt());
    assertThat(roundTrips.existsById(begun.state())).isFalse();
  }

  @Test
  void complete_shouldCallIdmsDiscoveryKeysAndTokenEndpointsWithoutAnAcceptEncodingHeader()
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce()).build());

    completeWithCode(begun).andExpect(status().isCreated());

    assertThat(List.of(IdmStub.DISCOVERY_PATH, IdmStub.KEYS_PATH, IdmStub.TOKEN_PATH))
        .allSatisfy(path -> assertThat(usingStub().retrieveRecordedRequests(request().withPath(path)))
            .as(path)
            .isNotEmpty()
            .allSatisfy(call -> assertThat(call.containsHeader("Accept-Encoding")).isFalse()));
  }

  @Test
  void complete_shouldExchangeTheCodeWithTheClientSecretAndTheSignInsCodeVerifier() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce()).build());

    completeWithCode(begun).andExpect(status().isCreated());

    usingStub()
        .verify(
            request()
                .withMethod("POST")
                .withPath(IdmStub.TOKEN_PATH)
                .withBody(
                    params(
                        param("grant_type", "authorization_code"),
                        param("client_id", IdmStub.CLIENT_ID),
                        param("client_secret", IdmStub.CLIENT_SECRET),
                        param("code", CODE),
                        param("code_verifier", begun.roundTrip().codeVerifier()),
                        param("redirect_uri", "http://localhost:3004/auth/next/callback"))),
            VerificationTimes.once());
  }

  @Test
  void complete_shouldAnswerSignInUnknownWithTheTraceIdAndThePathCalled_whenNoRoundTripMatchesTheState()
      throws Exception {
    ResultActions result =
        mockMvc.perform(
            completion(Map.of("state", "no-such-state", "code", CODE, "bindingValue", "binding"))
                .header("x-cdp-request-id", "trace-1"));

    expectRefusal(result, 404, "sign-in-unknown");
    result
        .andExpect(jsonPath("$.traceId").value("trace-1"))
        .andExpect(jsonPath("$.instance").value("/sign-ins/completions"));
  }

  @Test
  void complete_shouldAnswerSignInUnknown_whenTheCallbackRepeats() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce()).build());
    completeWithCode(begun).andExpect(status().isCreated());

    expectRefusal(completeWithCode(begun), 404, "sign-in-unknown");
    assertThat(sessions.count()).isEqualTo(1);
  }

  @Test
  void complete_shouldAnswerSignInUnknownAndUseUpTheRoundTrip_whenItsDeleteAtHasPassed()
      throws Exception {
    Instant now = Instant.now();
    roundTrips.insert(
        new SignInRoundTrip(
            "state-expired",
            base64Url("binding"),
            "verifier",
            "nonce",
            RETURN_PATH,
            now.minus(Duration.ofMinutes(1)),
            now.minus(Duration.ofSeconds(1))));

    expectRefusal(
        complete(Map.of("state", "state-expired", "code", CODE, "bindingValue", "binding")),
        404,
        "sign-in-unknown");
    assertThat(roundTrips.existsById("state-expired")).isFalse();
  }

  @Test
  void complete_shouldAnswerSignInRefusedWithoutAskingIdmAndUseUpTheRoundTrip_whenTheBindingValueIsMissing()
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce()).build());

    expectRefusal(
        complete(Map.of("state", begun.state(), "code", CODE)), 422, "sign-in-refused");
    usingStub().verify(request().withPath(IdmStub.TOKEN_PATH), VerificationTimes.never());
    expectRefusal(completeWithCode(begun), 404, "sign-in-unknown");
  }

  @Test
  void complete_shouldAnswerSignInRefusedWithoutAskingIdm_whenTheBindingValueIsDifferent()
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce()).build());

    expectRefusal(
        complete(Map.of("state", begun.state(), "code", CODE, "bindingValue", "another-browser")),
        422,
        "sign-in-refused");
    usingStub().verify(request().withPath(IdmStub.TOKEN_PATH), VerificationTimes.never());
    assertThat(sessions.count()).isZero();
  }

  @Test
  void complete_shouldAnswerSignInRefusedWithoutAskingIdm_whenIdmSentAnError() throws Exception {
    Begun begun = beginSignIn();

    expectRefusal(
        complete(
            Map.of(
                "state", begun.state(),
                "error", "access_denied",
                "errorDescription", "The user cancelled",
                "bindingValue", begun.bindingValue())),
        422,
        "sign-in-refused");
    usingStub()
        .verify(request().withPath(IdmStub.TOKEN_PATH), VerificationTimes.never());
  }

  @Test
  void complete_shouldAnswerSignInRefused_whenIdmRefusesTheCode() throws Exception {
    Begun begun = beginSignIn();
    idm.refuseCodeWithInvalidGrant(CODE);

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
  }

  @Test
  void complete_shouldAnswerSignInRefused_whenTheIdTokenIsNotSignedByIdm() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCodeSignedByAnUnpublishedKeyUnderThePublishedKeyId(
        CODE, IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce()).build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
    assertThat(sessions.count()).isZero();
  }

  @Test
  void complete_shouldAnswerSignInRefused_whenTheIdTokenCarriesAnotherNonce() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebelsWithNonce("another-nonce").build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
  }

  @Test
  void complete_shouldAnswerSignInRefused_whenTheIdTokenIsForAnotherClient() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(
        CODE, IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce()).audience("another-client").build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
  }

  @Test
  void complete_shouldAnswerSignInRefused_whenTheIdTokenIsFromAnotherIssuer() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(
        CODE,
        IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce()).issuer("http://another.issuer").build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
  }

  @Test
  void complete_shouldAnswerSignInRefused_whenTheIdTokenHasExpired() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(
        CODE,
        IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce())
            .expirationTime(Date.from(Instant.now().minus(Duration.ofHours(1))))
            .build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
  }

  @Test
  void complete_shouldAnswerIdmUnusableAndUseUpTheRoundTrip_whenIdmsTokenEndpointFails()
      throws Exception {
    Begun begun = beginSignIn();
    idm.failTokenEndpoint();

    expectRefusal(completeWithCode(begun), 502, "idm-unavailable");
    assertThat(roundTrips.existsById(begun.state())).isFalse();
    assertThat(sessions.count()).isZero();
  }

  @ParameterizedTest
  @ValueSource(strings = {"not a key set", "", "{\"keys\":[]}"})
  void complete_shouldAnswerIdmUnusable_whenIdmsKeySetHoldsNoUsableKey(String keySet)
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce()).build());
    idm.serveKeysBody(keySet);

    expectRefusal(completeWithCode(begun), 502, "idm-unavailable");
  }

  @Test
  void complete_shouldAnswerSignInRefused_whenIdmsTokenResponseHoldsNoIdToken() throws Exception {
    Begun begun = beginSignIn();
    idm.answerEveryCodeWith("{\"token_type\":\"Bearer\",\"access_token\":\"opaque\"}");

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
  }

  @ParameterizedTest
  @ValueSource(strings = {"relationships", "roles"})
  void complete_shouldAnswerSignInRefused_whenAListClaimIsNotAList(String claim) throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(
        CODE,
        IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce()).claim(claim, "rel-rebels:x:3").build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
  }

  @ParameterizedTest
  @ValueSource(strings = {"relationships", "roles"})
  void complete_shouldAnswerSignInRefusedAndCreateNoSession_whenAListClaimHoldsANullEntry(String claim)
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(
        CODE,
        IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce())
            .claim(claim, Collections.singletonList(null))
            .build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
    assertThat(sessions.count()).isZero();
  }

  @ParameterizedTest
  @ValueSource(strings = {"relationships", "roles"})
  void complete_shouldAnswerSignInRefusedAndCreateNoSession_whenAListClaimIsNull(String claim)
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(
        CODE,
        IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce())
            .claim(claim, null)
            .serializeNullClaims(true)
            .build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
    assertThat(sessions.count()).isZero();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "sub",
        "aud",
        "exp",
        "nonce",
        "firstName",
        "lastName",
        "currentRelationshipId",
        "relationships",
        "roles"
      })
  void complete_shouldAnswerSignInRefusedAndCreateNoSession_whenTheIdTokenLacksAClaim(String claim)
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce()).claim(claim, null).build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
    assertThat(sessions.count()).isZero();
  }

  @ParameterizedTest
  @ValueSource(strings = {"sub", "firstName", "lastName", "currentRelationshipId"})
  void complete_shouldAnswerSignInRefusedAndCreateNoSession_whenANamingClaimIsBlank(String claim)
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce()).claim(claim, " ").build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
    assertThat(sessions.count()).isZero();
  }

  @Test
  void complete_shouldAnswerAccessRefused_whenNoRoleAtTheChosenOrganisationIsApproved()
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(
        CODE,
        IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce())
            .claim("currentRelationshipId", "rel-empire")
            .build());

    expectRefusal(completeWithCode(begun), 422, "access-refused");
    assertThat(sessions.count()).isZero();
  }

  @Test
  void complete_shouldAnswerSignInInconsistent_whenTheCurrentRelationshipIsNotAmongTheTokensRelationships()
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(
        CODE,
        IdmStub.lukeAtRebelsWithNonce(begun.roundTrip().nonce())
            .claim("currentRelationshipId", "rel-someone-else")
            .claim("roles", List.of("rel-someone-else:Notifier:3"))
            .build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-inconsistent");
    assertThat(sessions.count()).isZero();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"code\":\"code-1\"}",
        "{\"state\":\"state-1\"}",
        "{\"state\":\"state-1\",\"code\":\"code-1\",\"error\":\"access_denied\"}",
        "{\"state\":\"state-1\",\"code\":\"\"}",
        "{\"state\":\"state-1\",\"code\":\"   \"}",
        "{\"state\":\"state-1\",\"code\":\"code-1\",\"error\":\"\"}",
        "{\"state\":\"state-1\",\"error\":\"\"}",
        "{\"state\":\"state-1\",\"error\":\"   \"}",
        "not json"
      })
  void complete_shouldRefuseWith400_whenTheBodyHasNoStateOrNotExactlyOneNonBlankCodeOrError(String body)
      throws Exception {
    mockMvc
        .perform(
            post("/sign-ins/completions").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
  }
}
