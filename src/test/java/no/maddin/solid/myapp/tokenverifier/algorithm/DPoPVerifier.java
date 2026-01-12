package no.maddin.solid.myapp.tokenverifier.algorithm;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.SignedJWT;
import no.maddin.solid.myapp.tokenverifier.cache.DPoPJTICache;
import no.maddin.solid.myapp.tokenverifier.type.DPoPOptions;
import no.maddin.solid.myapp.tokenverifier.type.DPoPTokenPayload;
import no.maddin.solid.myapp.tokenverifier.type.SolidAccessTokenPayload;
import no.maddin.solid.myapp.tokenverifier.type.SolidTokenVerificationException;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.ParseException;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

/**
 * Verifies DPoP (Demonstration of Proof-of-Possession) tokens
 */
public class DPoPVerifier {
    private static final long MAX_TOKEN_AGE_SECONDS = 60;
    private static final String DPOP_TYPE = "dpop+jwt";

    private final DPoPJTICache jtiCache;

    public DPoPVerifier(DPoPJTICache jtiCache) {
        this.jtiCache = jtiCache;
    }

    /**
     * Verify DPoP proof token
     *
     * @param accessToken The access token payload
     * @param dpopOptions DPoP options containing header, method, and URL
     * @param accessTokenString The raw access token string for hash verification
     * @throws SolidTokenVerificationException if verification fails
     */
    public void verifyDPoPProof(
        SolidAccessTokenPayload accessToken,
        DPoPOptions dpopOptions,
        String accessTokenString
    ) throws SolidTokenVerificationException {

        if (dpopOptions == null || dpopOptions.header() == null) {
            throw new SolidTokenVerificationException("DPoP header is required for DPoP-bound tokens");
        }

        try {
            // Parse DPoP JWT
            SignedJWT dpopJWT = SignedJWT.parse(dpopOptions.header());

            // Verify JWT type
            String type = dpopJWT.getHeader().getType().getType();
            if (!DPOP_TYPE.equals(type)) {
                throw new SolidTokenVerificationException(
                    "Invalid DPoP token type. Expected: " + DPOP_TYPE + ", got: " + type
                );
            }

            // Extract JWK from header
            JWK jwk = dpopJWT.getHeader().getJWK();
            if (jwk == null) {
                throw new SolidTokenVerificationException("DPoP token must contain JWK in header");
            }

            // Verify signature using embedded JWK
            JWSVerifier verifier = createVerifier(jwk);
            if (!dpopJWT.verify(verifier)) {
                throw new SolidTokenVerificationException("DPoP signature verification failed");
            }

            // Extract payload
            Map<String, Object> claims = dpopJWT.getJWTClaimsSet().getClaims();
            DPoPTokenPayload dpopPayload = extractDPoPPayload(claims);

            // Verify token age (must be recent)
            long now = Instant.now().getEpochSecond();
            long age = now - dpopPayload.iat();
            if (age > MAX_TOKEN_AGE_SECONDS) {
                throw new SolidTokenVerificationException(
                    "DPoP token is too old. Age: " + age + "s, max: " + MAX_TOKEN_AGE_SECONDS + "s"
                );
            }
            if (age < -MAX_TOKEN_AGE_SECONDS) {
                throw new SolidTokenVerificationException("DPoP token issued in the future");
            }

            // Verify JWK thumbprint matches access token cnf claim
            if (accessToken.cnf() == null || accessToken.cnf().jkt() == null) {
                throw new SolidTokenVerificationException(
                    "Access token must contain cnf claim for DPoP binding"
                );
            }

            String jwkThumbprint = jwk.computeThumbprint().toString();
            if (!accessToken.cnf().jkt().equals(jwkThumbprint)) {
                throw new SolidTokenVerificationException(
                    "DPoP JWK thumbprint does not match access token cnf claim"
                );
            }

            // Verify HTTP method
            if (!dpopPayload.htm().equalsIgnoreCase(dpopOptions.method().name())) {
                throw new SolidTokenVerificationException(
                    "DPoP HTTP method mismatch. Expected: " + dpopOptions.method() +
                    ", got: " + dpopPayload.htm()
                );
            }

            // Verify HTTP URI
            if (!dpopPayload.htu().equals(dpopOptions.url())) {
                throw new SolidTokenVerificationException(
                    "DPoP HTTP URI mismatch. Expected: " + dpopOptions.url() +
                    ", got: " + dpopPayload.htu()
                );
            }

            // Check for replay attack (JTI must not have been seen before)
            if (jtiCache.hasSeen(dpopPayload.jti())) {
                throw new SolidTokenVerificationException(
                    "DPoP token replay detected. JTI already used: " + dpopPayload.jti()
                );
            }

            // Verify access token hash if present
            if (dpopPayload.ath() != null) {
                String computedHash = computeAccessTokenHash(accessTokenString);
                if (!dpopPayload.ath().equals(computedHash)) {
                    throw new SolidTokenVerificationException(
                        "DPoP access token hash mismatch"
                    );
                }
            }

        } catch (ParseException e) {
            throw new SolidTokenVerificationException("Failed to parse DPoP token", e);
        } catch (JOSEException e) {
            throw new SolidTokenVerificationException("DPoP signature verification failed", e);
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

    /**
     * Extract DPoP payload from claims map
     */
    private DPoPTokenPayload extractDPoPPayload(Map<String, Object> claims)
            throws SolidTokenVerificationException {
        try {
            String htm = (String) claims.get("htm");
            String htu = (String) claims.get("htu");
            Number iatNumber = (Number) claims.get("iat");
            String jti = (String) claims.get("jti");
            String ath = (String) claims.get("ath");

            if (htm == null || htu == null || iatNumber == null || jti == null) {
                throw new SolidTokenVerificationException(
                    "DPoP token missing required claims (htm, htu, iat, jti)"
                );
            }

            return new DPoPTokenPayload(htm, htu, iatNumber.longValue(), jti, ath);
        } catch (ClassCastException e) {
            throw new SolidTokenVerificationException("Invalid DPoP token claim types", e);
        }
    }

    /**
     * Compute SHA-256 hash of access token for ath claim verification
     */
    private String computeAccessTokenHash(String accessToken) throws SolidTokenVerificationException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(accessToken.getBytes());
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new SolidTokenVerificationException("Failed to compute access token hash", e);
        }
    }
}
