package uk.gov.defra.trade.imports.auth.exceptions;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

/**
 * The RFC 9457 problem every error answer carries, as the API description shows it.
 *
 * @param type the problem's URI
 * @param title a short summary
 * @param status the HTTP status
 * @param detail what went wrong
 * @param code the refusal, for the caller to act on
 * @param traceId the caller's CDP tracing header value, when it sent one
 * @param errors on a 400, a message for each field or header at fault
 */
@Schema(name = "Problem")
public record Problem(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "uri-reference") String type,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int status,
    String detail,
    @Schema(
            allowableValues = {
              "sign-in-unknown",
              "sign-in-refused",
              "access-refused",
              "sign-in-inconsistent",
              "idm-unavailable",
              "session-unknown",
              "session-expired"
            })
        String code,
    String traceId,
    Map<String, String> errors) {}
