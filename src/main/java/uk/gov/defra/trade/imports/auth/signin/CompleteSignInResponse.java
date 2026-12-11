package uk.gov.defra.trade.imports.auth.signin;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/**
 * A completed sign-in.
 *
 * @param sealedSessionValue the sealed session key, which the session cookie carries
 * @param returnPath the return path the sign-in began with
 * @param sessionAbsoluteExpiresAt the session's absolute end, which the session cookie lives until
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
