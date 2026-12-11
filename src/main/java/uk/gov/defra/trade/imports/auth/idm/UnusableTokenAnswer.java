package uk.gov.defra.trade.imports.auth.idm;

/** IDM refused the code, or answered with an ID token this service does not accept. */
public class IdmRefusedSignIn extends RuntimeException {

  public IdmRefusedSignIn(String message) {
    super(message);
  }

  public IdmRefusedSignIn(String message, Throwable cause) {
    super(message, cause);
  }
}
