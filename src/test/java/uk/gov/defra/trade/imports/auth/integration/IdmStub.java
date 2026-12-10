package uk.gov.defra.trade.imports.auth.integration;

import static org.mockserver.model.HttpRequest.request;
import static org.mockserver.model.HttpResponse.response;
import static org.mockserver.model.Parameter.param;
import static org.mockserver.model.ParameterBody.params;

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
import java.util.List;
import org.mockserver.client.MockServerClient;

/** IDM, played by MockServer: its discovery document, its keys and its token endpoint. */
final class IdmStub {

  static final String ISSUER = "http://idm.issuer.test";
  static final String CLIENT_ID = "trade-imports-auth-test";
  static final String TOKEN_PATH = "/b2c_1a_signupsignin/oauth2/v2.0/token";
  static final String KEYS_PATH = "/b2c_1a_signupsignin/discovery/v2.0/keys";

  private static final RSAKey SIGNING_KEY = newKey("idm-key-1");
  private static final RSAKey OTHER_KEY = newKey("idm-key-1");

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

  /** Serves the discovery document and the signing key's JWKS. */
  void serveDiscoveryAndKeys() {
    mockServer
        .when(request().withMethod("GET").withPath(IntegrationBase.IDM_DISCOVERY_PATH))
        .respond(
            response()
                .withStatusCode(200)
                .withHeader("Content-Type", "application/json")
                .withBody(
                    """
                    {"issuer":"%s",
                     "authorization_endpoint":"%s/b2c_1a_signupsignin/oauth2/v2.0/authorize",
                     "token_endpoint":"%s%s",
                     "jwks_uri":"%s%s"}"""
                        .formatted(ISSUER, endpoint, endpoint, TOKEN_PATH, endpoint, KEYS_PATH)));
    mockServer
        .when(request().withMethod("GET").withPath(KEYS_PATH))
        .respond(
            response()
                .withStatusCode(200)
                .withHeader("Content-Type", "application/json")
                .withBody(new JWKSet(SIGNING_KEY.toPublicJWK()).toString()));
  }

  /** Answers the code with an ID token holding these claims. */
  void answerCode(String code, JWTClaimsSet claims) {
    answerCode(code, sign(claims, SIGNING_KEY));
  }

  /** Answers the code with an ID token signed by a key IDM does not publish. */
  void answerCodeSignedByAnotherKey(String code, JWTClaimsSet claims) {
    answerCode(code, sign(claims, OTHER_KEY));
  }

  /** Refuses the code, as IDM does with {@code invalid_grant}. */
  void refuseCode(String code) {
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

  /** Luke's claims, signed in for Rebels, with the nonce his sign-in sent. */
  static JWTClaimsSet.Builder lukeAtRebels(String nonce) {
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
          new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
      jwt.sign(new RSASSASigner(key));
      return jwt.serialize();
    } catch (JOSEException e) {
      throw new IllegalStateException(e);
    }
  }
}
