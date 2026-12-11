package uk.gov.defra.trade.imports.auth.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockserver.model.HttpRequest.request;
import static org.mockserver.model.Parameter.param;
import static org.mockserver.model.ParameterBody.params;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockserver.verify.VerificationTimes;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import uk.gov.defra.trade.imports.auth.session.SealedValues;
import uk.gov.defra.trade.imports.auth.session.Session;
import uk.gov.defra.trade.imports.auth.session.SessionRepository;
import uk.gov.defra.trade.imports.auth.signin.SignInRoundTrip;
import uk.gov.defra.trade.imports.auth.signin.SignInRoundTripRepository;

class CompleteSignInIT extends IntegrationBase {

  private static final String CODE = "code-1";
  private static final String RETURN_PATH = "/gbn-ag/notifications/123";

  @Autowired private SignInRoundTripRepository roundTrips;
  @Autowired private SessionRepository sessions;
  @Autowired private MongoTemplate mongoTemplate;
  @Autowired private ObjectMapper objectMapper;

  @Value("${session.sealing-key}")
  private String sealingKey;

  private IdmStub idm;

  private record Begun(String state, String bindingValue, SignInRoundTrip roundTrip) {}

  @BeforeEach
  void startWithNoSignInsOrSessions() {
    roundTrips.deleteAll();
    sessions.deleteAll();
    idm = new IdmStub(usingStub(), MOCK_SERVER_CONTAINER.getEndpoint());
    idm.serveDiscoveryAndKeys();
  }

  private Begun beginSignIn() throws Exception {
    String answer =
        mockMvc
            .perform(
                post("/sign-ins")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"returnPath\":\"" + RETURN_PATH + "\"}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    JsonNode begun = objectMapper.readTree(answer);
    String state = stateOf(URI.create(begun.get("authorizeUrl").asText()));
    return new Begun(
        state, begun.get("bindingValue").asText(), roundTrips.findById(state).orElseThrow());
  }

  private static String stateOf(URI authorizeUrl) {
    Map<String, String> query =
        Arrays.stream(authorizeUrl.getRawQuery().split("&"))
            .map(pair -> pair.split("=", 2))
            .collect(
                Collectors.toMap(
                    pair -> pair[0], pair -> URLDecoder.decode(pair[1], StandardCharsets.UTF_8)));
    return query.get("state");
  }

  private ResultActions complete(Map<String, String> body) throws Exception {
    ObjectNode json = objectMapper.createObjectNode();
    body.forEach(json::put);
    return mockMvc.perform(
        post("/sign-ins/completions")
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.toString()));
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

  private String sessionKeyIn(String sealedValue) throws Exception {
    return SealedValues.open(sealingKey, sealedValue);
  }

  private static String sha256Base64Url(String value) throws Exception {
    byte[] digest =
        MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
    return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
  }

  @Test
  void complete_createsTheSessionAtTheChosenOrganisationWithItsApprovedRoles() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebels(begun.roundTrip().nonce()).build());

    String answer =
        completeWithCode(begun)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.returnPath").value(RETURN_PATH))
            .andReturn()
            .getResponse()
            .getContentAsString();

