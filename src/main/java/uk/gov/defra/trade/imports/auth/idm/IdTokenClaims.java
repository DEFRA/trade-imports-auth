package uk.gov.defra.trade.imports.auth.idm;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * The claims of a validated IDM ID token that a session is built from.
 *
 * @param subject the user, IDM's {@code sub}
 * @param firstName the user's first name
 * @param lastName the user's last name
 * @param currentRelationshipId the relationship the user signed in for
 * @param relationships the user's relationships, from the readable entries of the {@code
 *     relationships} claim
 * @param roles the user's roles, from the readable entries of the {@code roles} claim
 * @param unreadableEntries the {@code relationships} and {@code roles} entries that are in
 *     neither list because they could not be read
 */
public record IdTokenClaims(
    String subject,
    String firstName,
    String lastName,
    String currentRelationshipId,
    List<Relationship> relationships,
    List<Role> roles,
    List<String> unreadableEntries) {

  /**
   * A user's relationship to an organisation.
   *
   * @param relationshipId IDM's id for the relationship
   * @param organisationId the organisation's id
   * @param organisationName the organisation's name
   */
  public record Relationship(
      String relationshipId, String organisationId, String organisationName) {

    private static Optional<Relationship> read(String entry) {
      int partsAfterOrganisationName = 3;
      String[] parts = entry.split(":", -1);
      if (parts.length < 3 + partsAfterOrganisationName) {
        return Optional.empty();
      }
      String organisationName =
          String.join(
              ":", Arrays.copyOfRange(parts, 2, parts.length - partsAfterOrganisationName));
      if (parts[0].isBlank() || parts[1].isBlank() || organisationName.isBlank()) {
        return Optional.empty();
      }
      return Optional.of(new Relationship(parts[0], parts[1], organisationName));
    }
  }

  /**
   * A role a user holds through one of their relationships.
   *
   * @param relationshipId the relationship the role is held through
   * @param name the role's name
   * @param status IDM's status for the role
   */
  public record Role(String relationshipId, String name, String status) {

    /**
     * Whether IDM has approved the role: its status is 3, Complete (approved).
     *
     * @return true when the role is approved
     */
    public boolean isApproved() {
      return "3".equals(status);
    }

    private static Optional<Role> read(String entry) {
      String[] parts = entry.split(":", -1);
      if (parts.length != 3 || Arrays.stream(parts).anyMatch(String::isBlank)) {
        return Optional.empty();
      }
      return Optional.of(new Role(parts[0], parts[1], parts[2]));
    }
  }

  static IdTokenClaims read(
      String subject,
      String firstName,
      String lastName,
      String currentRelationshipId,
      List<String> relationshipEntries,
      List<String> roleEntries) {
    List<String> unreadableEntries = new ArrayList<>();
    return new IdTokenClaims(
        subject,
        firstName,
        lastName,
        currentRelationshipId,
        readEach(relationshipEntries, Relationship::read, unreadableEntries),
        readEach(roleEntries, Role::read, unreadableEntries),
        List.copyOf(unreadableEntries));
  }

  private static <T> List<T> readEach(
      List<String> entries, Function<String, Optional<T>> reader, List<String> unreadableEntries) {
    List<T> read = new ArrayList<>();
    for (String entry : entries) {
      reader.apply(entry).ifPresentOrElse(read::add, () -> unreadableEntries.add(entry));
    }
    return List.copyOf(read);
  }
}
