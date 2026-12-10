package uk.gov.defra.trade.imports.auth.signin;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** A sign-in this service refuses to complete, with the code the front door acts on. */
@Getter
public class SignInRefusal extends RuntimeException {

  private final HttpStatus status;
  private final String code;

  private SignInRefusal(HttpStatus status, String code, String detail) {
    super(detail);
    this.status = status;
    this.code = code;
  }

  static SignInRefusal unknown() {
    return new SignInRefusal(
        HttpStatus.NOT_FOUND,
        "sign-in-unknown",
        "No sign-in matches the state: it expired or was already used");
  }

  static SignInRefusal refused(String detail) {
    return new SignInRefusal(HttpStatus.UNPROCESSABLE_ENTITY, "sign-in-refused", detail);
  }

  static SignInRefusal accessRefused(String relationshipId) {
    return new SignInRefusal(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "access-refused",
        "No approved role at relationship " + relationshipId);
  }

  static SignInRefusal inconsistent(String relationshipId) {
    return new SignInRefusal(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "sign-in-inconsistent",
        "The token's current relationship " + relationshipId + " is not one of its relationships");
  }
}
