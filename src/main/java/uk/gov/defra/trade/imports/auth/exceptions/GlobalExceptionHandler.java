package uk.gov.defra.trade.imports.auth.exceptions;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import uk.gov.defra.trade.imports.auth.idm.IdmUnavailable;
import uk.gov.defra.trade.imports.auth.session.SessionRefusal;
import uk.gov.defra.trade.imports.auth.signin.SignInRefusal;

/** Answers each error as an RFC 9457 problem, carrying the request's trace id when it has one. */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

  private static final String MDC_TRACE_ID = "trace.id";

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ProblemDetail handleValidationException(MethodArgumentNotValidException ex) {
    log.warn("Validation error (trace: {})", MDC.get(MDC_TRACE_ID), ex);

    ProblemDetail problemDetail = validationProblem("Validation failed for one or more fields");
    Map<String, String> errors = new HashMap<>();
    for (FieldError error : ex.getBindingResult().getFieldErrors()) {
      errors.put(error.getField(), error.getDefaultMessage());
    }
    problemDetail.setProperty("errors", errors);
    return problemDetail;
  }

  @ExceptionHandler(SignInRefusal.class)
  public ProblemDetail handleSignInRefusal(SignInRefusal refusal) {
    ProblemDetail problemDetail =
        problem(
            refusal.getStatus(),
            refusal.getMessage(),
            refusal.getCode(),
            "Sign-in not completed");
    problemDetail.setProperty("code", refusal.getCode());
    return problemDetail;
  }

  @ExceptionHandler(SessionRefusal.class)
  public ProblemDetail handleSessionRefusal(SessionRefusal refusal) {
    ProblemDetail problemDetail =
        problem(HttpStatus.UNAUTHORIZED, refusal.getMessage(), refusal.getCode(), "Session not live");
    problemDetail.setProperty("code", refusal.getCode());
    return problemDetail;
  }

  @ExceptionHandler(MissingRequestHeaderException.class)
  public ProblemDetail handleMissingHeader(MissingRequestHeaderException ex) {
    log.warn("Missing request header (trace: {})", MDC.get(MDC_TRACE_ID), ex);

    ProblemDetail problemDetail =
        validationProblem("The " + ex.getHeaderName() + " header is missing");
    problemDetail.setProperty("errors", Map.of(ex.getHeaderName(), "is required"));
    return problemDetail;
  }

  @ExceptionHandler(IdmUnavailable.class)
  public ProblemDetail handleIdmUnavailable(IdmUnavailable ex) {
    ProblemDetail problemDetail =
        problem(HttpStatus.BAD_GATEWAY, "IDM is unavailable", "idm-unavailable", "IDM unavailable");
    problemDetail.setProperty("code", "idm-unavailable");
    return problemDetail;
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ProblemDetail handleUnreadableBody(HttpMessageNotReadableException ex) {
    log.warn("Unreadable request body (trace: {})", MDC.get(MDC_TRACE_ID), ex);

    return validationProblem("The request body is not readable JSON");
  }

  @ExceptionHandler(RuntimeException.class)
  public ProblemDetail handleException(RuntimeException ex) {
    log.error("Unexpected error (trace: {}): {}", MDC.get(MDC_TRACE_ID), ex.getMessage(), ex);

    return problem(
        HttpStatus.INTERNAL_SERVER_ERROR,
        "An unexpected error occurred. Please try again later.",
        "internal-error",
        "Internal Server Error");
  }

  private static ProblemDetail validationProblem(String detail) {
    return problem(HttpStatus.BAD_REQUEST, detail, "validation-error", "Validation Error");
  }

  private static ProblemDetail problem(
      HttpStatusCode status, String detail, String problemName, String title) {
    ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, detail);
    problemDetail.setType(URI.create("https://api.cdp.defra.cloud/problems/" + problemName));
    problemDetail.setTitle(title);
    String traceId = MDC.get(MDC_TRACE_ID);
    if (traceId != null) {
      problemDetail.setProperty("traceId", traceId);
    }
    return problemDetail;
  }
}
