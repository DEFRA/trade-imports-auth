package uk.gov.defra.trade.imports.auth.idm;

/** IDM could not be reached, failed, or answered with something this service cannot use. */
public class IdmUnusable extends RuntimeException {

  public IdmUnusable(String message) {
    super(message);
  }

  public IdmUnusable(String message, Throwable cause) {
    super(message, cause);
  }
}
