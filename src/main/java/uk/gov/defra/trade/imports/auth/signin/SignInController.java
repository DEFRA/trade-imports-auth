package uk.gov.defra.trade.imports.auth.signin;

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
  public BeginSignInResponse begin(@Valid @RequestBody BeginSignInRequest request) {
    return signInService.begin(request);
  }

  @PostMapping("/completions")
  @ResponseStatus(HttpStatus.CREATED)
  public CompleteSignInResponse complete(@Valid @RequestBody CompleteSignInRequest request) {
    return signInService.complete(request);
  }
}
