package uk.gov.defra.trade.imports.auth.signin;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/**
 * A begun sign-in.
 *
 * @param authorizeUrl IDM's authorize URL, on the origin the browser can reach
 * @param bindingValue the value the front door's binding cookie carries
 * @param bindingExpiresAt when the sign-in can no longer be completed, which the binding cookie
 *     lives until
 */
public record BeginSignInResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String authorizeUrl,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String bindingValue,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant bindingExpiresAt) {

  @Override
  public String toString() {
    return "BeginSignInResponse[authorizeUrl=<redacted>, bindingValue=<redacted>, bindingExpiresAt=%s]"
        .formatted(bindingExpiresAt);
  }
}
