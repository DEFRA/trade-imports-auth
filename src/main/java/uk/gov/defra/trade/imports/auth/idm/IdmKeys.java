package uk.gov.defra.trade.imports.auth.idm;

import com.nimbusds.jose.jwk.JWKSet;
import java.text.ParseException;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** The keys IDM signs ID tokens with, kept for {@code idm.metadata-cache-ttl}. */
@Component
@RequiredArgsConstructor
public class IdmKeys {

  private final RestClient restClient;
  private final IdmProperties idm;
  private final AtomicReference<Fetched<JWKSet>> fetched = new AtomicReference<>();

  /**
   * Returns IDM's key set, fetching it from the discovery document's {@code jwks_uri} when the one
   * kept is older than {@code idm.metadata-cache-ttl}.
   *
   * @param discovery IDM's discovery document
   * @return the key set
   * @throws IdmUnavailable when IDM does not answer with a key set
   */
  public JWKSet keys(IdmDiscovery.Document discovery) {
    Fetched<JWKSet> known = fetched.get();
    if (known != null && known.isFreshFor(idm.metadataCacheTtl())) {
      return known.value();
    }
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
    if (body == null) {
      throw new IdmUnavailable("IDM's key set at " + discovery.jwksUri() + " is empty");
    }
    try {
      return JWKSet.parse(body);
    } catch (ParseException e) {
      throw new IdmUnavailable("IDM's key set at " + discovery.jwksUri() + " is not a key set", e);
    }
  }
}
