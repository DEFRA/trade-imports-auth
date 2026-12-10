package uk.gov.defra.trade.imports.auth.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockserver.model.HttpRequest.request;
import static org.mockserver.model.HttpResponse.response;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.http.MediaType;
import uk.gov.defra.trade.imports.auth.signin.SignInRoundTrip;
import uk.gov.defra.trade.imports.auth.signin.SignInRoundTripRepository;

class BeginSignInIT extends IntegrationBase {

  private static final String INTERNAL_AUTHORIZATION_ENDPOINT =
      "http://idm.internal.test:3200/b2c_1a_signupsignin/oauth2/v2.0/authorize";

  @Autowired private SignInRoundTripRepository roundTrips;
  @Autowired private MongoTemplate mongoTemplate;
  @Autowired private ObjectMapper objectMapper;

  @BeforeEach
  void startWithNoRoundTrips() {
    roundTrips.deleteAll();
  }

  private void serveIdmDiscovery() {
    usingStub()
        .when(request().withMethod("GET").withPath(IDM_DISCOVERY_PATH))
        .respond(
            response()
                .withStatusCode(200)
                .withHeader("Content-Type", "application/json")
                .withBody(
                    "{\"authorization_endpoint\":\"" + INTERNAL_AUTHORIZATION_ENDPOINT + "\"}"));
  }

  private JsonNode begin(String body) throws Exception {
    String answer =
        mockMvc
            .perform(post("/sign-ins").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return objectMapper.readTree(answer);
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

  private static String sha256Base64Url(String value) throws Exception {
    byte[] digest =
        MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
    return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
  }

  @Test
  void begin_keepsTheRoundTripAndAnswersWithTheBrowserFacingAuthorizeUrlAndBindingValue()
      throws Exception {
    serveIdmDiscovery();

    JsonNode begun = begin("{\"returnPath\":\"/gbn-ag/notifications/123?tab=documents\"}");

    URI authorizeUrl = URI.create(begun.get("authorizeUrl").asText());
    Map<String, String> query = queryOf(authorizeUrl);
    SignInRoundTrip roundTrip = roundTrips.findById(query.get("state")).orElseThrow();

    assertThat(authorizeUrl.getScheme() + "://" + authorizeUrl.getAuthority() + authorizeUrl.getPath())
        .isEqualTo("http://idm.browser.test/b2c_1a_signupsignin/oauth2/v2.0/authorize");
    assertThat(query)
        .containsEntry("client_id", "trade-imports-auth-test")
        .containsEntry("redirect_uri", "http://localhost:3004/auth/next/callback")
        .containsEntry("response_type", "code")
        .containsEntry("response_mode", "query")
        .containsEntry("scope", "openid offline_access trade-imports-auth-test")
        .containsEntry("p", "b2c_1a_signupsignin")
        .containsEntry("serviceId", "service-1")
        .containsEntry("nonce", roundTrip.nonce())
        .containsEntry("code_challenge", sha256Base64Url(roundTrip.codeVerifier()))
        .containsEntry("code_challenge_method", "S256")
        .doesNotContainKeys("relationshipId", "forceReselection");
    assertThat(roundTrip.bindingValueHash())
        .isEqualTo(sha256Base64Url(begun.get("bindingValue").asText()));
    assertThat(roundTrip.returnPath()).isEqualTo("/gbn-ag/notifications/123?tab=documents");
    assertThat(Duration.between(roundTrip.beganAt(), roundTrip.deleteAt()))
        .isEqualTo(Duration.ofMinutes(10));
  }

  @Test
  void begin_asksIdmToPreSelectTheRelationshipAndShowItsPickerAgain() throws Exception {
    serveIdmDiscovery();

    JsonNode begun =
        begin(
            "{\"returnPath\":\"/\",\"relationshipId\":\"relationship-1\",\"forceReselection\":true}");

    assertThat(queryOf(URI.create(begun.get("authorizeUrl").asText())))
        .containsEntry("relationshipId", "relationship-1")
        .containsEntry("forceReselection", "true");
  }

  @Test
  void begin_givesEachSignInItsOwnStateAndBindingValue() throws Exception {
    serveIdmDiscovery();

    JsonNode first = begin("{\"returnPath\":\"/\"}");
    JsonNode second = begin("{\"returnPath\":\"/\"}");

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
        "{\"returnPath\":\"https://evil.example/\"}",
        "{\"returnPath\":\"/\",\"relationshipId\":\"12345678901234567890123456789012345678901234567890123456789012345\"}",
        "not json"
      })
  void begin_refusesABodyWithNoReturnPathOrABadOneWith400AndKeepsNothing(String body)
      throws Exception {
    serveIdmDiscovery();

    mockMvc
        .perform(post("/sign-ins").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

    assertThat(roundTrips.count()).isZero();
  }

  @Test
  void begin_refusesAReturnPathLongerThan2048Characters() throws Exception {
    serveIdmDiscovery();
    String returnPath = "/" + "a".repeat(2048);

    mockMvc
        .perform(
            post("/sign-ins")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"returnPath\":\"" + returnPath + "\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void begin_answers500WhenIdmsDiscoveryDocumentIsUnavailable() throws Exception {
    usingStub()
        .when(request().withMethod("GET").withPath(IDM_DISCOVERY_PATH))
        .respond(response().withStatusCode(503));

    mockMvc
        .perform(
            post("/sign-ins").contentType(MediaType.APPLICATION_JSON).content("{\"returnPath\":\"/\"}"))
        .andExpect(status().isInternalServerError())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
  }

  @Test
  void roundTripsHaveATtlIndexOnDeleteAt() {
    IndexInfo index =
        mongoTemplate.indexOps(SignInRoundTrip.class).getIndexInfo().stream()
            .filter(info -> info.getName().equals("sign_in_round_trip_delete_at_ttl"))
            .findFirst()
            .orElseThrow();

    assertThat(index.getIndexFields()).extracting("key").containsExactly("deleteAt");
    assertThat(index.getExpireAfter()).contains(Duration.ZERO);
  }
}
