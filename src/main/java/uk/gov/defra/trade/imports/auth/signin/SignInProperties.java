package uk.gov.defra.trade.imports.auth.signin;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * How long a sign-in may take.
 *
 * @param roundTripLifetime how long after a sign-in begins it can still be completed
 */
@Validated
@ConfigurationProperties(prefix = "sign-in")
public record SignInProperties(@NotNull Duration roundTripLifetime) {}
