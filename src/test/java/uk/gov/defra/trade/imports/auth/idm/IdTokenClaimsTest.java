package uk.gov.defra.trade.imports.auth.idm;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.defra.trade.imports.auth.idm.IdTokenClaims.Relationship;
import uk.gov.defra.trade.imports.auth.idm.IdTokenClaims.Role;

class IdTokenClaimsTest {

  private static IdTokenClaims lukeWith(List<String> relationships, List<String> roles) {
    return IdTokenClaims.read("sub-luke", "Luke", "Skywalker", "rel-rebels", relationships, roles);
  }

  @Test
  void read_shouldReadEachRelationshipAndRole() {
    IdTokenClaims claims =
        lukeWith(
            List.of(
                "rel-rebels:org-rebels:Rebels:1:Employee:1",
                "rel-empire:org-empire:Empire:1:Employee:1"),
            List.of("rel-rebels:Notifier:3", "rel-empire:Notifier:2"));

    assertThat(claims.relationships())
        .containsExactly(
            new Relationship("rel-rebels", "org-rebels", "Rebels"),
            new Relationship("rel-empire", "org-empire", "Empire"));
    assertThat(claims.roles())
        .containsExactly(
            new Role("rel-rebels", "Notifier", "3"), new Role("rel-empire", "Notifier", "2"));
    assertThat(claims.unreadableEntries()).isEmpty();
  }

  @Test
  void read_shouldKeepAColonInTheOrganisationName() {
    IdTokenClaims claims =
        lukeWith(List.of("rel-1:org-1:Rebels: Alliance:1:Employee:1"), List.of());

    assertThat(claims.relationships())
        .containsExactly(new Relationship("rel-1", "org-1", "Rebels: Alliance"));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "rel-rebels:org-rebels",
        "rel-rebels::Rebels:1:Employee:1",
        "rel-rebels:org-rebels::1:Employee:1",
        ":org-rebels:Rebels:1:Employee:1"
      })
  void read_shouldLeaveOutAndListARelationshipAndKeepTheReadableOne_whenItIsTruncatedOrNamesABlankPart(
      String entry) {
    IdTokenClaims claims =
        lukeWith(List.of("rel-jedi:org-jedi:Jedi:1:Employee:1", entry), List.of());

    assertThat(claims.relationships())
        .containsExactly(new Relationship("rel-jedi", "org-jedi", "Jedi"));
    assertThat(claims.unreadableEntries()).containsExactly(entry);
  }

  @ParameterizedTest
  @ValueSource(strings = {"rel-rebels:Notifier:3:Admin", "rel-rebels::3", "rel-rebels:Notifier"})
  void read_shouldLeaveOutAndListARoleAndKeepTheReadableOne_whenItIsNotThreeNonBlankParts(
      String entry) {
    IdTokenClaims claims = lukeWith(List.of(), List.of("rel-jedi:Notifier:3", entry));

    assertThat(claims.roles()).containsExactly(new Role("rel-jedi", "Notifier", "3"));
    assertThat(claims.unreadableEntries()).containsExactly(entry);
  }

  @ParameterizedTest
  @ValueSource(strings = {"1", "2", "4", "7"})
  void isApproved_shouldBeFalse_whenTheStatusIsNot3(String status) {
    assertThat(new Role("rel-rebels", "Notifier", status).isApproved()).isFalse();
  }

  @Test
  void isApproved_shouldBeTrue_whenTheStatusIs3() {
    assertThat(new Role("rel-rebels", "Notifier", "3").isApproved()).isTrue();
  }
}
