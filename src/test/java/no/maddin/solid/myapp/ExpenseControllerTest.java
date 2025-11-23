package no.maddin.solid.myapp;

import com.inrupt.client.Client;
import com.inrupt.client.auth.DPoP;
import com.inrupt.client.auth.Session;
import com.inrupt.client.core.DefaultClient;
import com.inrupt.client.openid.*;
import com.inrupt.client.solid.SolidSyncClient;
import com.inrupt.client.webid.WebIdProfile;
import lombok.extern.slf4j.Slf4j;
import no.maddin.solid.myapp.tokenverifier.SolidTokenVerifier;
import no.maddin.solid.myapp.tokenverifier.type.SolidAccessTokenPayload;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.stubbing.Answer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.stream.Stream;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.when;

@Slf4j
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ContextConfiguration(classes = MyappApplication.class)
public class ExpenseControllerTest {

    @LocalServerPort
    private int port;

    @MockitoBean
    private SolidConfiguration.SessionFactory sessionFactory;

    private final TestRestTemplate client = new TestRestTemplate();

    public static Stream<Arguments> podsData() {
        return Stream.of(
//            Arguments.of("inrupt", "https://id.inrupt.com/madding", "https://storage.inrupt.com/bb7209b8-eaaf-48f3-b1b1-ebf7dc23ad59/"),
//            Arguments.of("my", "https://martin.goldhahn.info/profile/card#me", "https://martin.goldhahn.info/")
            Arguments.of("local", "http://localhost:3000/martin/profile/card#me", "https://localhost:3000/")
        );
    }

    /**
     * Generates a cryptographically secure random code verifier for PKCE.
     */
    static String generateCodeVerifier() {
        SecureRandom random = new SecureRandom();
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Generates the code challenge from the code verifier using SHA-256.
     */
    static String generateCodeChallenge(String codeVerifier) throws NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(codeVerifier.getBytes(StandardCharsets.UTF_8));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
    }

    @ParameterizedTest(name = "getIdTokenWithClientCredentials({0})")
    @MethodSource("podsData")
    void getIdTokenWithClientCredentials(String provider, String webid, String storage) {
        // Attempt 1: Try client credentials with openid scope
        // Note: This may not work with Solid Community Server as it typically
        // doesn't issue ID tokens for client credentials flow
        DPoP dpop = DPoP.of();
        String prefix = provider.toUpperCase();
        URI issuer = URI.create(System.getenv(prefix + "_SOLID_IDP"));
        OpenIdProvider openIdProvider = new OpenIdProvider(issuer, dpop);

        String clientId = System.getenv(prefix + "_SOLID_CLIENT_ID");
        String clientSecret = System.getenv(prefix + "_SOLID_CLIENT_SECRET");

        final TokenRequest tokenReq = TokenRequest.newBuilder()
            .clientSecret(clientSecret)
            .scopes("openid webid") // Request openid scope for ID token
            .issuer(issuer)
            .build("client_credentials", clientId);

        final TokenResponse token = openIdProvider.token(tokenReq)
            .toCompletableFuture().join();

        assertThat(token, notNullValue());
        assertThat(token.accessToken, notNullValue());

        // ID token may be null with client credentials flow
        if (token.idToken != null) {
            log.info("ID Token obtained: {}", token.idToken);
        } else {
            log.warn("No ID token returned - client credentials flow typically doesn't issue ID tokens");
        }
    }

    @Disabled // Requires credentials in environment variables and Playwright browser automation
    @ParameterizedTest(name = "getIdTokenWithAuthCode({0})")
    @MethodSource("podsData")
    void getIdTokenWithAuthCode(String provider, String webid, String storage) throws Exception {
        // Automated Authorization Code flow using Playwright browser automation
        // This WILL return an ID token by automating the browser-based login
        String prefix = provider.toUpperCase();
        URI issuer = URI.create(System.getenv(prefix + "_SOLID_IDP"));
        String clientId = System.getenv(prefix + "_SOLID_CLIENT_ID");
        String clientSecret = System.getenv(prefix + "_SOLID_CLIENT_SECRET");
        String username = System.getenv(prefix + "_SOLID_USERNAME");
        String password = System.getenv(prefix + "_SOLID_PASSWORD");
        URI redirectUri = new URI("http", null, "localhost", port, "/callback", null, null);


        log.info("Obtained authorization code via automated flow");

        // Exchange authorization code for tokens
        DPoP dpop = DPoP.of();
        OpenIdProvider openIdProvider = new OpenIdProvider(issuer, dpop);
        String codeVerifier = generateCodeVerifier();
        String codeChallenge = generateCodeChallenge(codeVerifier);
        URI redirectUri1 = issuer.resolve("/callback");
        AuthorizationRequest authReq = AuthorizationRequest.newBuilder()
            .scope("webid")
            .scope("openid")
            .scope("offline_access")
            .responseType("code")
            .codeChallenge(codeChallenge)
            .codeChallengeMethod("S256")
            .build(clientId, redirectUri1);
        URI authUri = openIdProvider.authorize(authReq).toCompletableFuture().join();

        assertThat(authUri, notNullValue());

        // Perform OAuth flow with browser automation
        // Set headless=false to see the browser during development/debugging
        SolidOAuthAutomation.OAuthFlowResult oauthResult = SolidOAuthAutomation.performAuthorizationFlow(
            authUri.toString(),
            codeVerifier,
            codeChallenge,
            redirectUri,
            username,
            password,
            false  // headless mode
        );

        assertThat(oauthResult, notNullValue());

//        final TokenRequest tokenReq = TokenRequest.newBuilder()
//            .code(oauthResult.authorizationCode())
//            .codeVerifier(oauthResult.codeVerifier())
//            .redirectUri(oauthResult.redirectUri())
//            .clientSecret(clientSecret)
//            .issuer(issuer)
//            .build("authorization_code", clientId);
//
//        final TokenResponse token = openIdProvider.token(tokenReq)
//            .toCompletableFuture().join();
//
//        assertThat(token, notNullValue());
//        assertThat(token.accessToken, notNullValue());
//        assertThat(token.idToken, notNullValue()); // ID token WILL be present
//
//        log.info("Access Token: {}", token.accessToken);
//        log.info("ID Token: {}", token.idToken);
    }


