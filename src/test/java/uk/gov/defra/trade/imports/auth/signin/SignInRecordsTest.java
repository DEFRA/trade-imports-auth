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
  void beginSignInResponse_printsNeitherTheAuthorizeUrlNorTheBindingValue() {
    String printed =
        new BeginSignInResponse(
                "http://idm.test/authorize?state=" + STATE, BINDING, Instant.EPOCH)
            .toString();

    assertThat(printed).doesNotContain(STATE, BINDING);
  }

  @Test
  void completeSignInRequest_printsNeitherTheStateNorTheCodeNorTheBindingValue() {
    String printed = new CompleteSignInRequest(STATE, CODE, null, null, BINDING).toString();

    assertThat(printed).doesNotContain(STATE, CODE, BINDING);
  }

  @Test
  void completeSignInResponse_printsTheReturnPathButNotTheSealedValue() {
    String printed = new CompleteSignInResponse(SEALED, "/gbn-ag", Instant.EPOCH).toString();

    assertThat(printed).doesNotContain(SEALED).contains("/gbn-ag");
  }
}
