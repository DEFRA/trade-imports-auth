package uk.gov.defra.trade.imports.auth.integration;

import static org.mockserver.model.HttpRequest.request;
import static org.mockserver.model.HttpResponse.response;
import static org.mockserver.model.Parameter.param;
import static org.mockserver.model.ParameterBody.params;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.mockserver.client.MockServerClient;
import org.mockserver.matchers.TimeToLive;
import org.mockserver.matchers.Times;
import org.mockserver.model.HttpRequest;

final class IdmStub {

  static final String DISCOVERY_PATH = "/b2c_1a_signupsignin/.well-known/openid-configuration";
  static final String AUTHORIZE_PATH = "/b2c_1a_signupsignin/oauth2/v2.0/authorize";
  static final String TOKEN_PATH = "/b2c_1a_signupsignin/oauth2/v2.0/token";
  static final String KEYS_PATH = "/b2c_1a_signupsignin/discovery/v2.0/keys";
  static final String ISSUER = "http://idm.issuer.test";
  static final String CLIENT_ID = "trade-imports-auth-test";
  static final String CLIENT_SECRET = "integration-test-client-secret";
  private static final int OVERRIDE_PRIORITY = 10;

  private static final RSAKey SIGNING_KEY = newKey("idm-key-1");
  private static final RSAKey IMPOSTOR_KEY_WITH_PUBLISHED_ID = newKey(SIGNING_KEY.getKeyID());

  private final MockServerClient mockServer;
  private final String endpoint;

  IdmStub(MockServerClient mockServer, String endpoint) {
    this.mockServer = mockServer;
    this.endpoint = endpoint;
  }

  private static RSAKey newKey(String keyId) {
    try {
      return new RSAKeyGenerator(2048).keyID(keyId).generate();
    } catch (JOSEException e) {
      throw new IllegalStateException(e);
    }
  }

  private Map<String, String> discoveryDocument() {
    Map<String, String> document = new LinkedHashMap<>();
    document.put("issuer", ISSUER);
    document.put("authorization_endpoint", endpoint + AUTHORIZE_PATH);
    document.put("token_endpoint", endpoint + TOKEN_PATH);
    document.put("jwks_uri", endpoint + KEYS_PATH);
    return document;
  }

  private static String json(Map<String, String> document) {
    try {
      return new ObjectMapper().writeValueAsString(document);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }

  void serveDiscoveryAndKeys() {
    mockServer
        .when(request().withMethod("GET").withPath(DISCOVERY_PATH))
        .respond(
            response()
                .withStatusCode(200)
                .withHeader("Content-Type", "application/json")
                .withBody(json(discoveryDocument())));
    mockServer
        .when(request().withMethod("GET").withPath(KEYS_PATH))
        .respond(
            response()
                .withStatusCode(200)
                .withHeader("Content-Type", "application/json")
                .withBody(new JWKSet(SIGNING_KEY.toPublicJWK()).toString()));
  }

  void serveDiscoveryWithout(String field) {
    Map<String, String> document = discoveryDocument();
    document.remove(field);
    serveDiscoveryBody(json(document));
  }

  void serveDiscoveryWithBlank(String field) {
    Map<String, String> document = discoveryDocument();
    document.put(field, "");
    serveDiscoveryBody(json(document));
  }

  void serveDiscoveryBody(String body) {
    overriding(request().withMethod("GET").withPath(DISCOVERY_PATH), 200, body);
  }

  void failDiscovery() {
    overriding(request().withMethod("GET").withPath(DISCOVERY_PATH), 503, "");
  }

  void serveKeysBody(String body) {
    overriding(request().withMethod("GET").withPath(KEYS_PATH), 200, body);
  }

  void answerEveryCodeWith(String body) {
    overriding(request().withMethod("POST").withPath(TOKEN_PATH), 200, body);
  }

  void failTokenEndpoint() {
    overriding(request().withMethod("POST").withPath(TOKEN_PATH), 503, "");
  }

  private void overriding(HttpRequest request, int status, String body) {
    mockServer
        .when(request, Times.unlimited(), TimeToLive.unlimited(), OVERRIDE_PRIORITY)
        .respond(
            response()
                .withStatusCode(status)
                .withHeader("Content-Type", "application/json")
                .withBody(body));
  }

  void answerCode(String code, JWTClaimsSet claims) {
    answerCode(code, sign(claims, SIGNING_KEY));
  }

  void answerCodeSignedByAnUnpublishedKeyUnderThePublishedKeyId(
      String code, JWTClaimsSet claims) {
    answerCode(code, sign(claims, IMPOSTOR_KEY_WITH_PUBLISHED_ID));
  }

  void refuseCodeWithInvalidGrant(String code) {
    mockServer
        .when(request().withMethod("POST").withPath(TOKEN_PATH).withBody(params(param("code", code))))
        .respond(
            response()
                .withStatusCode(400)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"error\":\"invalid_grant\"}"));
  }

  private void answerCode(String code, String idToken) {
    mockServer
        .when(request().withMethod("POST").withPath(TOKEN_PATH).withBody(params(param("code", code))))
        .respond(
            response()
                .withStatusCode(200)
                .withHeader("Content-Type", "application/json")
                .withBody(
                    "{\"id_token\":\"%s\",\"token_type\":\"Bearer\",\"access_token\":\"opaque\"}"
                        .formatted(idToken)));
  }

  static JWTClaimsSet.Builder lukeAtRebelsWithNonce(String nonce) {
    Instant now = Instant.now();
    return new JWTClaimsSet.Builder()
        .issuer(ISSUER)
        .audience(CLIENT_ID)
        .subject("sub-luke")
        .issueTime(Date.from(now))
        .expirationTime(Date.from(now.plus(Duration.ofMinutes(20))))
        .claim("nonce", nonce)
        .claim("firstName", "Luke")
        .claim("lastName", "Skywalker")
        .claim("currentRelationshipId", "rel-rebels")
        .claim(
            "relationships",
            List.of(
                "rel-rebels:org-rebels:Rebels:1:Employee:1",
                "rel-empire:org-empire:Empire:1:Employee:1"))
        .claim(
            "roles",
            List.of("rel-rebels:Notifier:3", "rel-rebels:Reader:2", "rel-empire:Notifier:2"));
  }

  private static String sign(JWTClaimsSet claims, RSAKey key) {
    try {
      SignedJWT jwt =
          new SignedJWT(
              new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
      jwt.sign(new RSASSASigner(key));
      return jwt.serialize();
    } catch (JOSEException e) {
      throw new IllegalStateException(e);
    }
  }
}
