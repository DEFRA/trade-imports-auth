package uk.gov.defra.trade.imports.auth.signin;

import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.defra.trade.imports.auth.idm.AuthorizeRequest;
import uk.gov.defra.trade.imports.auth.idm.IdmDiscovery;
import uk.gov.defra.trade.imports.auth.idm.IdmProperties;

/** Begins sign-ins with IDM. */
@Slf4j
@Service
@RequiredArgsConstructor
public class SignInService {

  private final SignInRoundTripRepository roundTrips;
  private final IdmDiscovery idmDiscovery;
  private final IdmProperties idm;
  private final SignInProperties signIn;

  /**
   * Keeps a new sign-in round trip and answers with where to send the browser.
   *
   * @param request the return path, and what IDM should pre-select or show
   * @return IDM's authorize URL and the binding value
   */
  public BeginSignInResponse begin(BeginSignInRequest request) {
    String state = RandomValues.newValue();
    String nonce = RandomValues.newValue();
    String codeVerifier = RandomValues.newValue();
    String bindingValue = RandomValues.newValue();
    Instant beganAt = Instant.now();

    roundTrips.insert(
        new SignInRoundTrip(
            state,
            RandomValues.sha256Base64Url(bindingValue),
            codeVerifier,
            nonce,
            request.returnPath(),
            beganAt,
            beganAt.plus(signIn.roundTripLifetime())));

    AuthorizeRequest authorize =
        new AuthorizeRequest(
            state,
            nonce,
            RandomValues.sha256Base64Url(codeVerifier),
            request.relationshipId(),
            request.forceReselection());
    String authorizeUrl =
        authorize.urlFor(idmDiscovery.document().authorizationEndpoint(), idm).toString();

    log.info(
        "Sign-in {} begun, relationship {}, forceReselection {}",
        RandomValues.sha256Base64Url(state),
        request.relationshipId(),
        request.forceReselection());
    return new BeginSignInResponse(authorizeUrl, bindingValue);
  }
}
