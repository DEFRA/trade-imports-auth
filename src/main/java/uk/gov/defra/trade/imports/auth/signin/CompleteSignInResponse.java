package uk.gov.defra.trade.imports.auth.signin;

/**
 * A completed sign-in.
 *
 * @param sealedSessionValue the sealed session key, which the session cookie carries
 * @param returnPath the return path the sign-in began with
 */
public record CompleteSignInResponse(String sealedSessionValue, String returnPath) {

  @Override
  public String toString() {
    return "CompleteSignInResponse[sealedSessionValue=<redacted>, returnPath=%s]"
        .formatted(returnPath);
  }
}
