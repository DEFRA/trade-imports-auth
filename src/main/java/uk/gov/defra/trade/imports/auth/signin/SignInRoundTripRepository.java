package uk.gov.defra.trade.imports.auth.signin;

import org.springframework.data.mongodb.repository.MongoRepository;

/** Sign-in round trips, by {@code state}. */
public interface SignInRoundTripRepository extends MongoRepository<SignInRoundTrip, String> {}
