package uk.gov.defra.trade.imports.auth.signin;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.defra.trade.imports.auth.Sha256;
import uk.gov.defra.trade.imports.auth.idm.AuthorizeRequest;
import uk.gov.defra.trade.imports.auth.idm.IdTokenClaims;
import uk.gov.defra.trade.imports.auth.idm.IdmDiscovery;
import uk.gov.defra.trade.imports.auth.idm.IdmProperties;
import uk.gov.defra.trade.imports.auth.idm.IdmTokens;
import uk.gov.defra.trade.imports.auth.idm.IdmUnavailable;
import uk.gov.defra.trade.imports.auth.idm.UnusableTokenAnswer;
import uk.gov.defra.trade.imports.auth.session.Session;
import uk.gov.defra.trade.imports.auth.session.SessionProperties;
import uk.gov.defra.trade.imports.auth.session.SessionRepository;
import uk.gov.defra.trade.imports.auth.session.SessionSealer;

/** Begins and completes sign-ins with IDM. */
@Slf4j
@Service
@RequiredArgsConstructor
public class SignInService {

  private final SignInRoundTripRepository roundTrips;
  private final SessionRepository sessions;
  private final IdmDiscovery idmDiscovery;
  private final IdmTokens idmTokens;
  private final SessionSealer sealer;
  private final IdmProperties idmSettings;
  private final SignInProperties signInSettings;
  private final SessionProperties sessionSettings;

  /**
   * Keeps a new sign-in round trip and answers with where to send the browser.
   *
   * @param request the return path, and what IDM should pre-select or show
   * @return IDM's authorize URL and the binding value
   * @throws IdmUnavailable when IDM's discovery document cannot be used; nothing is kept
   */
  public BeginSignInResponse begin(BeginSignInRequest request) {
    String state = RandomValues.newValue();
    String signInRef = Sha256.base64Url(state);
    IdmDiscovery.Document discovery = fromIdm(signInRef, "begun", idmDiscovery::document);
    String nonce = RandomValues.newValue();
    String codeVerifier = RandomValues.newValue();
    String bindingValue = RandomValues.newValue();
    Instant beganAt = Instant.now();
    Instant bindingExpiresAt = beganAt.plus(signInSettings.roundTripLifetime());

    roundTrips.insert(
        new SignInRoundTrip(
            state,
            Sha256.base64Url(bindingValue),
            codeVerifier,
            nonce,
            request.returnPath(),
            beganAt,
            bindingExpiresAt));

    AuthorizeRequest authorize =
        new AuthorizeRequest(
            state,
            nonce,
            Sha256.base64Url(codeVerifier),
            request.relationshipId(),
            request.forceReselection());
    String authorizeUrl =
        authorize.urlFor(discovery.authorizationEndpoint(), idmSettings).toString();

    log.info(
        "Sign-in {} begun, relationship {}, forceReselection {}",
        signInRef,
        request.relationshipId(),
        request.forceReselection());
    return new BeginSignInResponse(authorizeUrl, bindingValue, bindingExpiresAt);
  }

  /**
   * Uses up the sign-in's round trip, exchanges IDM's code and creates the session.
   *
   * @param request the callback's values and the binding cookie's value
   * @return the sealed session value and the return path
   * @throws SignInRefusal when the sign-in is unknown, refused, inconsistent or refused access
   * @throws IdmUnavailable when IDM cannot be reached or fails; the round trip is used up
   */
  public CompleteSignInResponse complete(CompleteSignInRequest request) {
    String signInRef = Sha256.base64Url(request.state());
    SignInRoundTrip roundTrip = useUpRoundTrip(signInRef, request.state());
    refuseUnboundOrIdmError(signInRef, roundTrip, request);

    IdTokenClaims claims = exchangeCode(signInRef, roundTrip, request.code());
    claims
        .unreadableEntries()
        .forEach(
            entry ->
                log.warn(
                    "Sign-in {}: IDM's ID token holds an unreadable entry, left out: {}",
                    signInRef,
                    entry));
    return switch (RoleGrant.of(claims)) {
      case RoleGrant.Refused(SignInRefusal refusal) -> throw logged(signInRef, refusal);
      case RoleGrant.Granted granted -> createSession(signInRef, roundTrip, claims, granted);
    };
  }

