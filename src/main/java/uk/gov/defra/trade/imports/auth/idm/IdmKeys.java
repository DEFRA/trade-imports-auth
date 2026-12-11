package uk.gov.defra.trade.imports.auth.idm;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import java.text.ParseException;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** The keys IDM signs ID tokens with, kept for {@code idm.metadata-cache-ttl}. */
@Slf4j
@Component
public class IdmKeys {

  private final RestClient restClient;
  private final Kept<JWKSet> kept;

  public IdmKeys(RestClient restClient, IdmProperties idmSettings) {
    this.restClient = restClient;
    this.kept = new Kept<>(idmSettings.metadataCacheTtl());
  }

  /**
   * Returns IDM's key set, fetching it from the discovery document's {@code jwks_uri} when the one
   * kept is older than {@code idm.metadata-cache-ttl}.
   *
   * @param discovery IDM's discovery document
   * @return the key set, holding at least one key
   * @throws IdmUnusable when IDM does not answer with a key set holding a key
   */
  public JWKSet keys(IdmDiscovery.Document discovery) {
    return kept.getOrFetch(() -> parse(discovery, fetch(discovery)));
  }

  /**
   * A key source over IDM's key set. When the kept set holds no key a token asks for, it fetches
   * the set again once before answering.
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
      List<JWK> foundAfterFetch =
          selector.select(kept.fetchAndKeep(() -> parse(discovery, fetch(discovery))));
      if (foundAfterFetch.isEmpty()) {
        log.warn(
            "IDM's key set at {} still holds no key {} after fetching it again",
            discovery.jwksUri(),
            selector.getMatcher().getKeyIDs());
      }
      return foundAfterFetch;
    };
  }

  private String fetch(IdmDiscovery.Document discovery) {
    try {
      return restClient.get().uri(discovery.jwksUri()).retrieve().body(String.class);
    } catch (RestClientException e) {
      throw new IdmUnusable(
          "IDM's key set at " + discovery.jwksUri() + " could not be fetched", e);
    }
  }

  private static JWKSet parse(IdmDiscovery.Document discovery, String body) {
    if (body == null || body.isBlank()) {
      throw new IdmUnusable("IDM's key set at " + discovery.jwksUri() + " is empty");
    }
    JWKSet keys;
    try {
      keys = JWKSet.parse(body);
    } catch (ParseException e) {
      throw new IdmUnusable("IDM's key set at " + discovery.jwksUri() + " is not a key set", e);
    }
    if (keys.isEmpty()) {
      throw new IdmUnusable("IDM's key set at " + discovery.jwksUri() + " holds no keys");
    }
    return keys;
  }
}
