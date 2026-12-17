package uk.gov.defra.trade.imports.auth.session;

/** What opening a sealed value gave: the session key, or why it did not open. */
public sealed interface OpeningResult {

  /**
   * The value opened.
   *
   * @param sessionKey the session key it sealed
   */
  record SessionKey(String sessionKey) implements OpeningResult {

    @Override
    public String toString() {
      return "SessionKey[sessionKey=<redacted>]";
    }
  }

  /**
   * The value did not open.
   *
   * @param reason why the value did not open
   */
  record Refused(String reason) implements OpeningResult {}
}
