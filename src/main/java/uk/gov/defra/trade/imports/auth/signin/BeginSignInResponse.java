package uk.gov.defra.trade.imports.auth.signin;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A begun sign-in.
 *
 * @param authorizeUrl IDM's authorize URL, on the origin the browser can reach
 * @param bindingValue the value the front door's binding cookie carries
 */
public record BeginSignInResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String authorizeUrl,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String bindingValue) {

  @Override
  public String toString() {
    return "BeginSignInResponse[authorizeUrl=<redacted>, bindingValue=<redacted>]";
  }
}
