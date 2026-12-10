package uk.gov.defra.trade.imports.auth.session;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * How long a session lasts, and the key its cookie value is sealed with.
 *
 * @param absoluteLifetime how long after sign-in a session ends
 * @param deletionDelay how long after a session ends its record is kept
 * @param sealingKey the AES-256 key, 32 bytes in Base64, that seals the session key
 * @param sealingKeyVersion names the sealing key in each sealed value, so the key can be rotated
 */
@Validated
@ConfigurationProperties(prefix = "session")
public record SessionProperties(
    @NotNull Duration absoluteLifetime,
    @NotNull Duration deletionDelay,
    @NotBlank String sealingKey,
    @NotBlank String sealingKeyVersion) {}
