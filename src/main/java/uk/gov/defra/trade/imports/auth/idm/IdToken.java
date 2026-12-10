package uk.gov.defra.trade.imports.auth.idm;

import java.util.List;

/**
 * The claims of a validated IDM ID token that a session is built from.
 *
 * @param subject the user, IDM's {@code sub}
 * @param firstName the user's first name
 * @param lastName the user's last name
 * @param currentRelationshipId the relationship the user signed in for
 * @param relationships the user's relationships, each {@code
 *     relationshipId:organisationId:organisationName:organisationLoa:relationship:relationshipLoa}
 * @param roles the user's roles, each {@code relationshipId:roleName:status}
 */
public record IdToken(
    String subject,
    String firstName,
    String lastName,
    String currentRelationshipId,
    List<String> relationships,
    List<String> roles) {}
