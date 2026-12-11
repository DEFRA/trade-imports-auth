package uk.gov.defra.trade.imports.auth.signin;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A begun sign-in.
 *
 * @param state the {@code state} sent to IDM, which names this sign-in
 * @param bindingValueHash the SHA-256 hash of the binding value the browser holds
 * @param codeVerifier the PKCE code verifier the code exchange sends
 * @param nonce the nonce the ID token must carry
 * @param returnPath where the user goes once signed in
 * @param beganAt when the sign-in began
 * @param deleteAt when the sign-in can no longer be completed, and after which this record is
 *     deleted
 */
@Document("signInRoundTrips")
public record SignInRoundTrip(
    @Id String state,
    String bindingValueHash,
    String codeVerifier,
    String nonce,
    String returnPath,
    Instant beganAt,
    Instant deleteAt) {}
