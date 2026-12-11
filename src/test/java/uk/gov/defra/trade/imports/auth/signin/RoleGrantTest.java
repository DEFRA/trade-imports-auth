package uk.gov.defra.trade.imports.auth.signin;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import uk.gov.defra.trade.imports.auth.idm.IdTokenClaims;
import uk.gov.defra.trade.imports.auth.idm.IdTokenClaims.Relationship;
import uk.gov.defra.trade.imports.auth.idm.IdTokenClaims.Role;

class RoleGrantTest {

  private static final List<Relationship> LUKES_RELATIONSHIPS =
      List.of(
          new Relationship("rel-rebels", "org-rebels", "Rebels"),
          new Relationship("rel-jedi", "org-jedi", "Jedi"),
          new Relationship("rel-empire", "org-empire", "Empire"));

  private static IdTokenClaims lukeSignedInFor(String currentRelationshipId, List<Role> roles) {
    return new IdTokenClaims(
        "sub-luke",
        "Luke",
        "Skywalker",
        currentRelationshipId,
        LUKES_RELATIONSHIPS,
        roles,
        List.of());
  }

  private static String refusalCodeOf(RoleGrant grant) {
    assertThat(grant).isInstanceOf(RoleGrant.Refused.class);
    return ((RoleGrant.Refused) grant).refusal().getCode();
  }

  @Test
  void of_shouldGrantTheCurrentOrganisationWithOnlyItsApprovedRoles() {
    RoleGrant grant =
        RoleGrant.of(
            lukeSignedInFor(
                "rel-rebels",
                List.of(
                    new Role("rel-rebels", "Notifier", "3"),
                    new Role("rel-rebels", "Reader", "2"),
                    new Role("rel-jedi", "Inspector", "3"))));

    assertThat(grant)
        .isEqualTo(new RoleGrant.Granted("org-rebels", "Rebels", List.of("Notifier")));
  }

  @Test
  void of_shouldRefuseAccess_whenNoRoleAtTheCurrentOrganisationIsApproved() {
    RoleGrant grant =
        RoleGrant.of(
            lukeSignedInFor(
                "rel-empire",
                List.of(
                    new Role("rel-empire", "Notifier", "2"),
                    new Role("rel-rebels", "Notifier", "3"))));

    assertThat(refusalCodeOf(grant)).isEqualTo("access-refused");
  }

  @Test
  void of_shouldFindTheTokenInconsistent_whenTheCurrentRelationshipIsNotOneOfItsRelationships() {
    RoleGrant grant =
        RoleGrant.of(
            lukeSignedInFor(
                "rel-someone-else", List.of(new Role("rel-someone-else", "Notifier", "3"))));

    assertThat(refusalCodeOf(grant)).isEqualTo("sign-in-inconsistent");
  }
}
