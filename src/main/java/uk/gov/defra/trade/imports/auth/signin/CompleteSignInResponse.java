package uk.gov.defra.trade.imports.auth.signin;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A completed sign-in.
 *
 * @param sealedSessionValue the sealed session key, which the session cookie carries
 * @param returnPath the return path the sign-in began with
 */
public record CompleteSignInResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String sealedSessionValue,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String returnPath) {

  @Override
  public String toString() {
    return "CompleteSignInResponse[sealedSessionValue=<redacted>, returnPath=%s]"
        .formatted(returnPath);
  }
}
