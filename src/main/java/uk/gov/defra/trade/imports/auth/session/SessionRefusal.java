package uk.gov.defra.trade.imports.auth.session;

/** A session check this service answers as not live, with its refusal code. */
public class SessionRefusal extends RuntimeException {

  private final String code;

  private SessionRefusal(String code, String detail) {
    super(detail);
    this.code = code;
  }

  /**
   * The refusal's code.
   *
   * @return {@code session-unknown} or {@code session-expired}
   */
  public String getCode() {
    return code;
  }

  static SessionRefusal unknown() {
    return new SessionRefusal("session-unknown", "No session matches the session token");
  }

  static SessionRefusal expired() {
    return new SessionRefusal("session-expired", "The session has ended");
  }
}
