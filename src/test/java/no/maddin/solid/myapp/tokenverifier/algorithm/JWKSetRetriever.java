package no.maddin.solid.myapp.tokenverifier.algorithm;

import com.nimbusds.jose.jwk.JWKSet;
import no.maddin.solid.myapp.tokenverifier.cache.IssuerKeySetCache;
import no.maddin.solid.myapp.tokenverifier.type.SolidTokenVerificationException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.ParseException;

/**
 * Retrieves JSON Web Key Sets from OIDC issuer endpoints
 */
public class JWKSetRetriever {
    private final IssuerKeySetCache cache;
    private final HttpClient httpClient;

    public JWKSetRetriever(IssuerKeySetCache cache) {
        this.cache = cache;
        this.httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .build();
    }

    /**
     * Retrieve JWK set for an issuer
     *
     * @param issuer Issuer URI
     * @return JWKSet for the issuer
     * @throws SolidTokenVerificationException if retrieval fails
     */
    public JWKSet retrieveJWKSet(String issuer) throws SolidTokenVerificationException {
        // Check cache first
        JWKSet cached = cache.get(issuer);
        if (cached != null) {
            return cached;
        }

        // Fetch from issuer's JWKS endpoint
        JWKSet jwkSet = fetchJWKSet(issuer);

        // Cache the result
        cache.put(issuer, jwkSet);

        return jwkSet;
    }

    /**
     * Fetch JWK set from issuer's well-known endpoint
     */
    private JWKSet fetchJWKSet(String issuer) throws SolidTokenVerificationException {
        try {
            // Construct JWKS URI
            String jwksUri = issuer.endsWith("/")
                ? issuer + ".well-known/openid-configuration"
                : issuer + "/.well-known/openid-configuration";

            // First, get the OpenID configuration to find the jwks_uri
            HttpRequest configRequest = HttpRequest.newBuilder()
                .uri(URI.create(jwksUri))
                .header("Accept", "application/json")
                .GET()
                .build();

            HttpResponse<String> configResponse = httpClient.send(
                configRequest,
                HttpResponse.BodyHandlers.ofString()
            );

            if (configResponse.statusCode() != 200) {
                throw new SolidTokenVerificationException(
                    "Failed to fetch OpenID configuration: HTTP " + configResponse.statusCode()
                );
            }

            // Parse the configuration to get jwks_uri
            String jwksEndpoint = extractJwksUri(configResponse.body());

            // Fetch the actual JWK set
            HttpRequest jwksRequest = HttpRequest.newBuilder()
                .uri(URI.create(jwksEndpoint))
                .header("Accept", "application/json")
                .GET()
                .build();

            HttpResponse<String> jwksResponse = httpClient.send(
                jwksRequest,
                HttpResponse.BodyHandlers.ofString()
            );

            if (jwksResponse.statusCode() != 200) {
                throw new SolidTokenVerificationException(
                    "Failed to fetch JWKS: HTTP " + jwksResponse.statusCode()
                );
            }

            // Parse JWK set
            return JWKSet.parse(jwksResponse.body());

        } catch (IOException | InterruptedException e) {
            throw new SolidTokenVerificationException("Failed to retrieve JWK set", e);
        } catch (ParseException e) {
            throw new SolidTokenVerificationException("Failed to parse JWK set", e);
        }
    }

    /**
     * Extract jwks_uri from OpenID configuration JSON
     */
    private String extractJwksUri(String configJson) throws SolidTokenVerificationException {
        // Simple JSON parsing to extract jwks_uri
        // In production, use a proper JSON library
        int jwksUriIndex = configJson.indexOf("\"jwks_uri\"");
        if (jwksUriIndex == -1) {
            throw new SolidTokenVerificationException("jwks_uri not found in OpenID configuration");
        }

        int colonIndex = configJson.indexOf(":", jwksUriIndex);
        int startQuote = configJson.indexOf("\"", colonIndex);
        int endQuote = configJson.indexOf("\"", startQuote + 1);

        if (startQuote == -1 || endQuote == -1) {
            throw new SolidTokenVerificationException("Failed to parse jwks_uri from configuration");
        }

        return configJson.substring(startQuote + 1, endQuote);
    }
}
