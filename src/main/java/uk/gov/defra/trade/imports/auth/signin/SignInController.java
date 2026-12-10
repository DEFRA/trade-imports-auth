package uk.gov.defra.trade.imports.auth.signin;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Signing a user in through IDM, for the INS front door. */
@RestController
@RequestMapping("/sign-ins")
@RequiredArgsConstructor
public class SignInController {

  private final SignInService signInService;

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(operationId = "begin-sign-in", summary = "Begin a sign-in")
  public BeginSignInResponse begin(@Valid @RequestBody BeginSignInRequest request) {
    return signInService.begin(request);
  }

  @PostMapping("/completions")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(operationId = "complete-sign-in", summary = "Complete a sign-in")
  public CompleteSignInResponse complete(@Valid @RequestBody CompleteSignInRequest request) {
    return signInService.complete(request);
  }
}
