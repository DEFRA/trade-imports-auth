package uk.gov.defra.trade.imports.auth.signin;

import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface SignInRoundTripRepository extends MongoRepository<SignInRoundTrip, String> {

  Optional<SignInRoundTrip> deleteByState(String state);
}
