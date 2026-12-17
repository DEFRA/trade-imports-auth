package uk.gov.defra.trade.imports.auth.session;

/** What opening a sealed value gave: the session key, or why it did not open. */
public sealed interface OpenedValue {

  /**
   * The value opened.
   *
   * @param sessionKey the session key it sealed
   */
  record SessionKey(String sessionKey) implements OpenedValue {

    @Override
    public String toString() {
      return "SessionKey[sessionKey=<redacted>]";
    }
  }

  /**
   * The value did not open.
   *
   * @param reason why, naming no part of the value but a key version this service could use
   */
  record Refused(String reason) implements OpenedValue {}
}
