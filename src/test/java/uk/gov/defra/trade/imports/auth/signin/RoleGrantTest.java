package uk.gov.defra.trade.imports.auth.signin;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.defra.trade.imports.auth.idm.IdToken;

class RoleGrantTest {

  private static final List<String> LUKES_RELATIONSHIPS =
      List.of(
          "rel-rebels:org-rebels:Rebels:1:Employee:1",
          "rel-jedi:org-jedi:Jedi:1:Employee:1",
          "rel-empire:org-empire:Empire:1:Employee:1");

  private static IdToken lukeSignedInFor(String currentRelationshipId, List<String> roles) {
    return new IdToken(
        "sub-luke", "Luke", "Skywalker", currentRelationshipId, LUKES_RELATIONSHIPS, roles);
  }

  @Test
  void of_grantsTheCurrentOrganisationWithOnlyItsApprovedRoles() {
    RoleGrant grant =
        RoleGrant.of(
            lukeSignedInFor(
                "rel-rebels",
                List.of(
                    "rel-rebels:Notifier:3",
                    "rel-rebels:Reader:2",
                    "rel-jedi:Inspector:3")));

    assertThat(grant)
        .isEqualTo(new RoleGrant.Granted("org-rebels", "Rebels", List.of("Notifier")));
  }

  @Test
  void of_refusesAccessWhenNoRoleAtTheCurrentOrganisationIsApproved() {
    RoleGrant grant =
        RoleGrant.of(
            lukeSignedInFor("rel-empire", List.of("rel-empire:Notifier:2", "rel-rebels:Notifier:3")));

    assertThat(grant)
        .isInstanceOfSatisfying(
            RoleGrant.Refused.class,
            refused -> assertThat(refused.refusal().getCode()).isEqualTo("access-refused"));
  }

  @Test
  void of_findsTheTokenInconsistentWhenTheCurrentRelationshipIsNotOneOfItsRelationships() {
    RoleGrant grant =
        RoleGrant.of(lukeSignedInFor("rel-someone-else", List.of("rel-someone-else:Notifier:3")));

    assertThat(grant)
        .isInstanceOfSatisfying(
            RoleGrant.Refused.class,
            refused -> assertThat(refused.refusal().getCode()).isEqualTo("sign-in-inconsistent"));
  }

  @Test
  void of_findsTheTokenInconsistentWhenTheCurrentRelationshipEntryIsTruncated() {
    IdToken token =
        new IdToken(
            "sub-luke",
            "Luke",
            "Skywalker",
            "rel-rebels",
            List.of("rel-rebels:org-rebels"),
            List.of("rel-rebels:Notifier:3"));

    assertThat(RoleGrant.of(token))
        .isInstanceOfSatisfying(
            RoleGrant.Refused.class,
            refused -> assertThat(refused.refusal().getCode()).isEqualTo("sign-in-inconsistent"));
  }

  @Test
  void of_refusesAccessWhenTheOnlyRoleEntryAtTheCurrentOrganisationIsMalformed() {
    RoleGrant grant =
        RoleGrant.of(lukeSignedInFor("rel-rebels", List.of("rel-rebels:Notifier:3:Admin")));

    assertThat(grant)
        .isInstanceOfSatisfying(
            RoleGrant.Refused.class,
            refused -> assertThat(refused.refusal().getCode()).isEqualTo("access-refused"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"rel-rebels::Rebels:1:Employee:1", "rel-rebels:org-rebels::1:Employee:1"})
  void of_findsTheTokenInconsistentWhenTheCurrentRelationshipNamesABlankOrganisation(
      String relationship) {
    IdToken token =
        new IdToken(
            "sub-luke",
            "Luke",
            "Skywalker",
            "rel-rebels",
            List.of(relationship),
            List.of("rel-rebels:Notifier:3"));

    assertThat(RoleGrant.of(token))
        .isInstanceOfSatisfying(
            RoleGrant.Refused.class,
            refused -> assertThat(refused.refusal().getCode()).isEqualTo("sign-in-inconsistent"));
  }

  @Test
  void malformedEntriesIn_countsEveryMalformedRelationshipAndRoleEntry() {
    IdToken token =
        new IdToken(
            "sub-luke",
            "Luke",
            "Skywalker",
            "rel-rebels",
            List.of(
                "rel-rebels:org-rebels:Rebels:1:Employee:1",
                "rel-jedi:org-jedi",
                "rel-empire::Empire:1:Employee:1"),
            List.of("rel-rebels:Notifier:3", "rel-rebels:Notifier:3:Admin", "rel-jedi::3"));

    assertThat(RoleGrant.malformedEntriesIn(token)).isEqualTo(4);
  }

  @Test
  void of_keepsAColonInTheOrganisationName() {
    IdToken token =
        new IdToken(
            "sub-luke",
            "Luke",
            "Skywalker",
            "rel-1",
            List.of("rel-1:org-1:Rebels: Alliance:1:Employee:1"),
            List.of("rel-1:Notifier:3"));

    assertThat(RoleGrant.of(token))
        .isEqualTo(new RoleGrant.Granted("org-1", "Rebels: Alliance", List.of("Notifier")));
  }
}
