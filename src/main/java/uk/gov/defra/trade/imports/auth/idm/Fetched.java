package uk.gov.defra.trade.imports.auth.idm;

import java.time.Duration;
import java.time.Instant;

record Fetched<T>(T value, Instant fetchedAt) {

  boolean isFreshFor(Duration lifetime) {
    return Instant.now().isBefore(fetchedAt.plus(lifetime));
  }
}
