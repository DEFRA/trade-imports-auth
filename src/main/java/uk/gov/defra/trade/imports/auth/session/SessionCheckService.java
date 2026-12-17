package uk.gov.defra.trade.imports.auth.session;

import com.mongodb.ReadPreference;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import uk.gov.defra.trade.imports.auth.Sha256;

/**
 * Checks that a session token names a live session, and moves its {@code lastSeenAt} on the
 * user's own page loads.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SessionCheckService {

  private final MongoTemplate mongoTemplate;
  private final SessionSealer sealer;
  private final SessionProperties sessionSettings;

  /**
   * Answers the live session a session token names. When the browser's request is the user's own
   * page load, the session's {@code lastSeenAt} becomes now.
   *
   * @param sessionToken the session cookie's sealed value
   * @param browserRequest the browser's request the check is made for
   * @return the session, with {@code lastSeenAt} after this check
   * @throws SessionRefusal when no session matches the token, or its session has ended
   */
  public SessionCheckResponse checkAndMarkSeen(String sessionToken, BrowserRequest browserRequest) {
    Session session = loadLiveSession(sessionToken);
    if (!browserRequest.isOwnPageLoad()) {
      log.info(
          "Session {} checked, lastSeenAt left at {}: not the user's own page load, {}",
          session.sessionRef(),
          session.lastSeenAt(),
          browserRequest);
      return SessionCheckResponse.of(session);
    }
    Session seen = markSeenNow(session);
    log.info("Session {} checked, lastSeenAt moved to {}", seen.sessionRef(), seen.lastSeenAt());
    return SessionCheckResponse.of(seen);
  }

  private Session loadLiveSession(String sessionToken) {
    String sessionKeyHash =
        switch (sealer.open(sessionToken)) {
          case OpeningResult.SessionKey(String sessionKey) -> Sha256.base64Url(sessionKey);
          case OpeningResult.Refused(String reason) -> {
            log.info("Session check refused: the session token does not open: {}", reason);
            throw SessionRefusal.unknown();
          }
        };
    Session session =
        mongoTemplate.findOne(
            bySessionKeyHash(sessionKeyHash).withReadPreference(ReadPreference.primary()),
            Session.class);
    if (session == null) {
      log.info("Session check refused: no session matches the session token");
      throw SessionRefusal.unknown();
    }
    refuseEnded(session, Instant.now());
    return session;
  }

  private void refuseEnded(Session session, Instant now) {
    Instant idleEndsAt = session.lastSeenAt().plus(sessionSettings.idleLifetime());
    if (now.isAfter(idleEndsAt)) {
      log.info("Session {} not live: unused since {}", session.sessionRef(), session.lastSeenAt());
      throw SessionRefusal.expired();
    }
    if (now.isAfter(session.absoluteExpiresAt())) {
      log.info("Session {} not live: it ended at {}", session.sessionRef(), session.absoluteExpiresAt());
      throw SessionRefusal.expired();
    }
  }

  private Session markSeenNow(Session session) {
    Session seen =
        mongoTemplate.findAndModify(
            bySessionKeyHash(session.sessionKeyHash()),
            new Update().set("lastSeenAt", Instant.now()),
            FindAndModifyOptions.options().returnNew(true),
            Session.class);
    if (seen == null) {
      log.info("Session {} not live: deleted during the check", session.sessionRef());
      throw SessionRefusal.unknown();
    }
    return seen;
  }

  private static Query bySessionKeyHash(String sessionKeyHash) {
    return Query.query(Criteria.where("_id").is(sessionKeyHash));
  }
}
