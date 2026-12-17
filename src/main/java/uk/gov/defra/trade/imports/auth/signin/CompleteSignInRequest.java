package uk.gov.defra.trade.imports.auth.signin;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A request to complete a sign-in, from IDM's callback.
 *
 * @param state the {@code state} IDM sent back
 * @param code the code IDM sent back, or null when it sent an error
 * @param error the error IDM sent back instead of a code, or null
 * @param errorDescription the description IDM sent with its error, or null
 * @param bindingValue the binding cookie's value, or null when the browser holds none
 */
public record CompleteSignInRequest(
    @NotBlank @Size(max = 256) String state,
    @Size(max = 4096) @Pattern(regexp = NOT_BLANK, message = MUST_NOT_BE_BLANK) String code,
    @Size(max = 256) @Pattern(regexp = NOT_BLANK, message = MUST_NOT_BE_BLANK) String error,
    @Size(max = 1024) String errorDescription,
    @Size(max = 256) String bindingValue) {

  private static final String NOT_BLANK = ".*\\S.*";
  private static final String MUST_NOT_BE_BLANK = "must not be blank";

  @JsonIgnore
  @AssertTrue(message = "must name exactly one of code and error")
  public boolean isCodeOrError() {
    return (code == null) != (error == null);
  }

  @Override
  public String toString() {
    return "CompleteSignInRequest[state=%s, code=%s, error=%s, errorDescription=%s, bindingValue=%s]"
        .formatted(
            redacted(state), redacted(code), error, errorDescription, redacted(bindingValue));
  }

  private static String redacted(String secret) {
    return secret == null ? null : "<redacted>";
  }
}
