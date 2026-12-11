package uk.gov.defra.trade.imports.auth.session;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import uk.gov.defra.trade.imports.auth.exceptions.Problem;

/** Checking a session, for a journey frontend serving a page. */
@RestController
@RequestMapping("/sessions")
@RequiredArgsConstructor
@Tag(name = "sessions", description = "Checking a signed-in user's session")
public class SessionCheckController {

  private static final String PROBLEM_JSON = "application/problem+json";

  private final SessionCheckService sessionCheckService;

  @PostMapping("/checks")
  @Operation(
      operationId = "check-session",
      summary = "Check a session",
      responses = {
        @ApiResponse(responseCode = "200", description = "The session is live"),
        @ApiResponse(
            responseCode = "400",
            description = "The Ins-Session-Token header is missing",
            content =
                @Content(
                    mediaType = PROBLEM_JSON,
                    schema = @Schema(implementation = Problem.class))),
        @ApiResponse(
            responseCode = "401",
            description = "session-unknown or session-expired",
            content =
                @Content(
                    mediaType = PROBLEM_JSON,
                    schema = @Schema(implementation = Problem.class)))
      })
  public SessionCheckResponse check(
      @RequestHeader("Ins-Session-Token") String sessionToken,
      @RequestHeader(name = "Ins-Browser-Fetch-Site", required = false) String fetchSite,
      @RequestHeader(name = "Ins-Browser-Fetch-Mode", required = false) String fetchMode,
      @RequestHeader(name = "Ins-Browser-Fetch-Dest", required = false) String fetchDest,
      @RequestHeader(name = "Ins-Browser-Accept", required = false) String browserAccept) {
    return sessionCheckService.check(
        sessionToken, new BrowserRequest(fetchSite, fetchMode, fetchDest, browserAccept));
  }
}
