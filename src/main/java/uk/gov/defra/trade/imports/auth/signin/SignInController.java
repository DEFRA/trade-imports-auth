package uk.gov.defra.trade.imports.auth.signin;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Signing a user in through IDM, for the INS front door. */
@RestController
@RequestMapping("/sign-ins")
@RequiredArgsConstructor
@Tag(name = "sign-ins", description = "Signing a user in through IDM")
public class SignInController {

  private static final String PROBLEM_JSON = "application/problem+json";

  private final SignInService signInService;

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      operationId = "begin-sign-in",
      summary = "Begin a sign-in",
      responses = {
        @ApiResponse(responseCode = "201", description = "Sign-in begun"),
        @ApiResponse(
            responseCode = "400",
            description =
                "The return path or relationship id is not accepted, or the body is malformed",
            content =
                @Content(
                    mediaType = PROBLEM_JSON,
                    schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
            responseCode = "502",
            description = "idm-unavailable",
            content =
                @Content(
                    mediaType = PROBLEM_JSON,
                    schema = @Schema(implementation = ProblemDetail.class)))
      })
  public BeginSignInResponse begin(@Valid @RequestBody BeginSignInRequest request) {
    return signInService.begin(request);
  }

  @PostMapping("/completions")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      operationId = "complete-sign-in",
      summary = "Complete a sign-in",
      responses = {
        @ApiResponse(responseCode = "201", description = "Signed in"),
        @ApiResponse(
            responseCode = "400",
            description =
                "The body does not name exactly one non-blank code or error, or is malformed",
            content =
                @Content(
                    mediaType = PROBLEM_JSON,
                    schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
            responseCode = "404",
            description = "sign-in-unknown",
            content =
                @Content(
                    mediaType = PROBLEM_JSON,
                    schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
            responseCode = "422",
            description = "sign-in-refused, access-refused or sign-in-inconsistent",
            content =
                @Content(
                    mediaType = PROBLEM_JSON,
                    schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(
            responseCode = "502",
            description = "idm-unavailable",
            content =
                @Content(
                    mediaType = PROBLEM_JSON,
                    schema = @Schema(implementation = ProblemDetail.class)))
      })
  public CompleteSignInResponse complete(@Valid @RequestBody CompleteSignInRequest request) {
    return signInService.complete(request);
  }
}
