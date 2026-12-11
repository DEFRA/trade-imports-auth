package uk.gov.defra.trade.imports.auth.session;

import org.springframework.http.HttpStatus;

/** A session check this service answers as not live, with its HTTP status and refusal code. */
public class SessionRefusal extends RuntimeException {

  enum Kind {
    UNKNOWN(HttpStatus.UNAUTHORIZED, "session-unknown"),
    EXPIRED(HttpStatus.UNAUTHORIZED, "session-expired");

    private final HttpStatus status;
    private final String code;

    Kind(HttpStatus status, String code) {
      this.status = status;
      this.code = code;
    }
  }

  private final Kind kind;

  private SessionRefusal(Kind kind, String detail) {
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
   * @return {@code session-unknown} or {@code session-expired}
   */
  public String getCode() {
    return kind.code;
  }

  static SessionRefusal unknown() {
    return new SessionRefusal(Kind.UNKNOWN, "No session matches the session token");
  }

  static SessionRefusal expired() {
    return new SessionRefusal(Kind.EXPIRED, "The session has ended");
  }
}
