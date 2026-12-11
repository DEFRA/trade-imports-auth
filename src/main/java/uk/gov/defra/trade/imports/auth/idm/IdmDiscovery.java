package uk.gov.defra.trade.imports.auth.idm;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.URI;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Fetches IDM's OpenID Connect discovery document, keeping it for {@code
 * idm.metadata-cache-ttl}.
 */
@Component
@RequiredArgsConstructor
public class IdmDiscovery {

  private final RestClient restClient;
  private final IdmProperties idmSettings;
  private final AtomicReference<Fetched<Document>> fetched = new AtomicReference<>();

  /** The discovery document's values this service uses. */
  public record Document(
      @JsonProperty("issuer") String issuer,
      @JsonProperty("authorization_endpoint") URI authorizationEndpoint,
      @JsonProperty("token_endpoint") URI tokenEndpoint,
      @JsonProperty("jwks_uri") URI jwksUri) {}

  /**
   * Returns IDM's discovery document, fetching it from {@code idm.discovery-url} when the one
   * kept is older than {@code idm.metadata-cache-ttl}.
   *
   * @return the document, holding all four of its values
   * @throws IdmUnavailable when IDM does not answer with a document holding all four
   */
  public Document document() {
    Fetched<Document> known = fetched.get();
    if (known != null && known.isFreshFor(idmSettings.metadataCacheTtl())) {
      return known.value();
    }
    Document document = usable(fetch());
    fetched.set(new Fetched<>(document, Instant.now()));
    return document;
  }

  private Document fetch() {
    try {
      return restClient.get().uri(idmSettings.discoveryUrl()).retrieve().body(Document.class);
    } catch (RestClientException e) {
      throw new IdmUnavailable(
          "IDM's discovery document at " + idmSettings.discoveryUrl() + " could not be fetched", e);
    }
  }

  private Document usable(Document document) {
    if (document == null) {
      throw new IdmUnavailable(
          "IDM's discovery document at " + idmSettings.discoveryUrl() + " is empty");
    }
    requirePresent(document.issuer(), "issuer");
    requirePresent(document.authorizationEndpoint(), "authorization_endpoint");
    requirePresent(document.tokenEndpoint(), "token_endpoint");
    requirePresent(document.jwksUri(), "jwks_uri");
    return document;
  }

  private void requirePresent(Object value, String name) {
    if (value == null || value.toString().isBlank()) {
      throw new IdmUnavailable(
          "IDM's discovery document at " + idmSettings.discoveryUrl() + " has no " + name);
    }
  }
}
