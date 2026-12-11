package uk.gov.defra.trade.imports.auth.signin;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import uk.gov.defra.trade.imports.auth.idm.IdToken;

/**
 * What a validated ID token grants: the organisation the user signed in for and their approved
 * roles there, or the refusal that stops the sign-in.
 */
sealed interface RoleGrant {

  String APPROVED_STATUS = "3";
  int RELATIONSHIP_PARTS = 6;
  int ROLE_PARTS = 3;

  /**
   * The organisation the user signed in for, and their approved roles there.
   *
   * @param organisationId the organisation's id
   * @param organisationName the organisation's name
   * @param roleNames the names of the user's roles there with status 3, Complete (approved)
   */
  record Granted(String organisationId, String organisationName, List<String> roleNames)
      implements RoleGrant {}

  /**
   * A refused sign-in.
   *
   * @param refusal the refusal
   */
  record Refused(SignInRefusal refusal) implements RoleGrant {}

  /**
   * Decides what the token grants. The token is inconsistent when its {@code
   * currentRelationshipId} is not one of its relationships, and access is refused when the user
   * holds no approved role there.
   *
   * @param token a validated ID token
   * @return the grant, or the refusal
   */
  static RoleGrant of(IdToken token) {
    Optional<String[]> current =
        token.relationships().stream()
            .map(entry -> entry.split(":", -1))
            .filter(RoleGrant::isWellFormedRelationship)
            .filter(parts -> parts[0].equals(token.currentRelationshipId()))
            .findFirst();
    if (current.isEmpty()) {
      return new Refused(SignInRefusal.inconsistent(token.currentRelationshipId()));
    }

    List<String> approvedRoleNames =
        token.roles().stream()
            .map(entry -> entry.split(":", -1))
            .filter(RoleGrant::isWellFormedRole)
            .filter(parts -> parts[0].equals(token.currentRelationshipId()))
            .filter(parts -> parts[2].equals(APPROVED_STATUS))
            .map(parts -> parts[1])
            .toList();
    if (approvedRoleNames.isEmpty()) {
      return new Refused(SignInRefusal.accessRefused(token.currentRelationshipId()));
    }

    String[] relationship = current.get();
    return new Granted(relationship[1], organisationNameOf(relationship), approvedRoleNames);
  }

  /**
   * Counts the token's relationship and role entries that are malformed, which {@link #of} leaves
   * out.
   *
   * @param token a validated ID token
   * @return how many entries are malformed
   */
  static long malformedEntriesIn(IdToken token) {
    long relationships =
        token.relationships().stream()
            .map(entry -> entry.split(":", -1))
            .filter(parts -> !isWellFormedRelationship(parts))
            .count();
    long roles =
        token.roles().stream()
            .map(entry -> entry.split(":", -1))
            .filter(parts -> !isWellFormedRole(parts))
            .count();
    return relationships + roles;
  }

  private static boolean isWellFormedRelationship(String[] parts) {
    return parts.length >= RELATIONSHIP_PARTS
        && !parts[0].isBlank()
        && !parts[1].isBlank()
        && !organisationNameOf(parts).isBlank();
  }

  private static boolean isWellFormedRole(String[] parts) {
    return parts.length == ROLE_PARTS && Arrays.stream(parts).noneMatch(String::isBlank);
  }

  private static String organisationNameOf(String[] relationship) {
    int partsAfterName = RELATIONSHIP_PARTS - 3;
    return String.join(
        ":", Arrays.copyOfRange(relationship, 2, relationship.length - partsAfterName));
  }
}
