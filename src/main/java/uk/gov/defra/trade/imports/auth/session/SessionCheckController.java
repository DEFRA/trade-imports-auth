package uk.gov.defra.trade.imports.auth.session;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/sessions")
@RequiredArgsConstructor
@Tag(name = "sessions", description = "Checking a signed-in user's session")
public class SessionCheckController {

  private final SessionCheckService sessionCheckService;

  @PostMapping("/checks")
  @Operation(
      operationId = "check-and-mark-session",
      summary = "Check a session, and mark it seen on the user's own page load",
      responses = {
        @ApiResponse(responseCode = "200", description = "The session is live"),
        @ApiResponse(
            responseCode = "400",
            description = "The Ins-Session-Token header is missing"),
        @ApiResponse(responseCode = "401", description = "session-unknown or session-expired")
      })
  public SessionCheckResponse checkAndMarkSeen(
      @RequestHeader("Ins-Session-Token") String sessionToken,
      @RequestHeader(name = "Ins-Browser-Fetch-Site", required = false) String fetchSite,
      @RequestHeader(name = "Ins-Browser-Fetch-Mode", required = false) String fetchMode,
      @RequestHeader(name = "Ins-Browser-Fetch-Dest", required = false) String fetchDest,
      @RequestHeader(name = "Ins-Browser-Accept", required = false) String browserAccept) {
    return sessionCheckService.checkAndMarkSeen(
        sessionToken, new BrowserRequest(fetchSite, fetchMode, fetchDest, browserAccept));
  }
}
