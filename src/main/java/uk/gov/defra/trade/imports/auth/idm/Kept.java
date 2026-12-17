package uk.gov.defra.trade.imports.auth.idm;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

final class Kept<T> {

  private record Fetched<T>(T value, Instant fetchedAt) {}

  private final Duration lifetime;
  private final AtomicReference<Fetched<T>> fetched = new AtomicReference<>();

  Kept(Duration lifetime) {
    this.lifetime = lifetime;
  }

  T getOrFetch(Supplier<T> fetch) {
    Fetched<T> known = fetched.get();
    if (known != null && Instant.now().isBefore(known.fetchedAt().plus(lifetime))) {
      return known.value();
    }
    return fetchAndKeep(fetch);
  }

  T fetchAndKeep(Supplier<T> fetch) {
    T value = fetch.get();
    fetched.set(new Fetched<>(value, Instant.now()));
    return value;
  }
}
