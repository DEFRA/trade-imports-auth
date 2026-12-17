package uk.gov.defra.trade.imports.auth.signin;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/**
 * A completed sign-in.
 *
 * @param sealedSessionValue the sealed session key
 * @param returnPath the return path the sign-in began with
 * @param sessionAbsoluteExpiresAt when the session ends, however recently it was used
 */
public record CompleteSignInResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String sealedSessionValue,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String returnPath,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant sessionAbsoluteExpiresAt) {

  @Override
  public String toString() {
    return ("CompleteSignInResponse[sealedSessionValue=<redacted>, returnPath=%s,"
            + " sessionAbsoluteExpiresAt=%s]")
        .formatted(returnPath, sessionAbsoluteExpiresAt);
  }
}
