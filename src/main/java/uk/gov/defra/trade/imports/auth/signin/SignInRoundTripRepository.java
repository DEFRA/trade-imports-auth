package uk.gov.defra.trade.imports.auth.signin;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface SignInRoundTripRepository extends MongoRepository<SignInRoundTrip, String> {

  SignInRoundTrip deleteByState(String state);
}
