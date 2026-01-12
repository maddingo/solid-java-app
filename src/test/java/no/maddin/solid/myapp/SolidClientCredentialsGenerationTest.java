package no.maddin.solid.myapp;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.inrupt.client.auth.DPoP;
import com.inrupt.client.openid.OpenIdProvider;
import com.inrupt.client.openid.TokenRequest;
import com.inrupt.client.openid.TokenResponse;
import lombok.extern.slf4j.Slf4j;
import no.maddin.solid.myapp.tokenverifier.SolidTokenVerifier;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.util.Base64;
import java.util.Map;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Java implementation of the solid-login.js script.
 * This test automates the process of generating Solid client credentials
 * by interacting with the Solid Community Server's account API.
 *
 * See: https://communitysolidserver.github.io/CommunitySolidServer/latest/usage/client-credentials/
 */
@Slf4j
public class SolidClientCredentialsGenerationTest {

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Record for account API controls response
     */
    record AccountControls(
        @JsonProperty("controls") Map<String, Object> controls
    ) {}

    /**
     * Record for login response
     */
    record LoginResponse(
        @JsonProperty("authorization") String authorization
    ) {}

    /**
     * Record for client credentials request
     */
    record ClientCredentialsRequest(
        @JsonProperty("name") String name,
        @JsonProperty("webId") String webId
    ) {}

    /**
     * Record for client credentials response
     */
    record ClientCredentialsResponse(
        @JsonProperty("id") String id,
        @JsonProperty("secret") String secret,
        @JsonProperty("resource") String resource
    ) {}

    @Test
    void generateSolidClientCredentials() throws Exception {
        // Read credentials from environment variables
        String email = System.getenv("LOCAL_SOLID_USERNAME");
        String password = System.getenv("LOCAL_SOLID_PASSWORD");
        String solidServerUrl = System.getenv().getOrDefault("LOCAL_SOLID_SERVER", "http://localhost:3000");
        String webId = System.getenv().getOrDefault("LOCAL_SOLID_WEBID", "http://localhost:3000/martin/profile/card#me");

        if (email == null || password == null) {
            throw new IllegalStateException("LOCAL_SOLID_USERNAME and LOCAL_SOLID_PASSWORD environment variables must be set");
        }

        log.info("Starting Solid client credentials generation for webId: {}", webId);

        // Step 1: Request the account API controls to find where we can log in
        log.debug("Step 1: Fetching account API controls...");
        String accountUrl = solidServerUrl + "/.account/";
        ResponseEntity<String> accountResponse = restTemplate.getForEntity(accountUrl, String.class);
        Map<String, Object> accountData = objectMapper.readValue(accountResponse.getBody(), Map.class);
        Map<String, Object> controls = (Map<String, Object>) accountData.get("controls");
        Map<String, Object> passwordControl = (Map<String, Object>) controls.get("password");
        String loginUrl = (String) passwordControl.get("login");
        log.debug("Login URL: {}", loginUrl);

        // Step 2: Log in to the account API
        log.debug("Step 2: Logging in with credentials...");
        HttpHeaders loginHeaders = new HttpHeaders();
        loginHeaders.setContentType(MediaType.APPLICATION_JSON);
        Map<String, String> loginBody = Map.of(
            "email", email,
            "password", password
        );
        HttpEntity<Map<String, String>> loginRequest = new HttpEntity<>(loginBody, loginHeaders);
        ResponseEntity<String> loginResponse = restTemplate.postForEntity(loginUrl, loginRequest, String.class);
        Map<String, Object> loginData = objectMapper.readValue(loginResponse.getBody(), Map.class);
        String authorization = (String) loginData.get("authorization");
        log.debug("Authorization token obtained");

        // Step 3: Request updated controls with authorization
        log.debug("Step 3: Fetching authenticated account controls...");
        HttpHeaders authHeaders = new HttpHeaders();
        authHeaders.set("Authorization", "CSS-Account-Token " + authorization);
        HttpEntity<Void> authRequest = new HttpEntity<>(authHeaders);
        ResponseEntity<String> authResponse = restTemplate.exchange(accountUrl, HttpMethod.GET, authRequest, String.class);
        Map<String, Object> authAccountData = objectMapper.readValue(authResponse.getBody(), Map.class);
        Map<String, Object> authControls = (Map<String, Object>) authAccountData.get("controls");
        Map<String, Object> accountControl = (Map<String, Object>) authControls.get("account");
        String clientCredentialsUrl = (String) accountControl.get("clientCredentials");
        log.debug("Client credentials URL: {}", clientCredentialsUrl);

        // Step 4: Generate client credentials
        log.debug("Step 4: Generating client credentials...");
        HttpHeaders credHeaders = new HttpHeaders();
        credHeaders.set("Authorization", "CSS-Account-Token " + authorization);
        credHeaders.setContentType(MediaType.APPLICATION_JSON);
        Map<String, String> credBody = Map.of(
            "name", "my-token",
            "webId", webId
        );
        HttpEntity<Map<String, String>> credRequest = new HttpEntity<>(credBody, credHeaders);
        ResponseEntity<String> credResponse = restTemplate.postForEntity(clientCredentialsUrl, credRequest, String.class);
        Map<String, Object> credData = objectMapper.readValue(credResponse.getBody(), Map.class);

        String clientId = (String) credData.get("id");
        String clientSecret = (String) credData.get("secret");
        String resource = (String) credData.get("resource");

        log.info("Client credentials generated successfully:");
        log.info("  Client ID: {}", clientId);
        log.info("  Client Secret: {}", clientSecret);
        log.info("  Resource: {}", resource);
        log.info("IMPORTANT: Store the secret somewhere safe - it cannot be retrieved again!");

        assertThat(clientId, notNullValue());
        assertThat(clientSecret, notNullValue());

        // Step 5: Exchange client credentials for access token using Inrupt SDK
        log.debug("Step 5: Exchanging credentials for access token using Inrupt SDK...");
        DPoP dpop = DPoP.of();
        URI issuer = URI.create(solidServerUrl + "/");
        OpenIdProvider openIdProvider = new OpenIdProvider(issuer, dpop);

        TokenRequest tokenReq = TokenRequest.newBuilder()
            .clientSecret(clientSecret)
            .authMethod("client_secret_basic")
            .scopes("webid offline_access openid")
            .issuer(issuer)
            .build("client_credentials", clientId);

        TokenResponse token = openIdProvider.token(tokenReq)
            .toCompletableFuture().join();

        assertThat(token, notNullValue());
        assertThat(token.accessToken, notNullValue());

        SolidTokenVerifier verifier = SolidTokenVerifier.create(true);
        verifier.verify("DPoP " + token.accessToken);

        log.info("Access token obtained successfully!");
        log.info("  Access Token: {}", token.accessToken);

        if (token.idToken != null) {
            log.info("  ID Token: {}", token.idToken);
        }

        // Save credentials for future use
        log.info("\nTo use these credentials in your application, set these environment variables:");
        log.info("export LOCAL_SOLID_CLIENT_ID=\"{}\"", clientId);
        log.info("export LOCAL_SOLID_CLIENT_SECRET=\"{}\"", clientSecret);
        log.info("export LOCAL_SOLID_IDP=\"{}\"", issuer);
    }
}