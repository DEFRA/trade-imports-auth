package uk.gov.defra.trade.imports.auth.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import uk.gov.defra.trade.imports.auth.session.Session;
import uk.gov.defra.trade.imports.auth.signin.SignInRoundTrip;

class ExpiryIndexesIT extends IntegrationBase {

  @Autowired private MongoTemplate mongoTemplate;

  static Stream<Arguments> recordsAndTheirIndexes() {
    return Stream.of(
        Arguments.of(SignInRoundTrip.class, "sign_in_round_trip_delete_at_ttl"),
        Arguments.of(Session.class, "session_delete_at_ttl"));
  }

  @ParameterizedTest
  @MethodSource("recordsAndTheirIndexes")
  void createIndexes_shouldPutATtlIndexOnDeleteAtThatExpiresEachRecordAtItsDeleteAtTime(
      Class<?> recordType, String indexName) {
    IndexInfo index =
        mongoTemplate.indexOps(recordType).getIndexInfo().stream()
            .filter(info -> info.getName().equals(indexName))
            .findFirst()
            .orElseThrow();

    assertThat(index.getIndexFields()).extracting("key").containsExactly("deleteAt");
    assertThat(index.getExpireAfter()).contains(Duration.ZERO);
  }
}
