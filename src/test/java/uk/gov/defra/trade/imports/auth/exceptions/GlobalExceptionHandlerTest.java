package uk.gov.defra.trade.imports.auth.exceptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

class GlobalExceptionHandlerTest {

  private GlobalExceptionHandler exceptionHandler;

  @BeforeEach
  void setUp() {
    exceptionHandler = new GlobalExceptionHandler();
    MDC.clear();
  }

  @AfterEach
  void tearDown() {
    MDC.clear();
  }

  @Test
  void handleValidationException_shouldReturnBadRequestWithFieldErrors() {
    MDC.put("trace.id", "test-trace-123");
    MethodArgumentNotValidException exception =
        validationExceptionWith(
            new FieldError("beginSignInRequest", "returnPath", "must not be blank"),
            new FieldError("completeSignInRequest", "state", "must not be blank"));

    ProblemDetail problemDetail = exceptionHandler.handleValidationException(exception);

    assertThat(problemDetail.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problemDetail.getTitle()).isEqualTo("Validation Error");
    assertThat(problemDetail.getDetail()).isEqualTo("Validation failed for one or more fields");
    assertThat(problemDetail.getType())
        .isEqualTo(URI.create("https://api.cdp.defra.cloud/problems/validation-error"));
    assertThat(problemDetail.getProperties())
        .containsEntry("traceId", "test-trace-123")
        .containsEntry(
            "errors", Map.of("returnPath", "must not be blank", "state", "must not be blank"));
  }

  @Test
  void handleValidationException_shouldOmitTraceId_whenMdcHasNone() {
    MethodArgumentNotValidException exception =
        validationExceptionWith(
            new FieldError("beginSignInRequest", "returnPath", "must not be blank"));

    ProblemDetail problemDetail = exceptionHandler.handleValidationException(exception);

    assertThat(problemDetail.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problemDetail.getProperties()).containsOnlyKeys("errors");
  }

  @Test
  void handleException_shouldReturnInternalServerError_forRuntimeException() {
    MDC.put("trace.id", "test-trace-999");
    RuntimeException exception = new RuntimeException("Unexpected failure");

    ProblemDetail problemDetail = exceptionHandler.handleException(exception);

    assertThat(problemDetail.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
    assertThat(problemDetail.getTitle()).isEqualTo("Internal Server Error");
    assertThat(problemDetail.getDetail())
        .isEqualTo("An unexpected error occurred. Please try again later.");
    assertThat(problemDetail.getType())
        .isEqualTo(URI.create("https://api.cdp.defra.cloud/problems/internal-error"));
    assertThat(problemDetail.getProperties()).containsEntry("traceId", "test-trace-999");
  }

  @Test
  void handleException_shouldReturnInternalServerError_forIllegalStateException() {
    IllegalStateException exception = new IllegalStateException("Invalid state");

    ProblemDetail problemDetail = exceptionHandler.handleException(exception);

    assertThat(problemDetail.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
  }

  @Test
  void handleException_shouldReturnInternalServerError_forIllegalArgumentException() {
    IllegalArgumentException exception = new IllegalArgumentException("Invalid argument");

    ProblemDetail problemDetail = exceptionHandler.handleException(exception);

    assertThat(problemDetail.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
  }

  @Test
  void handleException_shouldOmitTraceId_whenMdcHasNone() {
    RuntimeException exception = new RuntimeException("Error");

    ProblemDetail problemDetail = exceptionHandler.handleException(exception);

    assertThat(problemDetail.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
    assertThat(problemDetail.getProperties()).isNull();
  }

  private MethodArgumentNotValidException validationExceptionWith(FieldError... fieldErrors) {
    try {
      Method anyMethod = getClass().getDeclaredMethod("setUp");
      BindingResult bindingResult = mock(BindingResult.class);
      when(bindingResult.getFieldErrors()).thenReturn(List.of(fieldErrors));
      return new MethodArgumentNotValidException(new MethodParameter(anyMethod, -1), bindingResult);
    } catch (NoSuchMethodException e) {
      throw new IllegalStateException(e);
    }
  }
}
