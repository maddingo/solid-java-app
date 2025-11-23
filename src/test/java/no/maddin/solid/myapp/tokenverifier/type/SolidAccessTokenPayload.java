package no.maddin.solid.myapp.tokenverifier.type;

import java.time.Instant;
import java.util.Date;
import java.util.List;

/**
 * Represents the payload of a Solid OIDC access token
 *
 * @param aud Audience claim (either "solid" or array of audience values)
 * @param clientId Optional client identifier
 * @param cnf Optional confirmation claim containing JWT Key Thumbprint
 * @param exp Token expiration time (Unix timestamp)
 * @param iat Token issued-at time (Unix timestamp)
 * @param iss Token issuer URI
 * @param webid WebID identifier
 */
public record SolidAccessTokenPayload(
    Object aud,  // Can be String "solid" or List<String>
    String clientId,
    ConfirmationClaim cnf,
    Instant exp,
    Instant iat,
    String iss,
    String webid
) {
    /**
     * Confirmation claim for DPoP binding
     *
     * @param jkt JWT Key Thumbprint
     */
    public record ConfirmationClaim(String jkt) {}

    /**
     * Check if this token is DPoP-bound
     */
    public boolean isDPoPBound() {
        return cnf != null && cnf.jkt != null;
    }

    /**
     * Get audience as a list
     */
    @SuppressWarnings("unchecked")
    public List<String> getAudienceList() {
        if (aud instanceof String) {
            return List.of((String) aud);
        } else if (aud instanceof List<?>) {
            return (List<String>) aud;
        }
        return List.of();
    }
}
