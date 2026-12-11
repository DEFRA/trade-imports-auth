package uk.gov.defra.trade.imports.auth.idm;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.proc.DefaultJWTClaimsVerifier;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import java.text.ParseException;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Exchanges a sign-in's code with IDM and validates the ID token IDM answers with. */
@Component
@RequiredArgsConstructor
public class IdmTokens {

  private final RestClient restClient;
  private final IdmProperties idm;
  private final IdmKeys idmKeys;

  private record TokenResponse(@JsonProperty("id_token") String idToken) {}

  /**
   * Exchanges the code and validates the ID token: its signature against IDM's published keys,
   * issuer, audience, expiry and nonce; that it names the user and their current relationship,
   * none of them blank; and that it holds a relationships and a roles claim.
   *
   * @param discovery IDM's discovery document
   * @param code the code IDM sent to the callback
   * @param codeVerifier the sign-in's PKCE code verifier
   * @param nonce the nonce the sign-in sent
   * @return the ID token's claims
   * @throws IdmRefusedSignIn when IDM refuses the code, or the ID token is not valid
   * @throws IdmUnavailable when IDM cannot be reached, fails, or serves no usable key set
   */
  public IdToken exchange(
      IdmDiscovery.Document discovery, String code, String codeVerifier, String nonce) {
    String idToken = exchangeCode(discovery, code, codeVerifier);
    JWTClaimsSet claims = validate(discovery, idToken, nonce);
    try {
      return new IdToken(
          textClaim(claims, "sub"),
          textClaim(claims, "firstName"),
          textClaim(claims, "lastName"),
          textClaim(claims, "currentRelationshipId"),
          claims.getStringListClaim("relationships"),
          claims.getStringListClaim("roles"));
    } catch (ParseException e) {
      throw new IdmRefusedSignIn("IDM's ID token has a claim of the wrong type", e);
    }
  }

  private static String textClaim(JWTClaimsSet claims, String name) throws ParseException {
    String value = claims.getStringClaim(name);
    if (value == null || value.isBlank()) {
      throw new IdmRefusedSignIn("IDM's ID token has a blank " + name);
    }
    return value;
  }

  private String exchangeCode(IdmDiscovery.Document discovery, String code, String codeVerifier) {
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("grant_type", "authorization_code");
    form.add("client_id", idm.clientId());
    form.add("client_secret", idm.clientSecret());
    form.add("code", code);
    form.add("code_verifier", codeVerifier);
    form.add("redirect_uri", idm.redirectUrl().toString());
    try {
      TokenResponse response =
          restClient
              .post()
              .uri(discovery.tokenEndpoint())
              .contentType(MediaType.APPLICATION_FORM_URLENCODED)
              .body(form)
              .retrieve()
              .body(TokenResponse.class);
      if (response == null || response.idToken() == null) {
        throw new IdmRefusedSignIn("IDM's token response holds no ID token");
      }
      return response.idToken();
    } catch (HttpClientErrorException e) {
      throw new IdmRefusedSignIn("IDM refused the code with " + e.getStatusCode(), e);
    } catch (RestClientException e) {
      throw new IdmUnavailable("IDM's token endpoint " + discovery.tokenEndpoint() + " failed", e);
    }
  }

  private JWTClaimsSet validate(IdmDiscovery.Document discovery, String idToken, String nonce) {
    JWKSource<SecurityContext> keys = idmKeys.source(discovery);
    try {
      DefaultJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>();
      processor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, keys));
      processor.setJWTClaimsSetVerifier(
          new DefaultJWTClaimsVerifier<>(
              idm.clientId(),
              new JWTClaimsSet.Builder().issuer(discovery.issuer()).claim("nonce", nonce).build(),
              Set.of(
                  "sub",
                  "exp",
                  "firstName",
                  "lastName",
                  "currentRelationshipId",
                  "relationships",
                  "roles")));
      return processor.process(idToken, null);
    } catch (ParseException | BadJOSEException | JOSEException e) {
      throw new IdmRefusedSignIn("IDM's ID token is not valid", e);
    }
  }
}
