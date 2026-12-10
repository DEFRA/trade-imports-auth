package uk.gov.defra.trade.imports.auth.idm;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** IDM's OpenID Connect discovery document. */
@Component
@RequiredArgsConstructor
public class IdmDiscovery {

  private final RestClient restClient;
  private final IdmProperties idm;

  /** The discovery document's values this service uses. */
  public record Document(
      @JsonProperty("issuer") String issuer,
      @JsonProperty("authorization_endpoint") URI authorizationEndpoint,
      @JsonProperty("token_endpoint") URI tokenEndpoint,
      @JsonProperty("jwks_uri") URI jwksUri) {}

  /**
   * Fetches IDM's discovery document from {@code idm.discovery-url}.
   *
   * @return the document
   * @throws org.springframework.web.client.RestClientException when IDM does not answer with one
   */
  public Document document() {
    return restClient.get().uri(idm.discoveryUrl()).retrieve().body(Document.class);
  }
}
