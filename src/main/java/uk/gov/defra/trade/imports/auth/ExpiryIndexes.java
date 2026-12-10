package uk.gov.defra.trade.imports.auth;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.stereotype.Component;
import uk.gov.defra.trade.imports.auth.session.Session;
import uk.gov.defra.trade.imports.auth.signin.SignInRoundTrip;

/**
 * Creates the TTL indexes that delete a sign-in round trip or a session once its {@code deleteAt}
 * passes.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExpiryIndexes {

  static final String ROUND_TRIP_INDEX_NAME = "sign_in_round_trip_delete_at_ttl";
  static final String SESSION_INDEX_NAME = "session_delete_at_ttl";

  private final MongoTemplate mongoTemplate;

  @EventListener(ApplicationReadyEvent.class)
  public void createIndexes() {
    createExpiryIndex(SignInRoundTrip.class, ROUND_TRIP_INDEX_NAME);
    createExpiryIndex(Session.class, SESSION_INDEX_NAME);
  }

  private void createExpiryIndex(Class<?> documentType, String indexName) {
    mongoTemplate
        .indexOps(documentType)
        .createIndex(
            new Index().on("deleteAt", Sort.Direction.ASC).expire(Duration.ZERO).named(indexName));
    log.info("TTL index {} is in place on {}", indexName, documentType.getSimpleName());
  }
}
