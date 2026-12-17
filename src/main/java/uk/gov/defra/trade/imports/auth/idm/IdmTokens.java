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
import java.util.List;
import java.util.Objects;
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
  private final IdmProperties idmSettings;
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
   * @throws UnusableTokenAnswer when IDM refuses the code, or the ID token is not valid
   * @throws IdmUnusable when IDM cannot be reached, fails, or serves no usable key set
   */
  public IdTokenClaims exchange(
      IdmDiscovery.Document discovery, String code, String codeVerifier, String nonce) {
    String idToken = exchangeCode(discovery, code, codeVerifier);
    JWKSource<SecurityContext> signingKeys = idmKeys.source(discovery);
    JWTClaimsSet claims = verifiedClaims(idToken, signingKeys, discovery, nonce);
    try {
      return IdTokenClaims.read(
          textClaim(claims, "sub"),
          textClaim(claims, "firstName"),
          textClaim(claims, "lastName"),
          textClaim(claims, "currentRelationshipId"),
          listClaim(claims, "relationships"),
          listClaim(claims, "roles"));
    } catch (ParseException e) {
      throw new UnusableTokenAnswer("IDM's ID token has a claim of the wrong type", e);
    }
  }

  private static String textClaim(JWTClaimsSet claims, String name) throws ParseException {
    String value = claims.getStringClaim(name);
    if (value == null || value.isBlank()) {
      throw new UnusableTokenAnswer("IDM's ID token has a blank " + name);
    }
    return value;
  }

  private static List<String> listClaim(JWTClaimsSet claims, String name) throws ParseException {
    List<String> entries = claims.getStringListClaim(name);
    if (entries == null) {
      throw new UnusableTokenAnswer("IDM's ID token has no list in " + name);
    }
    if (entries.stream().anyMatch(Objects::isNull)) {
      throw new UnusableTokenAnswer("IDM's ID token has a null entry in " + name);
    }
    return entries;
  }

  private String exchangeCode(IdmDiscovery.Document discovery, String code, String codeVerifier) {
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("grant_type", "authorization_code");
    form.add("client_id", idmSettings.clientId());
    form.add("client_secret", idmSettings.clientSecret());
    form.add("code", code);
    form.add("code_verifier", codeVerifier);
    form.add("redirect_uri", idmSettings.redirectUrl().toString());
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
        throw new UnusableTokenAnswer("IDM's token response holds no ID token");
      }
      return response.idToken();
    } catch (HttpClientErrorException e) {
      throw new UnusableTokenAnswer("IDM refused the code with " + e.getStatusCode(), e);
    } catch (RestClientException e) {
      throw new IdmUnusable("IDM's token endpoint " + discovery.tokenEndpoint() + " failed", e);
    }
  }

  private JWTClaimsSet verifiedClaims(
      String idToken,
      JWKSource<SecurityContext> signingKeys,
      IdmDiscovery.Document discovery,
      String nonce) {
    try {
      DefaultJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>();
      processor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, signingKeys));
      processor.setJWTClaimsSetVerifier(
          new DefaultJWTClaimsVerifier<>(
              idmSettings.clientId(),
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
      throw new UnusableTokenAnswer("IDM's ID token is not valid", e);
    }
  }
}
