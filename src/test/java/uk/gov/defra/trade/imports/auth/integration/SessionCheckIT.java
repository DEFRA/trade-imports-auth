package uk.gov.defra.trade.imports.auth.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.defra.trade.imports.auth.SignInTestSupport.sha256Base64Url;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import uk.gov.defra.trade.imports.auth.session.Session;
import uk.gov.defra.trade.imports.auth.session.SessionRepository;
import uk.gov.defra.trade.imports.auth.session.SessionSealer;

class SessionCheckIT extends IntegrationBase {

  private static final String SESSION_KEY = "session-key-1";
  private static final String BROWSER_ACCEPT =
      "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8";

  @Autowired private SessionRepository sessions;
  @Autowired private SessionSealer sealer;

  @BeforeEach
  void startWithNoSessions() {
    sessions.deleteAll();
  }

  private Session keepSession(Instant lastSeenAt, Instant absoluteExpiresAt) {
    Instant createdAt = absoluteExpiresAt.minus(Duration.ofHours(8));
    return sessions.insert(
        new Session(
            sha256Base64Url(SESSION_KEY),
            "session-ref-1",
            "subject-luke",
            "IDM",
            "Luke Skywalker",
            "org-rebels",
            "Rebels",
            "rel-rebels",
            List.of("Notifier"),
            createdAt,
            lastSeenAt,
            absoluteExpiresAt,
            absoluteExpiresAt.plus(Duration.ofHours(24))));
  }

  private Session keepLiveSessionLastSeen(Duration ago) {
    Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    return keepSession(now.minus(ago), now.plus(Duration.ofHours(4)));
  }

  private static MockHttpServletRequestBuilder checkFor(String sessionToken) {
    return post("/sessions/checks").header("Ins-Session-Token", sessionToken);
  }

  private static MockHttpServletRequestBuilder ownPageLoad(MockHttpServletRequestBuilder check) {
    return pageLoadFrom("same-origin", check);
  }

  private static MockHttpServletRequestBuilder pageLoadFrom(
      String fetchSite, MockHttpServletRequestBuilder check) {
    return check
        .header("Ins-Browser-Fetch-Site", fetchSite)
        .header("Ins-Browser-Fetch-Mode", "navigate")
        .header("Ins-Browser-Fetch-Dest", "document")
        .header("Ins-Browser-Accept", BROWSER_ACCEPT);
  }

  private Instant storedLastSeenAt() {
    return sessions.findById(sha256Base64Url(SESSION_KEY)).orElseThrow().lastSeenAt();
  }

  private static void expectRefusal(ResultActions result, String code) throws Exception {
    result
        .andExpect(status().isUnauthorized())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.code").value(code));
  }

  @Test
  void check_shouldAnswerTheSessionAndMoveLastSeenAtToNow_whenTheBrowsersRequestIsTheUsersOwnPageLoad()
      throws Exception {
    keepLiveSessionLastSeen(Duration.ofMinutes(4));
    Instant checkedFrom = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    String answer =
        mockMvc
            .perform(ownPageLoad(checkFor(sealer.seal(SESSION_KEY))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

    JsonNode checked = objectMapper.readTree(answer);
    Instant answeredLastSeenAt = Instant.parse(checked.get("lastSeenAt").asText());
    assertThat(checked.get("displayName").asText()).isEqualTo("Luke Skywalker");
    assertThat(checked.get("organisationId").asText()).isEqualTo("org-rebels");
    assertThat(checked.get("organisationName").asText()).isEqualTo("Rebels");
    assertThat(checked.get("roles")).hasSize(1);
    assertThat(checked.get("roles").get(0).asText()).isEqualTo("Notifier");
    assertThat(answeredLastSeenAt).isAfterOrEqualTo(checkedFrom).isEqualTo(storedLastSeenAt());
  }

  @Test
  void check_shouldAnswerTheSessionAndLeaveLastSeenAt_whenTheBrowsersRequestIsNotAPageLoad()
      throws Exception {
    Instant lastSeenAt = keepLiveSessionLastSeen(Duration.ofMinutes(4)).lastSeenAt();

    mockMvc
        .perform(
            checkFor(sealer.seal(SESSION_KEY))
                .header("Ins-Browser-Fetch-Site", "same-origin")
                .header("Ins-Browser-Fetch-Mode", "cors")
                .header("Ins-Browser-Fetch-Dest", "empty")
                .header("Ins-Browser-Accept", "application/json"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.lastSeenAt").value(lastSeenAt.toString()));

    assertThat(storedLastSeenAt()).isEqualTo(lastSeenAt);
  }

  @Test
  void check_shouldLeaveLastSeenAt_whenAnotherSiteStartedTheNavigation() throws Exception {
    Instant lastSeenAt = keepLiveSessionLastSeen(Duration.ofMinutes(4)).lastSeenAt();

    mockMvc
        .perform(pageLoadFrom("cross-site", checkFor(sealer.seal(SESSION_KEY))))
        .andExpect(status().isOk());

    assertThat(storedLastSeenAt()).isEqualTo(lastSeenAt);
  }

  @Test
  void check_shouldAnswerSessionExpiredAndLeaveLastSeenAt_whenTheSessionIsUnusedForLongerThanItsIdleLifetime()
      throws Exception {
    Instant lastSeenAt = keepLiveSessionLastSeen(Duration.ofMinutes(31)).lastSeenAt();

    expectRefusal(
        mockMvc.perform(ownPageLoad(checkFor(sealer.seal(SESSION_KEY)))), "session-expired");

    assertThat(storedLastSeenAt()).isEqualTo(lastSeenAt);
  }

  @Test
  void check_shouldAnswerTheSession_whenItWasLastUsedJustInsideItsIdleLifetime() throws Exception {
    keepLiveSessionLastSeen(Duration.ofMinutes(29));

    mockMvc
        .perform(ownPageLoad(checkFor(sealer.seal(SESSION_KEY))))
        .andExpect(status().isOk());
  }

  @Test
  void check_shouldAnswerSessionExpired_whenItsAbsoluteExpiryHasPassed() throws Exception {
    Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    keepSession(now.minus(Duration.ofMinutes(1)), now.minus(Duration.ofSeconds(1)));

    expectRefusal(
        mockMvc.perform(ownPageLoad(checkFor(sealer.seal(SESSION_KEY)))), "session-expired");
  }

  @Test
  void check_shouldAnswerSessionUnknown_whenNoSessionMatchesTheToken() throws Exception {
    keepLiveSessionLastSeen(Duration.ofMinutes(4));

    expectRefusal(
        mockMvc.perform(ownPageLoad(checkFor(sealer.seal("another-session-key")))),
        "session-unknown");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "not-a-sealed-value", "1.AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"})
  void check_shouldAnswerSessionUnknown_whenTheTokenDoesNotOpen(String sessionToken)
      throws Exception {
    keepLiveSessionLastSeen(Duration.ofMinutes(4));

    expectRefusal(mockMvc.perform(ownPageLoad(checkFor(sessionToken))), "session-unknown");
  }

  @Test
  void check_shouldAnswer400NamingTheHeader_whenTheSessionTokenIsMissing() throws Exception {
    mockMvc
        .perform(ownPageLoad(post("/sessions/checks")))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.errors['Ins-Session-Token']").value("is required"));
  }
}
