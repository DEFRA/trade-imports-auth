package uk.gov.defra.trade.imports.auth.signin;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class SignInRecordsTest {

  private static final String STATE = "state-value-1";
  private static final String CODE = "code-value-1";
  private static final String BINDING = "binding-value-1";
  private static final String SEALED = "1.sealed-value-1";

  @Test
  void beginSignInResponse_shouldPrintTheBindingExpiryWithTheAuthorizeUrlAndBindingValueRedacted() {
    String printed =
        new BeginSignInResponse(
                "http://idm.test/authorize?state=" + STATE, BINDING, Instant.EPOCH)
            .toString();

    assertThat(printed)
        .isEqualTo(
            "BeginSignInResponse[authorizeUrl=<redacted>, bindingValue=<redacted>,"
                + " bindingExpiresAt=1970-01-01T00:00:00Z]");
  }

  @Test
  void completeSignInRequest_shouldPrintEveryComponentWithTheStateCodeAndBindingValueRedacted() {
    String printed = new CompleteSignInRequest(STATE, CODE, null, null, BINDING).toString();

    assertThat(printed)
        .isEqualTo(
            "CompleteSignInRequest[state=<redacted>, code=<redacted>, error=null,"
                + " errorDescription=null, bindingValue=<redacted>]");
  }

  @Test
  void completeSignInRequest_shouldPrintIdmsErrorAndItsDescriptionWithNoRedaction_whenTheCodeAndBindingValueAreMissing() {
    String printed =
        new CompleteSignInRequest(STATE, null, "access_denied", "AADB2C90091", null).toString();

    assertThat(printed)
        .isEqualTo(
            "CompleteSignInRequest[state=<redacted>, code=null, error=access_denied,"
                + " errorDescription=AADB2C90091, bindingValue=null]");
  }

  @Test
  void completeSignInResponse_shouldPrintTheReturnPathAndAbsoluteExpiryWithTheSealedValueRedacted() {
    String printed = new CompleteSignInResponse(SEALED, "/gbn-ag", Instant.EPOCH).toString();

    assertThat(printed)
        .isEqualTo(
            "CompleteSignInResponse[sealedSessionValue=<redacted>, returnPath=/gbn-ag,"
                + " sessionAbsoluteExpiresAt=1970-01-01T00:00:00Z]");
  }
}
