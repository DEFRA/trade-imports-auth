package uk.gov.defra.trade.imports.auth.idm;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * How this service reaches IDM, and who it is to IDM.
 *
 * @param discoveryUrl IDM's OpenID Connect discovery document, as this service reaches it
 * @param browserFacingOrigin the origin the browser reaches IDM on, when it differs from the
 *     discovery document's; blank when they are the same
 * @param clientId this service's client id at IDM
 * @param clientSecret this service's client secret at IDM
 * @param serviceId the service IDM's roles are held for
 * @param policy the IDM policy the authorize request names
 * @param redirectUrl where IDM sends the browser back to, the front door's callback
 * @param metadataCacheTtl how long IDM's discovery document and key set are kept before they
 *     are fetched again
 */
@Validated
@ConfigurationProperties(prefix = "idm")
public record IdmProperties(
    @NotNull URI discoveryUrl,
    String browserFacingOrigin,
    @NotBlank String clientId,
    @NotBlank String clientSecret,
    @NotBlank String serviceId,
    @NotBlank String policy,
    @NotNull URI redirectUrl,
    @NotNull Duration metadataCacheTtl) {}
