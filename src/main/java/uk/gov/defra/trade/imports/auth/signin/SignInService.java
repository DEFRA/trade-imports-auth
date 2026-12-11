package uk.gov.defra.trade.imports.auth.signin;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;
import uk.gov.defra.trade.imports.auth.idm.AuthorizeRequest;
import uk.gov.defra.trade.imports.auth.idm.IdToken;
import uk.gov.defra.trade.imports.auth.idm.IdmDiscovery;
import uk.gov.defra.trade.imports.auth.idm.IdmProperties;
import uk.gov.defra.trade.imports.auth.idm.IdmRefusedSignIn;
import uk.gov.defra.trade.imports.auth.idm.IdmUnavailable;
import uk.gov.defra.trade.imports.auth.idm.IdmTokens;
import uk.gov.defra.trade.imports.auth.session.Session;
import uk.gov.defra.trade.imports.auth.session.SessionProperties;
import uk.gov.defra.trade.imports.auth.session.SessionRepository;
import uk.gov.defra.trade.imports.auth.session.SessionSealer;

/** Begins and completes sign-ins with IDM. */
@Slf4j
@Service
@RequiredArgsConstructor
public class SignInService {

  private static final String PROVIDER = "IDM";

  private final SignInRoundTripRepository roundTrips;
  private final SessionRepository sessions;
  private final MongoTemplate mongoTemplate;
  private final IdmDiscovery idmDiscovery;
  private final IdmTokens idmTokens;
  private final SessionSealer sealer;
  private final IdmProperties idm;
  private final SignInProperties signIn;
  private final SessionProperties session;

  /**
   * Keeps a new sign-in round trip and answers with where to send the browser.
   *
   * @param request the return path, and what IDM should pre-select or show
   * @return IDM's authorize URL and the binding value
   * @throws IdmUnavailable when IDM's discovery document cannot be used; nothing is kept
   */
  public BeginSignInResponse begin(BeginSignInRequest request) {
    String state = RandomValues.newValue();
    String signInRef = RandomValues.sha256Base64Url(state);
    IdmDiscovery.Document discovery = fromIdm(signInRef, "begun", idmDiscovery::document);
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
    String authorizeUrl = authorize.urlFor(discovery.authorizationEndpoint(), idm).toString();

    log.info(
        "Sign-in {} begun, relationship {}, forceReselection {}",
        signInRef,
        request.relationshipId(),
        request.forceReselection());
    return new BeginSignInResponse(authorizeUrl, bindingValue);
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
    String signInRef = RandomValues.sha256Base64Url(request.state());
    SignInRoundTrip roundTrip = useUpRoundTrip(signInRef, request.state());
    refuseUnboundOrIdmError(signInRef, roundTrip, request);

    IdToken token = exchangeCode(signInRef, roundTrip, request.code());
    long malformedEntries = RoleGrant.malformedEntriesIn(token);
    if (malformedEntries > 0) {
      log.warn(
          "Sign-in {}: IDM's ID token holds {} malformed relationship or role entries, left out",
          signInRef,
          malformedEntries);
    }
    return switch (RoleGrant.of(token)) {
      case RoleGrant.Refused(SignInRefusal refusal) -> throw logged(signInRef, refusal);
      case RoleGrant.Granted granted -> createSession(signInRef, roundTrip, token, granted);
    };
  }

  private SignInRoundTrip useUpRoundTrip(String signInRef, String state) {
    SignInRoundTrip roundTrip =
        mongoTemplate.findAndRemove(query(where("_id").is(state)), SignInRoundTrip.class);
    if (roundTrip == null) {
      log.info("Sign-in {} not completed: no round trip matches its state", signInRef);
      throw SignInRefusal.unknown();
    }
    if (Instant.now().isAfter(roundTrip.beganAt().plus(signIn.roundTripLifetime()))) {
      log.info(
          "Sign-in {} not completed: it began at {} and has expired",
          signInRef,
          roundTrip.beganAt());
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
            RandomValues.sha256Base64Url(bindingValue).getBytes(StandardCharsets.US_ASCII));
  }

  private IdToken exchangeCode(String signInRef, SignInRoundTrip roundTrip, String code) {
    try {
      return fromIdm(
          signInRef,
          "completed",
          () ->
              idmTokens.exchange(
                  idmDiscovery.document(), code, roundTrip.codeVerifier(), roundTrip.nonce()));
    } catch (IdmRefusedSignIn e) {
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
    if ("sign-in-inconsistent".equals(refusal.getCode())) {
      log.error("Sign-in {} refused, {}: {}", signInRef, refusal.getCode(), refusal.getMessage());
    } else {
      log.info("Sign-in {} refused, {}: {}", signInRef, refusal.getCode(), refusal.getMessage());
    }
    return refusal;
  }

  private CompleteSignInResponse createSession(
      String signInRef, SignInRoundTrip roundTrip, IdToken token, RoleGrant.Granted granted) {
    String sessionKey = RandomValues.newValue();
    String sessionRef = RandomValues.newValue();
    Instant now = Instant.now();
    Instant absoluteExpiresAt = now.plus(session.absoluteLifetime());

    sessions.insert(
        new Session(
            RandomValues.sha256Base64Url(sessionKey),
            sessionRef,
            token.subject(),
            PROVIDER,
            String.join(" ", token.firstName(), token.lastName()).strip(),
            granted.organisationId(),
            granted.organisationName(),
            token.currentRelationshipId(),
            granted.roleNames(),
            now,
            now,
            absoluteExpiresAt,
            absoluteExpiresAt.plus(session.deletionDelay())));

    log.info(
        "Sign-in {} completed: session {}, subject {}, organisation {}, roles {}",
        signInRef,
        sessionRef,
        token.subject(),
        granted.organisationId(),
        granted.roleNames());
    return new CompleteSignInResponse(sealer.seal(sessionKey), roundTrip.returnPath());
  }
}
