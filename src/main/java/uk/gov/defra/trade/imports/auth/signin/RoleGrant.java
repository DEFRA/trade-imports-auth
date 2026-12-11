package uk.gov.defra.trade.imports.auth.signin;

import java.util.List;
import java.util.Optional;
import uk.gov.defra.trade.imports.auth.idm.IdTokenClaims;
import uk.gov.defra.trade.imports.auth.idm.IdTokenClaims.Relationship;
import uk.gov.defra.trade.imports.auth.idm.IdTokenClaims.Role;

sealed interface RoleGrant {

  record Granted(String organisationId, String organisationName, List<String> roleNames)
      implements RoleGrant {}

  record Refused(SignInRefusal refusal) implements RoleGrant {}

  static RoleGrant of(IdTokenClaims claims) {
    String currentRelationshipId = claims.currentRelationshipId();
    Optional<Relationship> current =
        claims.relationships().stream()
            .filter(relationship -> relationship.relationshipId().equals(currentRelationshipId))
            .findFirst();
    if (current.isEmpty()) {
      return new Refused(SignInRefusal.inconsistent(currentRelationshipId));
    }

    List<String> approvedRoleNames =
        claims.roles().stream()
            .filter(role -> role.relationshipId().equals(currentRelationshipId))
            .filter(Role::isApproved)
            .map(Role::name)
            .toList();
    if (approvedRoleNames.isEmpty()) {
      return new Refused(SignInRefusal.accessRefused(currentRelationshipId));
    }

    return new Granted(
        current.get().organisationId(), current.get().organisationName(), approvedRoleNames);
  }
}
