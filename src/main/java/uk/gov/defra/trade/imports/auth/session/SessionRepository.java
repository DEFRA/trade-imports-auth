package uk.gov.defra.trade.imports.auth.session;

import org.springframework.data.mongodb.repository.MongoRepository;

/** Sessions, by the hash of their session key. */
public interface SessionRepository extends MongoRepository<Session, String> {}
