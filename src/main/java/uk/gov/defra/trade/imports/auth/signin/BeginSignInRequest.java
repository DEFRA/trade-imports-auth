package uk.gov.defra.trade.imports.auth.signin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A request to begin a sign-in.
 *
 * @param returnPath the INS path to send the user to once signed in, starting with a single
 *     {@code /}
 * @param relationshipId a relationship for IDM to pre-select, or null
 * @param forceReselection whether IDM shows its organisation picker again
 */
public record BeginSignInRequest(
    @NotBlank
        @Size(max = 2048)
        @Pattern(regexp = "/(?![/\\\\]).*", message = "must be a path starting with a single /")
        String returnPath,
    @Size(max = 64)
        @Pattern(regexp = "[A-Za-z0-9-]+", message = "must hold only letters, digits and hyphens")
        String relationshipId,
    boolean forceReselection) {}
