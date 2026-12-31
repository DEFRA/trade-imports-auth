package uk.gov.defra.trade.imports.auth.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.defra.trade.imports.auth.SignInTestSupport.queryOf;

import java.net.URI;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import uk.gov.defra.trade.imports.auth.testsupport.JsonBodies;

class ErrorBodiesIT extends IntegrationBase {

  private static final String TRACE_HEADER = "x-cdp-request-id";

  @Autowired private TestRestTemplate restTemplate;

  private IdmStub idm;

  @BeforeEach
  void serveIdmDiscoveryAndKeys() {
    idm = new IdmStub(usingStub(), MOCK_SERVER_CONTAINER.getEndpoint());
    idm.serveDiscoveryAndKeys();
  }

  private static MockHttpServletRequestBuilder postJson(String path, String body) {
    return post(path).contentType(MediaType.APPLICATION_JSON).content(body);
  }

  @Test
  void beginWithoutAReturnPath_shouldAnswerTheValidationProblemNamingTheField() throws Exception {
    mockMvc.perform(postJson("/sign-ins", "{}").header(TRACE_HEADER, "trace-validation"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json("""
            {
              "type": "https://api.cdp.defra.cloud/problems/validation-error",
              "title": "Validation Error",
              "status": 400,
              "detail": "Validation failed for one or more fields",
              "instance": "/sign-ins",
              "traceId": "trace-validation",
              "errors": {"returnPath": "must not be blank"}
            }
            """, JsonCompareMode.STRICT));
  }

  @Test
  void beginWithABodyThatIsNotJson_shouldAnswerTheValidationProblemForAnUnreadableBody()
      throws Exception {
    mockMvc.perform(postJson("/sign-ins", "not json").header(TRACE_HEADER, "trace-unreadable"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json("""
            {
              "type": "https://api.cdp.defra.cloud/problems/validation-error",
              "title": "Validation Error",
              "status": 400,
              "detail": "The request body is not readable JSON",
              "instance": "/sign-ins",
              "traceId": "trace-unreadable"
            }
            """, JsonCompareMode.STRICT));
  }

  @Test
  void checkWithoutASessionToken_shouldAnswerTheValidationProblemNamingTheHeader()
      throws Exception {
    mockMvc.perform(post("/sessions/checks").header(TRACE_HEADER, "trace-header"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json("""
            {
              "type": "https://api.cdp.defra.cloud/problems/validation-error",
              "title": "Validation Error",
              "status": 400,
              "detail": "The Ins-Session-Token header is missing",
              "instance": "/sessions/checks",
              "traceId": "trace-header",
              "errors": {"Ins-Session-Token": "is required"}
            }
            """, JsonCompareMode.STRICT));
  }

  @Test
  void checkWithATokenThatDoesNotOpen_shouldAnswerTheSessionUnknownProblem() throws Exception {
    mockMvc.perform(post("/sessions/checks")
            .header("Ins-Session-Token", "not-a-sealed-token")
            .header(TRACE_HEADER, "trace-session"))
        .andExpect(status().isUnauthorized())
        .andExpect(content().json("""
            {
              "type": "https://api.cdp.defra.cloud/problems/session-unknown",
              "title": "Session not live",
              "status": 401,
              "detail": "No session matches the session token",
              "instance": "/sessions/checks",
              "code": "session-unknown",
              "traceId": "trace-session"
            }
            """, JsonCompareMode.STRICT));
  }

  @Test
  void completeWithAnUnknownState_shouldAnswerTheSignInUnknownProblem() throws Exception {
    mockMvc.perform(postJson("/sign-ins/completions",
                "{\"state\":\"no-such-state\",\"code\":\"code-1\",\"bindingValue\":\"binding\"}")
            .header(TRACE_HEADER, "trace-unknown"))
        .andExpect(status().isNotFound())
        .andExpect(content().json("""
            {
              "type": "https://api.cdp.defra.cloud/problems/sign-in-unknown",
              "title": "Sign-in not completed",
              "status": 404,
              "detail": "No sign-in matches the state: it expired or was already used",
              "instance": "/sign-ins/completions",
              "code": "sign-in-unknown",
              "traceId": "trace-unknown"
            }
            """, JsonCompareMode.STRICT));
  }

  @Test
  void completeWithoutTheBindingValue_shouldAnswerTheSignInRefusedProblem() throws Exception {
    String state =
        queryOf(URI.create(beginSignIn("{\"returnPath\":\"/\"}").get("authorizeUrl").asText()))
            .get("state");

    mockMvc.perform(postJson("/sign-ins/completions",
                "{\"state\":\"%s\",\"code\":\"code-1\"}".formatted(state))
            .header(TRACE_HEADER, "trace-refused"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(content().json("""
            {
              "type": "https://api.cdp.defra.cloud/problems/sign-in-refused",
              "title": "Sign-in not completed",
              "status": 422,
              "detail": "The binding value is missing or different",
              "instance": "/sign-ins/completions",
              "code": "sign-in-refused",
              "traceId": "trace-refused"
            }
            """, JsonCompareMode.STRICT));
  }

  @Test
  void beginWhileIdmsDiscoveryDocumentFails_shouldAnswerTheIdmUnavailableProblem()
      throws Exception {
    idm.failDiscovery();

    mockMvc.perform(postJson("/sign-ins", "{\"returnPath\":\"/\"}")
            .header(TRACE_HEADER, "trace-idm"))
        .andExpect(status().isBadGateway())
        .andExpect(content().json("""
            {
              "type": "https://api.cdp.defra.cloud/problems/idm-unavailable",
              "title": "IDM unusable",
              "status": 502,
              "detail": "IDM could not be reached, failed, or answered with something this service cannot use",
              "instance": "/sign-ins",
              "code": "idm-unavailable",
              "traceId": "trace-idm"
            }
            """, JsonCompareMode.STRICT));
  }

  @Test
  void unknownPath_shouldAnswerTheNotFoundErrorBody() {
    ResponseEntity<String> response = restTemplate.getForEntity("/no-such-path", String.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    JsonBodies.strictExceptFieldMatching("timestamp", "\\d{4}-\\d{2}-\\d{2}T.+").assertIsMatch("""
        {
          "timestamp": "2026-01-01T00:00:00.000+00:00",
          "status": 404,
          "error": "Not Found",
          "path": "/no-such-path"
        }
        """, response.getBody());
  }
}
