package no.maddin.solid.myapp.tokenverifier.algorithm;

import no.maddin.solid.myapp.tokenverifier.type.SolidAuthenticationScheme;
import no.maddin.solid.myapp.tokenverifier.type.SolidTokenVerificationException;

/**
 * Utility class for parsing authentication headers and extracting tokens
 */
public class TokenParser {

    /**
     * Parse authorization header and extract scheme and token
     *
     * @param authorizationHeader The Authorization header value
     * @return Array with [scheme, token]
     * @throws SolidTokenVerificationException if header is invalid
     */
    public static String[] parseAuthorizationHeader(String authorizationHeader)
            throws SolidTokenVerificationException {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            throw new SolidTokenVerificationException("Authorization header is required");
        }

        String[] parts = authorizationHeader.split(" ", 2);
        if (parts.length != 2) {
            throw new SolidTokenVerificationException(
                "Invalid authorization header format. Expected: '<scheme> <token>'"
            );
        }

        String scheme = parts[0];
        String token = parts[1];

        // Validate scheme
        try {
            SolidAuthenticationScheme.fromString(scheme);
        } catch (IllegalArgumentException e) {
            throw new SolidTokenVerificationException(
                "Unsupported authentication scheme: " + scheme, e
            );
        }

        return new String[]{scheme, token};
    }

    /**
     * Split JWT into its three parts: header, payload, signature
     *
     * @param jwt The JWT string
     * @return Array with [header, payload, signature]
     * @throws SolidTokenVerificationException if JWT format is invalid
     */
    public static String[] splitJWT(String jwt) throws SolidTokenVerificationException {
        if (jwt == null || jwt.isBlank()) {
            throw new SolidTokenVerificationException("JWT is required");
        }

        String[] parts = jwt.split("\\.");
        if (parts.length != 3) {
            throw new SolidTokenVerificationException(
                "Invalid JWT format. Expected 3 parts separated by '.', got " + parts.length
            );
        }

        return parts;
    }
}
