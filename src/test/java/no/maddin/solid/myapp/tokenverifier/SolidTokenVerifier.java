package no.maddin.solid.myapp.tokenverifier;

import no.maddin.solid.myapp.tokenverifier.algorithm.AccessTokenVerifier;
import no.maddin.solid.myapp.tokenverifier.algorithm.DPoPVerifier;
import no.maddin.solid.myapp.tokenverifier.algorithm.JWKSetRetriever;
import no.maddin.solid.myapp.tokenverifier.algorithm.WebIDIssuerRetriever;
import no.maddin.solid.myapp.tokenverifier.cache.DPoPJTICache;
import no.maddin.solid.myapp.tokenverifier.cache.IssuerKeySetCache;
import no.maddin.solid.myapp.tokenverifier.cache.WebIDIssuersCache;
import no.maddin.solid.myapp.tokenverifier.type.DPoPOptions;
import no.maddin.solid.myapp.tokenverifier.type.RequestMethod;
import no.maddin.solid.myapp.tokenverifier.type.SolidAccessTokenPayload;
import no.maddin.solid.myapp.tokenverifier.type.SolidTokenVerificationException;

/**
 * Main entry point for Solid OIDC Access Token verification
 * <p>
 * This class verifies Solid OIDC access tokens by validating their webid claim
 * and confirming ownership of a WebID. It supports both DPoP-bound and Bearer tokens.
 * <p>
 * Features:
 * - DPoP Bound Access Tokens
 * - Bearer Access Tokens
 * - Caching of WebID Identity Providers
 * - Caching of Identity Providers JSON Web Key Sets
 * - Caching of DPoP token identifiers for replay mitigation
 * <p>
 * Example usage:
 * <pre>
 * SolidTokenVerifier verifier = SolidTokenVerifier.create();
 *
 * try {
 *     SolidAccessTokenPayload payload = verifier.verify(
 *         authorizationHeader,
 *         new DPoPOptions(dpopHeader, RequestMethod.GET, requestUrl)
 *     );
 *     System.out.println("Verified WebID: " + payload.webid());
 *     System.out.println("Client ID: " + payload.clientId());
 * } catch (SolidTokenVerificationException e) {
 *     System.err.println("Token verification failed: " + e.getMessage());
 * }
 * </pre>
 */
public class SolidTokenVerifier {
    private final AccessTokenVerifier verifier;

    /**
     * Create a new SolidTokenVerifier with custom caches
     *
     * @param jtiCache           Cache for DPoP JWT identifiers
     * @param issuerKeySetCache  Cache for issuer JWK sets
     * @param webIDIssuersCache  Cache for WebID issuers
     * @param ignoreLocalhostIds
     */
    private SolidTokenVerifier(
        DPoPJTICache jtiCache,
        IssuerKeySetCache issuerKeySetCache,
        WebIDIssuersCache webIDIssuersCache,
        boolean ignoreLocalhostIds)
    {
        WebIDIssuerRetriever issuerRetriever = new WebIDIssuerRetriever(webIDIssuersCache);
        JWKSetRetriever jwkSetRetriever = new JWKSetRetriever(issuerKeySetCache);
        DPoPVerifier dpopVerifier = new DPoPVerifier(jtiCache);

        this.verifier = new AccessTokenVerifier(issuerRetriever, jwkSetRetriever, dpopVerifier, ignoreLocalhostIds);
    }

    /**
     * Verify a Solid OIDC access token
     *
     * @param authorizationHeader Authorization header value (e.g., "Bearer <token>" or "DPoP <token>")
     * @return Verified access token payload containing webid and client_id
     * @throws SolidTokenVerificationException if verification fails
     */
    public SolidAccessTokenPayload verify(String authorizationHeader)
            throws SolidTokenVerificationException {
        return verify(authorizationHeader, null);
    }

    /**
     * Verify a Solid OIDC access token with DPoP binding
     *
     * @param authorizationHeader Authorization header value (e.g., "DPoP <token>")
     * @param dpopOptions DPoP options containing header, method, and URL
     * @return Verified access token payload containing webid and client_id
     * @throws SolidTokenVerificationException if verification fails
     */
    public SolidAccessTokenPayload verify(String authorizationHeader, DPoPOptions dpopOptions)
            throws SolidTokenVerificationException {
        return verifier.verify(authorizationHeader, dpopOptions);
    }

    /**
     * Convenience method to verify a DPoP-bound token
     *
     * @param authorizationHeader Authorization header value
     * @param dpopHeader DPoP header value
     * @param method HTTP request method
     * @param url Request URL
     * @return Verified access token payload
     * @throws SolidTokenVerificationException if verification fails
     */
    public SolidAccessTokenPayload verify(
        String authorizationHeader,
        String dpopHeader,
        RequestMethod method,
        String url
    ) throws SolidTokenVerificationException {
        DPoPOptions options = new DPoPOptions(dpopHeader, method, url);
        return verify(authorizationHeader, options);
    }

    /**
     * Create a new SolidTokenVerifier with default configuration
     * This factory method matches the TypeScript API: createSolidTokenVerifier()
     *
     * @return A new SolidTokenVerifier instance
     */
    public static SolidTokenVerifier create() {
        return create(false);
    }

    public static SolidTokenVerifier create(boolean ignoreLocalhostIds) {
        return new SolidTokenVerifier(new DPoPJTICache(), new IssuerKeySetCache(), new WebIDIssuersCache(), ignoreLocalhostIds);
    }
}
