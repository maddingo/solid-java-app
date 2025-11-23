package no.maddin.solid.myapp.tokenverifier.algorithm;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.SignedJWT;
import no.maddin.solid.myapp.tokenverifier.type.DPoPOptions;
import no.maddin.solid.myapp.tokenverifier.type.SolidAccessTokenPayload;
import no.maddin.solid.myapp.tokenverifier.type.SolidAuthenticationScheme;
import no.maddin.solid.myapp.tokenverifier.type.SolidTokenVerificationException;

import java.net.URI;
import java.text.ParseException;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * Verifies Solid OIDC access tokens
 */
public class AccessTokenVerifier {
    private static final long MAX_TOKEN_AGE_SECONDS = 86400; // 24 hours
    private static final String REQUIRED_AUDIENCE = "solid";

    private final WebIDIssuerRetriever issuerRetriever;
    private final JWKSetRetriever jwkSetRetriever;
    private final DPoPVerifier dpopVerifier;
    private final boolean ignoreLocalhostId;

    public AccessTokenVerifier(
        WebIDIssuerRetriever issuerRetriever,
        JWKSetRetriever jwkSetRetriever,
        DPoPVerifier dpopVerifier,
        boolean ignoreLocalhostIds)
    {
        this.issuerRetriever = issuerRetriever;
        this.jwkSetRetriever = jwkSetRetriever;
        this.dpopVerifier = dpopVerifier;
        this.ignoreLocalhostId = ignoreLocalhostIds;
    }

    /**
     * Verify a Solid access token
     *
     * @param authorizationHeader Authorization header value
     * @param dpopOptions Optional DPoP options
     * @return Verified access token payload
     * @throws SolidTokenVerificationException if verification fails
     */
    public SolidAccessTokenPayload verify(String authorizationHeader, DPoPOptions dpopOptions)
            throws SolidTokenVerificationException {

        // Parse authorization header
        String[] headerParts = TokenParser.parseAuthorizationHeader(authorizationHeader);
        String scheme = headerParts[0];
        String tokenString = headerParts[1];

        // Parse JWT
        SignedJWT jwt;
        try {
            jwt = SignedJWT.parse(tokenString);
        } catch (ParseException e) {
            throw new SolidTokenVerificationException("Failed to parse access token JWT", e);
        }

        // Extract and validate payload
        SolidAccessTokenPayload payload = extractAndValidatePayload(jwt);

        // Verify authentication scheme matches token binding
        SolidAuthenticationScheme authScheme = SolidAuthenticationScheme.fromString(scheme);
        if (payload.isDPoPBound() && authScheme != SolidAuthenticationScheme.DPOP) {
            throw new SolidTokenVerificationException(
                "Token is DPoP-bound but Bearer scheme was used"
            );
        }

        // Verify issuer is trusted for this WebID
        verifyIssuerTrusted(payload.webid(), payload.iss());

        // Verify JWT signature
        verifyJWTSignature(jwt, payload.iss());

        // Verify DPoP binding if applicable
        if (payload.isDPoPBound() || authScheme == SolidAuthenticationScheme.DPOP) {
            dpopVerifier.verifyDPoPProof(payload, dpopOptions, tokenString);
        }

        return payload;
    }

    /**
     * Extract and validate token payload
     */
    private SolidAccessTokenPayload extractAndValidatePayload(SignedJWT jwt)
            throws SolidTokenVerificationException {
        try {
            Map<String, Object> claims = jwt.getJWTClaimsSet().getClaims();

            // Extract required claims
            Object aud = claims.get("aud");
            String clientId = (String) claims.get("client_id");
            String iss = (String) claims.get("iss");
            String webid = (String) claims.get("webid");
            Date expNumber = (Date) claims.get("exp");
            Date iatNumber = (Date) claims.get("iat");

            // Extract optional cnf claim
            SolidAccessTokenPayload.ConfirmationClaim cnf = null;
            @SuppressWarnings("unchecked")
            Map<String, Object> cnfMap = (Map<String, Object>) claims.get("cnf");
            if (cnfMap != null) {
                String jkt = (String) cnfMap.get("jkt");
                if (jkt != null) {
                    cnf = new SolidAccessTokenPayload.ConfirmationClaim(jkt);
                }
            }

            // Validate required claims
            if (iss == null || webid == null || expNumber == null || iatNumber == null) {
                throw new SolidTokenVerificationException(
                    "Access token missing required claims (iss, webid, exp, iat)"
                );
            }

            // Validate audience
            if (aud == null) {
                throw new SolidTokenVerificationException("Access token missing aud claim");
            }
            validateAudience(aud);

            // Validate URIs are secure (https)
            validateSecureURI(iss, "issuer");
            validateSecureURI(webid, "webid");

            // Validate token expiration
            Instant now = Instant.now();
            Instant exp = expNumber.toInstant();
            Instant iat = iatNumber.toInstant();

            if (exp.isBefore(now)) {
                throw new SolidTokenVerificationException("Access token has expired");
            }

            if (iat.isAfter(now.plusSeconds(MAX_TOKEN_AGE_SECONDS))) {
                throw new SolidTokenVerificationException("Access token issued in the future");
            }

            return new SolidAccessTokenPayload(aud, clientId, cnf, exp, iat, iss, webid);

        } catch (ParseException e) {
            throw new SolidTokenVerificationException("Failed to parse token claims", e);
        } catch (ClassCastException e) {
            throw new SolidTokenVerificationException("Invalid token claim types", e);
        }
    }