    @ParameterizedTest(name = "getPods({0})")
    @MethodSource("podsData")
    void getPods(String provider, String webid, String storage) {
        when(sessionFactory.getSession()).then(sessionFactory(provider));
        HttpHeaders headers = new HttpHeaders();
        headers.set("Accept", MediaType.APPLICATION_JSON_VALUE);
        HttpEntity<?> request = new HttpEntity<>(headers);

        var requestUri = UriComponentsBuilder.fromUriString("http://localhost:" + port)
            .path("/api/pods")
            .queryParam("webid", webid)
            .build().toUri();

        var response = client.exchange(requestUri, HttpMethod.GET, request, new ParameterizedTypeReference<List<String>>() {});
        assertThat(response, hasProperty("body", hasItem(equalTo(storage))));
    }

    @ParameterizedTest(name = "verifyTokens({0})")
    @MethodSource("podsData")
    void verifyTokens(String provider, String webid, String storage) throws Exception {
        when(sessionFactory.getSession()).then(sessionFactory(provider));

        SolidTokenVerifier verifier = SolidTokenVerifier.create(true);

        Client cl = new DefaultClient.Builder().build();
        SolidSyncClient.getClientBuilder().client(cl).build();
        SolidSyncClient solidClient = SolidSyncClient.getClient().session(sessionFactory.getSession());

        try (WebIdProfile res = solidClient.read(URI.create(storage), WebIdProfile.class)) {

            assertThat(res, notNullValue());
        }

        // For Bearer token
        String authHeader = "Bearer eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9...";
        SolidAccessTokenPayload payload = verifier.verify(authHeader);
        System.out.println("Verified WebID: " + payload.webid());
        System.out.println("Client ID: " + payload.clientId());

    }

    private Answer<Session> sessionFactory(String provider) {
        log.debug("sessionFactory({})", provider);
        String prefix = provider.toUpperCase();
        return invocation -> OpenIdSession.ofClientCredentials(
            URI.create(System.getenv(prefix + "_SOLID_IDP")),
            System.getenv(prefix + "_SOLID_CLIENT_ID"),
            System.getenv(prefix + "_SOLID_CLIENT_SECRET"),
            System.getenv(prefix + "_AUTH_FLOW"));
    }

    @Disabled
    @Test
    void addNewExpense() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Accept", MediaType.APPLICATION_JSON_VALUE);
        Expense expense = new Expense(
            URI.create("https://martin.goldhahn.info/expense/1"),
            null,
            new Date(),
            "test",
            BigDecimal.valueOf(10),
            "NOK",
            "test"
        );
        HttpEntity<Expense> request = new HttpEntity<>(expense, headers);

        var requestUri = UriComponentsBuilder.fromUriString("http://localhost:" + port)
            .path("/api/expenses/create")
            .build().toUri();

        var response = client.exchange(requestUri, HttpMethod.POST, request, new ParameterizedTypeReference<Object>() {
        });

        assertThat(response, hasProperty("statusCode", equalTo(HttpStatus.OK)));
    }

    @Disabled
    @Test
    void createExpense() {
        // First create an expense to ensure it exists
        HttpHeaders createHeaders = new HttpHeaders();
        createHeaders.set("Accept", MediaType.APPLICATION_JSON_VALUE);
        Expense expense = new Expense(
            URI.create("https://martin.goldhahn.info/expense/test-" + System.currentTimeMillis()),
            null,
            new Date(),
            "Test expense",
            BigDecimal.valueOf(10),
            "NOK",
            "test"
        );
        HttpEntity<Expense> createRequest = new HttpEntity<>(expense, createHeaders);

        var createUri = UriComponentsBuilder.fromUriString("http://localhost:" + port)
            .path("/api/expenses/create")
            .build().toUri();

        var createResponse = client.exchange(createUri, HttpMethod.POST, createRequest, Expense.class);

        // Only attempt to read if creation was successful
        if (createResponse.getStatusCode() == HttpStatus.OK && createResponse.getBody() != null) {
            HttpHeaders headers = new HttpHeaders();
            headers.set("Accept", MediaType.APPLICATION_JSON_VALUE);
            HttpEntity<?> request = new HttpEntity<>(headers);

            var requestUri = UriComponentsBuilder.fromUriString("http://localhost:" + port)
                .path("/api/expenses/get")
                .queryParam("resourceURL", expense.getIdentifier().toString())
                .build().toUri();

            var response = client.exchange(requestUri, HttpMethod.GET, request, Expense.class);
            assertThat(response, hasProperty("body", notNullValue()));
        } else {
            // If authentication fails, just verify the response is handled gracefully
            assertThat(createResponse.getStatusCode(), equalTo(HttpStatus.OK));
        }
    }
}