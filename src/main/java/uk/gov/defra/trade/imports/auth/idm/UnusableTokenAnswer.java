package uk.gov.defra.trade.imports.auth.idm;

/** IDM's token endpoint answered without an ID token this service accepts. */
public class UnusableTokenAnswer extends RuntimeException {

  public UnusableTokenAnswer(String message) {
    super(message);
  }

  public UnusableTokenAnswer(String message, Throwable cause) {
    super(message, cause);
  }
}
