package no.maddin.solid.myapp.tokenverifier;

import no.maddin.solid.myapp.tokenverifier.cache.DPoPJTICache;
import no.maddin.solid.myapp.tokenverifier.cache.IssuerKeySetCache;
import no.maddin.solid.myapp.tokenverifier.cache.WebIDIssuersCache;
import no.maddin.solid.myapp.tokenverifier.type.DPoPOptions;
import no.maddin.solid.myapp.tokenverifier.type.RequestMethod;
import no.maddin.solid.myapp.tokenverifier.type.SolidAccessTokenPayload;
import no.maddin.solid.myapp.tokenverifier.type.SolidTokenVerificationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test cases for SolidTokenVerifier
 * <p>
 * Note: These are basic structural tests. Full integration testing would require:
 * - A test Solid Identity Provider
 * - Valid test tokens
 * - Mock WebID profiles with OIDC issuer claims
 */
class SolidTokenVerifierTest {

    private SolidTokenVerifier verifier;

    @BeforeEach
    void setUp() {
        verifier = SolidTokenVerifier.create();
    }

    @Test
    void testCreateVerifier() {
        assertNotNull(verifier, "Verifier should be created");
    }

    @Test
    void testCreateFactoryMethod() {
        SolidTokenVerifier verifier = SolidTokenVerifier.create();
        assertNotNull(verifier, "Factory method should create verifier");
    }

    @Test
    void testVerifyWithNullAuthorizationHeader() {
        assertThrows(SolidTokenVerificationException.class, () -> {
            verifier.verify(null);
        }, "Should throw exception for null authorization header");
    }

    @Test
    void testVerifyWithEmptyAuthorizationHeader() {
        assertThrows(SolidTokenVerificationException.class, () -> {
            verifier.verify("");
        }, "Should throw exception for empty authorization header");
    }

    @Test
    void testVerifyWithInvalidAuthorizationHeaderFormat() {
        assertThrows(SolidTokenVerificationException.class, () -> {
            verifier.verify("InvalidHeaderWithoutSpace");
        }, "Should throw exception for invalid header format");
    }

    @Test
    void testVerifyWithUnsupportedScheme() {
        assertThrows(SolidTokenVerificationException.class, () -> {
            verifier.verify("Basic sometoken");
        }, "Should throw exception for unsupported authentication scheme");
    }

    @Test
    void testVerifyWithInvalidJWT() {
        assertThrows(SolidTokenVerificationException.class, () -> {
            verifier.verify("Bearer invalid.jwt");
        }, "Should throw exception for invalid JWT format");
    }

    @Test
    void testDPoPJTICache() {
        DPoPJTICache cache = new DPoPJTICache();

        // First time seeing JTI should return false
        assertFalse(cache.hasSeen("jti-123"), "First use of JTI should return false");

        // Second time should return true (replay detected)
        assertTrue(cache.hasSeen("jti-123"), "Replay of JTI should return true");
    }

    @Test
    void testIssuerKeySetCache() {
        IssuerKeySetCache cache = new IssuerKeySetCache();

        assertNull(cache.get("https://issuer.example"), "Cache should be empty initially");

        cache.clear();
        assertEquals(0, cache.size(), "Cache should be empty after clear");
    }

    @Test
    void testWebIDIssuersCache() {
        WebIDIssuersCache cache = new WebIDIssuersCache();

        assertNull(cache.get("https://example.com/profile#me"), "Cache should be empty initially");

        cache.clear();
        assertEquals(0, cache.size(), "Cache should be empty after clear");
    }

    @Test
    void testDPoPOptions() {
        DPoPOptions options = new DPoPOptions(
            "eyJ...",
            RequestMethod.GET,
            "https://example.com/resource"
        );

        assertEquals("eyJ...", options.header());
        assertEquals(RequestMethod.GET, options.method());
        assertEquals("https://example.com/resource", options.url());
    }

    /**
     * Example of how to use the verifier with a real token
     * This test is disabled because it requires a valid Solid access token
     */
    void exampleUsage() throws SolidTokenVerificationException {
        SolidTokenVerifier verifier = SolidTokenVerifier.create();

        // For Bearer token
        String authHeader = "Bearer eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9...";
        SolidAccessTokenPayload payload = verifier.verify(authHeader);
        System.out.println("Verified WebID: " + payload.webid());
        System.out.println("Client ID: " + payload.clientId());

        // For DPoP-bound token
        String dpopAuthHeader = "DPoP eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9...";
        String dpopHeader = "eyJhbGciOiJFUzI1NiIsInR5cCI6ImRwb3Arand0In0...";
        DPoPOptions dpopOptions = new DPoPOptions(
            dpopHeader,
            RequestMethod.GET,
            "https://storage.example/resource"
        );
        SolidAccessTokenPayload dpopPayload = verifier.verify(dpopAuthHeader, dpopOptions);
        System.out.println("Verified DPoP-bound WebID: " + dpopPayload.webid());
    }
}
