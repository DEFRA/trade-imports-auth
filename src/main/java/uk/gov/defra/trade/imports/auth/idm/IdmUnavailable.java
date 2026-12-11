package uk.gov.defra.trade.imports.auth.idm;

/** IDM could not be reached, failed, or served a discovery document or key set this service cannot use. */
public class IdmUnavailable extends RuntimeException {

  public IdmUnavailable(String message) {
    super(message);
  }

  public IdmUnavailable(String message, Throwable cause) {
    super(message, cause);
  }
}