  private SignInRoundTrip useUpRoundTrip(String signInRef, String state) {
    SignInRoundTrip roundTrip =
        roundTrips
            .deleteByState(state)
            .orElseThrow(
                () -> {
                  log.info("Sign-in {} not completed: no round trip matches its state", signInRef);
                  return SignInRefusal.unknown();
                });
    if (Instant.now().isAfter(roundTrip.deleteAt())) {
      log.info(
          "Sign-in {} not completed: it expired at {}", signInRef, roundTrip.deleteAt());
      throw SignInRefusal.unknown();
    }
    return roundTrip;
  }

  private void refuseUnboundOrIdmError(
      String signInRef, SignInRoundTrip roundTrip, CompleteSignInRequest request) {
    if (!bindingMatches(roundTrip, request.bindingValue())) {
      log.info("Sign-in {} refused: the binding value is missing or different", signInRef);
      throw SignInRefusal.refused("The binding value is missing or different");
    }
    if (request.error() != null) {
      log.info(
          "Sign-in {} refused: IDM answered {}: {}",
          signInRef,
          request.error(),
          request.errorDescription());
      throw SignInRefusal.refused("IDM answered " + request.error());
    }
  }

  private static boolean bindingMatches(SignInRoundTrip roundTrip, String bindingValue) {
    return bindingValue != null
        && MessageDigest.isEqual(
            roundTrip.bindingValueHash().getBytes(StandardCharsets.US_ASCII),
            Sha256.base64Url(bindingValue).getBytes(StandardCharsets.US_ASCII));
  }

  private IdTokenClaims exchangeCode(String signInRef, SignInRoundTrip roundTrip, String code) {
    try {
      return fromIdm(
          signInRef,
          "completed",
          () ->
              idmTokens.exchange(
                  idmDiscovery.document(), code, roundTrip.codeVerifier(), roundTrip.nonce()));
    } catch (UnusableTokenAnswer e) {
      log.warn("Sign-in {} refused: {}", signInRef, e.getMessage(), e);
      throw SignInRefusal.refused(e.getMessage());
    }
  }

  private static <T> T fromIdm(String signInRef, String outcome, Supplier<T> call) {
    try {
      return call.get();
    } catch (IdmUnavailable e) {
      log.warn("Sign-in {} not {}: {}", signInRef, outcome, e.getMessage(), e);
      throw e;
    }
  }

  private static SignInRefusal logged(String signInRef, SignInRefusal refusal) {
    if (refusal.isIdmAtFault()) {
      log.error("Sign-in {} refused, {}: {}", signInRef, refusal.getCode(), refusal.getMessage());
    } else {
      log.info("Sign-in {} refused, {}: {}", signInRef, refusal.getCode(), refusal.getMessage());
    }
    return refusal;
  }

  private CompleteSignInResponse createSession(
      String signInRef,
      SignInRoundTrip roundTrip,
      IdTokenClaims claims,
      RoleGrant.Granted granted) {
    String sessionKey = RandomValues.newValue();
    String sessionRef = RandomValues.newValue();
    Instant now = Instant.now();
    Instant absoluteExpiresAt = now.plus(sessionSettings.absoluteLifetime());

    sessions.insert(
        new Session(
            Sha256.base64Url(sessionKey),
            sessionRef,
            claims.subject(),
            "IDM",
            String.join(" ", claims.firstName(), claims.lastName()).strip(),
            granted.organisationId(),
            granted.organisationName(),
            claims.currentRelationshipId(),
            granted.roleNames(),
            now,
            now,
            absoluteExpiresAt,
            absoluteExpiresAt.plus(sessionSettings.deletionDelay())));

    log.info(
        "Sign-in {} completed: session {}, subject {}, organisation {}, roles {}",
        signInRef,
        sessionRef,
        claims.subject(),
        granted.organisationId(),
        granted.roleNames());
    return new CompleteSignInResponse(
        sealer.seal(sessionKey), roundTrip.returnPath(), absoluteExpiresAt);
  }
}
