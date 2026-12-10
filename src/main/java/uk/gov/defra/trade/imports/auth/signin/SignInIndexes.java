package uk.gov.defra.trade.imports.auth.signin;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.stereotype.Component;

/** Creates the TTL index that deletes a sign-in round trip once its {@code deleteAt} passes. */
@Slf4j
@Component
@RequiredArgsConstructor
public class SignInIndexes {

  static final String ROUND_TRIP_INDEX_NAME = "sign_in_round_trip_delete_at_ttl";

  private final MongoTemplate mongoTemplate;

  @EventListener(ApplicationReadyEvent.class)
  public void createIndexes() {
    mongoTemplate
        .indexOps(SignInRoundTrip.class)
        .createIndex(
            new Index()
                .on("deleteAt", Sort.Direction.ASC)
                .expire(Duration.ZERO)
                .named(ROUND_TRIP_INDEX_NAME));
    log.info("TTL index {} is in place on sign-in round trips", ROUND_TRIP_INDEX_NAME);
  }
}
