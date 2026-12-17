package uk.gov.defra.trade.imports.auth.session;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/**
 * A live session, as the session check answers it.
 *
 * @param displayName the user's name
 * @param organisationId the organisation the user signed in for
 * @param organisationName that organisation's name
 * @param roles the user's approved roles there
 * @param lastSeenAt when the session was last used, after this check
 */
public record SessionCheckResponse(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String displayName,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String organisationId,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String organisationName,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> roles,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant lastSeenAt) {

  static SessionCheckResponse of(Session session) {
    return new SessionCheckResponse(
        session.displayName(),
        session.organisationId(),
        session.organisationName(),
        session.roles(),
        session.lastSeenAt());
  }
}
