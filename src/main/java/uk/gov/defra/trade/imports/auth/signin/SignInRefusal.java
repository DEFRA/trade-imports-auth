package uk.gov.defra.trade.imports.auth.signin;

import org.springframework.http.HttpStatus;

/** A sign-in this service refuses to complete, with its HTTP status and refusal code. */
public class SignInRefusal extends RuntimeException {

  enum Kind {
    UNKNOWN(HttpStatus.NOT_FOUND, "sign-in-unknown", false),
    REFUSED(HttpStatus.UNPROCESSABLE_ENTITY, "sign-in-refused", false),
    ACCESS_REFUSED(HttpStatus.UNPROCESSABLE_ENTITY, "access-refused", false),
    INCONSISTENT(HttpStatus.UNPROCESSABLE_ENTITY, "sign-in-inconsistent", true);

    private final HttpStatus status;
    private final String code;
    private final boolean idmAtFault;

    Kind(HttpStatus status, String code, boolean idmAtFault) {
      this.status = status;
      this.code = code;
      this.idmAtFault = idmAtFault;
    }
  }

  private final Kind kind;

  private SignInRefusal(Kind kind, String detail) {
    super(detail);
    this.kind = kind;
  }

  /**
   * The HTTP status the refusal is answered with.
   *
   * @return the status
   */
  public HttpStatus getStatus() {
    return kind.status;
  }

  /**
   * The refusal's code.
   *
   * @return the code, such as {@code sign-in-unknown}
   */
  public String getCode() {
    return kind.code;
  }

  boolean isIdmAtFault() {
    return kind.idmAtFault;
  }

  static SignInRefusal unknown() {
    return new SignInRefusal(
        Kind.UNKNOWN, "No sign-in matches the state: it expired or was already used");
  }

  static SignInRefusal refused(String detail) {
    return new SignInRefusal(Kind.REFUSED, detail);
  }

  static SignInRefusal accessRefused(String relationshipId) {
    return new SignInRefusal(
        Kind.ACCESS_REFUSED, "No approved role at relationship " + relationshipId);
  }

  static SignInRefusal inconsistent(String relationshipId) {
    return new SignInRefusal(
        Kind.INCONSISTENT,
        "The token's current relationship "
            + relationshipId
            + " is not one of its readable relationships");
  }
}
