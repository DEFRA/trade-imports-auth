package uk.gov.defra.trade.imports.auth.session;

import org.springframework.http.HttpStatus;
import uk.gov.defra.trade.imports.auth.exceptions.RefusalCode;

/** A session check this service answers as not live, with its HTTP status and refusal code. */
public class SessionRefusal extends RuntimeException {

  enum Kind {
    UNKNOWN(HttpStatus.UNAUTHORIZED, RefusalCode.SESSION_UNKNOWN),
    EXPIRED(HttpStatus.UNAUTHORIZED, RefusalCode.SESSION_EXPIRED);

    private final HttpStatus status;
    private final RefusalCode code;

    Kind(HttpStatus status, RefusalCode code) {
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
    return kind.code.wireValue();
  }

  static SessionRefusal unknown() {
    return new SessionRefusal(Kind.UNKNOWN, "No session matches the session token");
  }

  static SessionRefusal expired() {
    return new SessionRefusal(Kind.EXPIRED, "The session has ended");
  }
}
