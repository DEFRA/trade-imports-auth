package uk.gov.defra.trade.imports.auth.exceptions;

import com.fasterxml.jackson.annotation.JsonValue;

/** The {@code code} an error response names its refusal with, for the caller to act on. */
public enum RefusalCode {
  SIGN_IN_UNKNOWN("sign-in-unknown"),
  SIGN_IN_REFUSED("sign-in-refused"),
  ACCESS_REFUSED("access-refused"),
  SIGN_IN_INCONSISTENT("sign-in-inconsistent"),
  IDM_UNAVAILABLE("idm-unavailable"),
  SESSION_UNKNOWN("session-unknown"),
  SESSION_EXPIRED("session-expired");

  private final String wireValue;

  RefusalCode(String wireValue) {
    this.wireValue = wireValue;
  }

  /**
   * The code as an error response carries it.
   *
   * @return the code, such as {@code sign-in-unknown}
   */
  @JsonValue
  public String wireValue() {
    return wireValue;
  }
}
