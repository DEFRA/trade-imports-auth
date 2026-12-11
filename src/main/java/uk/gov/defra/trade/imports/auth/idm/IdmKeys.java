package uk.gov.defra.trade.imports.auth.idm;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import java.text.ParseException;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** The keys IDM signs ID tokens with, kept for {@code idm.metadata-cache-ttl}. */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdmKeys {

  private final RestClient restClient;
  private final IdmProperties idmSettings;
  private final AtomicReference<Fetched<JWKSet>> fetched = new AtomicReference<>();

  /**
   * Returns IDM's key set, fetching it from the discovery document's {@code jwks_uri} when the one
   * kept is older than {@code idm.metadata-cache-ttl}.
   *
   * @param discovery IDM's discovery document
   * @return the key set, holding at least one key
   * @throws IdmUnavailable when IDM does not answer with a key set holding a key
   */
  public JWKSet keys(IdmDiscovery.Document discovery) {
    Fetched<JWKSet> known = fetched.get();
    if (known != null && known.isFreshFor(idmSettings.metadataCacheTtl())) {
      return known.value();
    }
    return fetchAndKeep(discovery);
  }

  /**
   * A key source over IDM's key set. When the kept set holds no key a token asks for, as after IDM
   * rotates its keys, it fetches the set again once before answering.
   *
   * @param discovery IDM's discovery document
   * @return the key source
   */
  public JWKSource<SecurityContext> source(IdmDiscovery.Document discovery) {
    return (selector, context) -> {
      List<JWK> found = selector.select(keys(discovery));
      if (!found.isEmpty()) {
        return found;
      }
      log.info(
          "IDM's key set at {} holds no key {}; fetching it again",
          discovery.jwksUri(),
          selector.getMatcher().getKeyIDs());
      List<JWK> foundAfterFetch = selector.select(fetchAndKeep(discovery));
      if (foundAfterFetch.isEmpty()) {
        log.warn(
            "IDM's key set at {} still holds no key {} after fetching it again",
            discovery.jwksUri(),
            selector.getMatcher().getKeyIDs());
      }
      return foundAfterFetch;
    };
  }

  private JWKSet fetchAndKeep(IdmDiscovery.Document discovery) {
    JWKSet keys = parse(discovery, fetch(discovery));
    fetched.set(new Fetched<>(keys, Instant.now()));
    return keys;
  }

  private String fetch(IdmDiscovery.Document discovery) {
    try {
      return restClient.get().uri(discovery.jwksUri()).retrieve().body(String.class);
    } catch (RestClientException e) {
      throw new IdmUnavailable(
          "IDM's key set at " + discovery.jwksUri() + " could not be fetched", e);
    }
  }

  private static JWKSet parse(IdmDiscovery.Document discovery, String body) {
    if (body == null || body.isBlank()) {
      throw new IdmUnavailable("IDM's key set at " + discovery.jwksUri() + " is empty");
    }
    JWKSet keys;
    try {
      keys = JWKSet.parse(body);
    } catch (ParseException e) {
      throw new IdmUnavailable("IDM's key set at " + discovery.jwksUri() + " is not a key set", e);
    }
    if (keys.isEmpty()) {
      throw new IdmUnavailable("IDM's key set at " + discovery.jwksUri() + " holds no keys");
    }
    return keys;
  }
}