    /**
     * Validate audience claim
     */
    private void validateAudience(Object aud) throws SolidTokenVerificationException {
        if (aud instanceof String) {
            if (!REQUIRED_AUDIENCE.equals(aud)) {
                throw new SolidTokenVerificationException(
                    "Invalid audience. Expected: " + REQUIRED_AUDIENCE + ", got: " + aud
                );
            }
        } else if (aud instanceof List) {
            @SuppressWarnings("unchecked")
            List<String> audList = (List<String>) aud;
            if (!audList.contains(REQUIRED_AUDIENCE)) {
                throw new SolidTokenVerificationException(
                    "Audience must contain: " + REQUIRED_AUDIENCE
                );
            }
        } else {
            throw new SolidTokenVerificationException("Invalid audience claim type");
        }
    }

    /**
     * Validate URI uses HTTPS scheme
     */
    private void validateSecureURI(String uri, String claimName) throws SolidTokenVerificationException {
        try {
            URI parsedUri = URI.create(uri);
            if (ignoreLocalhostId && "localhost".equals(parsedUri.getHost())) {
                return;
            }
            if (!"https".equalsIgnoreCase(parsedUri.getScheme())) {
                throw new SolidTokenVerificationException(
                    claimName + " must use HTTPS scheme: " + uri
                );
            }
        } catch (IllegalArgumentException e) {
            throw new SolidTokenVerificationException("Invalid " + claimName + " URI: " + uri, e);
        }
    }

    /**
     * Verify that the issuer is trusted for the given WebID
     */
    private void verifyIssuerTrusted(String webid, String issuer)
            throws SolidTokenVerificationException {
        List<String> trustedIssuers = issuerRetriever.retrieveIssuers(webid);
        if (!trustedIssuers.contains(issuer)) {
            throw new SolidTokenVerificationException(
                "Issuer " + issuer + " is not trusted for WebID " + webid
            );
        }
    }

    /**
     * Verify JWT signature using issuer's JWK set
     */
    private void verifyJWTSignature(SignedJWT jwt, String issuer)
            throws SolidTokenVerificationException {
        try {
            // Get issuer's JWK set
            JWKSet jwkSet = jwkSetRetriever.retrieveJWKSet(issuer);

            // Get key ID from JWT header
            String kid = jwt.getHeader().getKeyID();

            // Find matching key in JWK set
            JWK jwk = null;
            if (kid != null) {
                jwk = jwkSet.getKeyByKeyId(kid);
            }

            // If no kid or key not found, try to find by algorithm
            if (jwk == null) {
                JWSAlgorithm alg = jwt.getHeader().getAlgorithm();
                for (JWK key : jwkSet.getKeys()) {
                    if (key.getAlgorithm() != null && key.getAlgorithm().equals(alg)) {
                        jwk = key;
                        break;
                    }
                }
            }

            if (jwk == null) {
                throw new SolidTokenVerificationException(
                    "No matching JWK found for token verification"
                );
            }

            // Create verifier and verify signature
            JWSVerifier verifier = createVerifier(jwk);
            if (!jwt.verify(verifier)) {
                throw new SolidTokenVerificationException("JWT signature verification failed");
            }

        } catch (JOSEException e) {
            throw new SolidTokenVerificationException("Failed to verify JWT signature", e);
        }
    }

    /**
     * Create JWS verifier for the given JWK
     */
    private JWSVerifier createVerifier(JWK jwk) throws SolidTokenVerificationException {
        try {
            if (jwk instanceof RSAKey) {
                return new RSASSAVerifier((RSAKey) jwk);
            } else if (jwk instanceof ECKey) {
                return new ECDSAVerifier((ECKey) jwk);
            } else {
                throw new SolidTokenVerificationException(
                    "Unsupported JWK type: " + jwk.getKeyType()
                );
            }
        } catch (JOSEException e) {
            throw new SolidTokenVerificationException("Failed to create JWS verifier", e);
        }
    }
}
