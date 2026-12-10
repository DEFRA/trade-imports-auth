package uk.gov.defra.trade.imports.auth.session;

import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A signed-in user's session.
 *
 * @param sessionKeyHash the SHA-256 hash of the session key the cookie carries sealed
 * @param sessionRef a reference to the session that is not the key, for logs
 * @param subject the user, IDM's {@code sub}
 * @param provider who signed the user in
 * @param displayName the user's name, from the ID token
 * @param organisationId the organisation the user signed in for
 * @param organisationName that organisation's name
 * @param currentRelationshipId IDM's handle for the user's link to that organisation
 * @param roles the user's approved roles there
 * @param createdAt when the user signed in
 * @param lastSeenAt when the session was last used
 * @param absoluteExpiresAt when the session ends, however recently it was used
 * @param deleteAt when the TTL index deletes this record
 */
@Document("sessions")
public record Session(
    @Id String sessionKeyHash,
    String sessionRef,
    String subject,
    String provider,
    String displayName,
    String organisationId,
    String organisationName,
    String currentRelationshipId,
    List<String> roles,
    Instant createdAt,
    Instant lastSeenAt,
    Instant absoluteExpiresAt,
    Instant deleteAt) {}
