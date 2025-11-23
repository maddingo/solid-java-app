package no.maddin.solid.myapp;

import com.microsoft.playwright.*;
import lombok.extern.slf4j.Slf4j;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Automates the OAuth authorization code flow using Playwright for browser automation.
 * This allows tests to programmatically perform the OAuth flow without manual intervention.
 */
@Slf4j
public class SolidOAuthAutomation {

    /**
     * Result of the OAuth authorization flow containing the authorization code and PKCE parameters.
     */
    public record OAuthFlowResult(
        String authorizationCode,
        String codeVerifier,
        String codeChallenge,
        URI redirectUri
    ) {}

    /**
     * Performs the OAuth authorization code flow with PKCE using browser automation.
     *
     * @param authUrl The authorization request url
     * @param codeVerifier The code verifier
     * @param codeChallenge The code challenge
     * @param redirectUri The redirect URI registered for the client
     * @param username The username for authentication
     * @param password The password for authentication
     * @param headless Whether to run browser in headless mode (false shows browser window for debugging)
     * @return OAuthFlowResult containing the authorization code and PKCE parameters
     * @throws Exception if the flow fails
     */
    public static OAuthFlowResult performAuthorizationFlow(
        String authUrl,
        String codeVerifier,
        String codeChallenge,
        URI redirectUri,
        String username,
        String password,
        boolean headless
    ) throws Exception {

        log.info("Starting OAuth flow with authorization URL: {}", authUrl);

        CompletableFuture<String> authCodeFuture = new CompletableFuture<>();

        try (Playwright playwright = Playwright.create()) {
            Browser browser = playwright.chromium().launch(new BrowserType.LaunchOptions()
                .setHeadless(headless)
                .setTimeout(30000));

            BrowserContext context = browser.newContext(new Browser.NewContextOptions()
                .setIgnoreHTTPSErrors(true)); // Useful for local Solid servers with self-signed certs

            Page page = context.newPage();

            // Listen for navigation to redirect URI to capture authorization code
            page.onFrameNavigated(frame -> {
                if (frame == page.mainFrame()) {
                    String url = frame.url();
                    if (url.startsWith(redirectUri.toString())) {
                        log.debug("Captured redirect: {}", url);
                        String code = extractCodeFromUrl(url);
                        if (code != null) {
                            authCodeFuture.complete(code);
                        }
                    }
                }
            });

            // Navigate to authorization URL
            page.navigate(authUrl);

            // Wait for login page to load and fill credentials
            // Note: These selectors are specific to Solid Community Server
            // You may need to adjust them based on your identity provider
            try {
                // Wait for either email/username field
                page.waitForSelector("input[name='email'], input[name='username'], input[type='email']",
                    new Page.WaitForSelectorOptions().setTimeout(5000));

                // Fill in credentials
                Locator emailField = page.locator("input[name='email'], input[name='username'], input[type='email']").first();
                emailField.fill(username);

                Locator passwordField = page.locator("input[name='password'], input[type='password']").first();
                passwordField.fill(password);

                // Click login button
                Locator loginButton = page.locator("button[type='submit'], input[type='submit'], button:has-text('Log in')").first();
                loginButton.click();

                log.info("Submitted login credentials");

                // Handle consent page if present
                try {
                    page.waitForSelector("button:has-text('Authorize'), button:has-text('Consent'), button:has-text('Allow')",
                        new Page.WaitForSelectorOptions().setTimeout(5000));

                    Locator consentButton = page.locator("button:has-text('Authorize'), button:has-text('Consent'), button:has-text('Allow')").first();
                    consentButton.click();

                    log.info("Submitted consent");
                } catch (TimeoutError e) {
                    log.debug("No consent page detected, continuing...");
                }

            } catch (TimeoutError e) {
                log.error("Could not find login form elements. Page content: {}", page.content());
                throw new RuntimeException("Failed to find login form", e);
            }

            // Wait for authorization code (with timeout)
            String authCode = authCodeFuture.get(15, TimeUnit.SECONDS);
            log.info("Successfully obtained authorization code");

            browser.close();

            return new OAuthFlowResult(authCode, codeVerifier, codeChallenge, redirectUri);

        } catch (Exception e) {
            log.error("OAuth flow automation failed", e);
            throw e;
        }
    }

    /**
     * Builds the OAuth authorization URL with PKCE parameters.
     */
    private static String buildAuthorizationUrl(URI issuerUri, String clientId, URI redirectUri, String codeChallenge) {
        // Remove trailing slash from issuer if present
        String issuer = issuerUri.toString().replaceAll("/$", "");

        String authEndpoint = issuer + "/authorize";

        return authEndpoint +
            "?response_type=code" +
            "&client_id=" + URLEncoder.encode(clientId, StandardCharsets.UTF_8) +
            "&redirect_uri=" + URLEncoder.encode(redirectUri.toString(), StandardCharsets.UTF_8) +
            "&scope=" + URLEncoder.encode("openid webid offline_access", StandardCharsets.UTF_8) +
            "&code_challenge=" + codeChallenge +
            "&code_challenge_method=S256";
    }

    /**
     * Extracts the authorization code from the redirect URL.
     */
    private static String extractCodeFromUrl(String url) {
        Pattern pattern = Pattern.compile("[?&]code=([^&]+)");
        Matcher matcher = pattern.matcher(url);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }
}