    String sealedValue = objectMapper.readTree(answer).get("sealedSessionValue").asText();
    Session session =
        sessions.findById(sha256Base64Url(sessionKeyIn(sealedValue))).orElseThrow();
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
    assertThat(roundTrips.existsById(begun.state())).isFalse();
  }

  @Test
  void complete_exchangesTheCodeWithTheClientSecretAndTheSignInsCodeVerifier() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebels(begun.roundTrip().nonce()).build());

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
                        param("client_secret", "integration-test-client-secret"),
                        param("code", CODE),
                        param("code_verifier", begun.roundTrip().codeVerifier()),
                        param("redirect_uri", "http://localhost:3004/auth/next/callback"))),
            VerificationTimes.once());
  }

  @Test
  void complete_answersSignInUnknownWhenNoRoundTripMatchesTheState() throws Exception {
    expectRefusal(
        complete(Map.of("state", "no-such-state", "code", CODE, "bindingValue", "binding")),
        404,
        "sign-in-unknown");
  }

  @Test
  void complete_answersSignInUnknownWhenTheCallbackRepeats() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebels(begun.roundTrip().nonce()).build());
    completeWithCode(begun).andExpect(status().isCreated());

    expectRefusal(completeWithCode(begun), 404, "sign-in-unknown");
    assertThat(sessions.count()).isEqualTo(1);
  }

  @Test
  void complete_answersSignInUnknownAndUsesUpTheRoundTripWhenItIsOlderThan10Minutes()
      throws Exception {
    Instant beganAt = Instant.now().minus(Duration.ofMinutes(11));
    roundTrips.insert(
        new SignInRoundTrip(
            "state-expired",
            sha256Base64Url("binding"),
            "verifier",
            "nonce",
            RETURN_PATH,
            beganAt,
            Instant.now().plus(Duration.ofMinutes(1))));

    expectRefusal(
        complete(Map.of("state", "state-expired", "code", CODE, "bindingValue", "binding")),
        404,
        "sign-in-unknown");
    assertThat(roundTrips.existsById("state-expired")).isFalse();
  }

  @Test
  void complete_answersSignInRefusedWithoutAskingIdmAndUsesUpTheRoundTripWhenTheBindingValueIsMissing()
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebels(begun.roundTrip().nonce()).build());

    expectRefusal(
        complete(Map.of("state", begun.state(), "code", CODE)), 422, "sign-in-refused");
    usingStub().verify(request().withPath(IdmStub.TOKEN_PATH), VerificationTimes.never());
    expectRefusal(completeWithCode(begun), 404, "sign-in-unknown");
  }

  @Test
  void complete_answersSignInRefusedWithoutAskingIdmWhenTheBindingValueIsDifferent()
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebels(begun.roundTrip().nonce()).build());

    expectRefusal(
        complete(Map.of("state", begun.state(), "code", CODE, "bindingValue", "another-browser")),
        422,
        "sign-in-refused");
    usingStub().verify(request().withPath(IdmStub.TOKEN_PATH), VerificationTimes.never());
    assertThat(sessions.count()).isZero();
  }

  @Test
  void complete_answersSignInRefusedWithoutAskingIdmWhenIdmSentAnError() throws Exception {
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
  void complete_answersSignInRefusedWhenIdmRefusesTheCode() throws Exception {
    Begun begun = beginSignIn();
    idm.refuseCode(CODE);

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
  }

  @Test
  void complete_answersSignInRefusedWhenTheIdTokenIsNotSignedByIdm() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCodeSignedByAnotherKey(CODE, IdmStub.lukeAtRebels(begun.roundTrip().nonce()).build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
    assertThat(sessions.count()).isZero();
  }

  @Test
  void complete_answersSignInRefusedWhenTheIdTokenCarriesAnotherNonce() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebels("another-nonce").build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
  }

  @Test
  void complete_answersSignInRefusedWhenTheIdTokenIsForAnotherClient() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(
        CODE, IdmStub.lukeAtRebels(begun.roundTrip().nonce()).audience("another-client").build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
  }

  @Test
  void complete_answersSignInRefusedWhenTheIdTokenIsFromAnotherIssuer() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(
        CODE,
        IdmStub.lukeAtRebels(begun.roundTrip().nonce()).issuer("http://another.issuer").build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
  }

  @Test
  void complete_answersSignInRefusedWhenTheIdTokenHasExpired() throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(
        CODE,
        IdmStub.lukeAtRebels(begun.roundTrip().nonce())
            .expirationTime(Date.from(Instant.now().minus(Duration.ofHours(1))))
            .build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
  }

  @Test
  void complete_answersIdmUnavailableAndUsesUpTheRoundTripWhenIdmsTokenEndpointFails()
      throws Exception {
    Begun begun = beginSignIn();
    idm.failTokenEndpoint();

    expectRefusal(completeWithCode(begun), 502, "idm-unavailable");
    assertThat(roundTrips.existsById(begun.state())).isFalse();
    assertThat(sessions.count()).isZero();
  }

  @ParameterizedTest
  @ValueSource(strings = {"not a key set", "", "{\"keys\":[]}"})
  void complete_answersIdmUnavailableWhenIdmsKeySetHoldsNoUsableKey(String keySet)
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebels(begun.roundTrip().nonce()).build());
    idm.serveKeysBody(keySet);

    expectRefusal(completeWithCode(begun), 502, "idm-unavailable");
  }

  @Test
  void complete_answersSignInRefusedWhenIdmsTokenResponseHoldsNoIdToken() throws Exception {
    Begun begun = beginSignIn();
    idm.answerEveryCodeWith("{\"token_type\":\"Bearer\",\"access_token\":\"opaque\"}");

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
  }

  @ParameterizedTest
  @ValueSource(strings = {"relationships", "roles"})
  void complete_answersSignInRefusedWhenAListClaimIsNotAList(String claim) throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(
        CODE,
        IdmStub.lukeAtRebels(begun.roundTrip().nonce()).claim(claim, "rel-rebels:x:3").build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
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
  void complete_answersSignInRefusedAndCreatesNoSessionWhenTheIdTokenLacksAClaim(String claim)
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebels(begun.roundTrip().nonce()).claim(claim, null).build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
    assertThat(sessions.count()).isZero();
  }

  @ParameterizedTest
  @ValueSource(strings = {"sub", "firstName", "lastName", "currentRelationshipId"})
  void complete_answersSignInRefusedAndCreatesNoSessionWhenANamingClaimIsBlank(String claim)
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(CODE, IdmStub.lukeAtRebels(begun.roundTrip().nonce()).claim(claim, " ").build());

    expectRefusal(completeWithCode(begun), 422, "sign-in-refused");
    assertThat(sessions.count()).isZero();
  }

  @Test
  void complete_answersAccessRefusedWhenNoRoleAtTheChosenOrganisationIsApproved()
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(
        CODE,
        IdmStub.lukeAtRebels(begun.roundTrip().nonce())
            .claim("currentRelationshipId", "rel-empire")
            .build());

    expectRefusal(completeWithCode(begun), 422, "access-refused");
    assertThat(sessions.count()).isZero();
  }

  @Test
  void complete_answersSignInInconsistentWhenTheCurrentRelationshipIsNotOneOfTheTokens()
      throws Exception {
    Begun begun = beginSignIn();
    idm.answerCode(
        CODE,
        IdmStub.lukeAtRebels(begun.roundTrip().nonce())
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
        "not json"
      })
  void complete_refusesABodyWithNoStateOrNotExactlyOneNonBlankCodeOrErrorWith400(String body)
      throws Exception {
    mockMvc
        .perform(
            post("/sign-ins/completions").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
  }

  @Test
  void sessionsHaveATtlIndexOnDeleteAt() {
    IndexInfo index =
        mongoTemplate.indexOps(Session.class).getIndexInfo().stream()
            .filter(info -> info.getName().equals("session_delete_at_ttl"))
            .findFirst()
            .orElseThrow();

    assertThat(index.getIndexFields()).extracting("key").containsExactly("deleteAt");
    assertThat(index.getExpireAfter()).contains(Duration.ZERO);
  }
}
