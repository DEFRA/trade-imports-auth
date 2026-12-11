package uk.gov.defra.trade.imports.auth.signin;

/**
 * A begun sign-in.
 *
 * @param authorizeUrl IDM's authorize URL, on the origin the browser can reach
 * @param bindingValue the value the front door's binding cookie carries
 */
public record BeginSignInResponse(String authorizeUrl, String bindingValue) {

  @Override
  public String toString() {
    return "BeginSignInResponse[authorizeUrl=<redacted>, bindingValue=<redacted>]";
  }
}
