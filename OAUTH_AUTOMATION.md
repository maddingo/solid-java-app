# OAuth Flow Automation and Client Credentials Generation

This document explains how the automated OAuth authorization code flow works for testing and how to generate Solid client credentials programmatically.

## Overview

The test `getIdTokenWithAuthCode` in `ExpenseControllerTest` now uses Playwright browser automation to programmatically perform the OAuth authorization code flow without manual intervention.

## How It Works

1. **Automatic Browser Installation**: When you run `mvn test` or `mvn process-test-classes`, Maven automatically downloads and installs Chromium browsers (via the exec-maven-plugin configured in pom.xml)

2. **OAuth Flow Automation**: The `SolidOAuthAutomation` helper class:
   - Generates PKCE code verifier and challenge
   - Opens authorization URL in a headless browser
   - Fills in credentials automatically
   - Handles consent (if required)
   - Captures the authorization code from the redirect
   - Returns all parameters needed for token exchange

3. **Token Exchange**: The test uses the captured authorization code to exchange for access and ID tokens

## Required Environment Variables

To run the automated OAuth test, set these environment variables:

```bash
export MY_SOLID_IDP="https://goldhahn.info"
export MY_SOLID_CLIENT_ID="your-client-id"
export MY_SOLID_CLIENT_SECRET="your-client-secret"
export MY_REDIRECT_URI="http://localhost:8080/callback"
export MY_USERNAME="your-username"
export MY_PASSWORD="your-password"
```

## Running the Test

1. **Enable the test** by removing the `@Disabled` annotation from `getIdTokenWithAuthCode` in `ExpenseControllerTest.java`

2. **Run the test**:
   ```bash
   mvn test -Dtest=ExpenseControllerTest#getIdTokenWithAuthCode
   ```

3. **Debug mode**: To see the browser during execution, change `headless` parameter to `false` in the test:
   ```java
   SolidOAuthAutomation.performAuthorizationFlow(
       issuer, clientId, redirectUri, username, password,
       false  // Set to false to see browser window
   );
   ```

## Customizing for Different Identity Providers

The `SolidOAuthAutomation` class uses CSS selectors to find login form elements. These selectors are designed for Solid Community Server but may need adjustment for other identity providers:

```java
// In SolidOAuthAutomation.java, modify these selectors:
page.waitForSelector("input[name='email'], input[name='username'], input[type='email']");
page.locator("input[name='password'], input[type='password']").first();
page.locator("button[type='submit'], input[type='submit']").first();
```

## Troubleshooting

**Browser not found**: Run `mvn process-test-classes` to install browsers

**Login form not found**: Check browser HTML (set headless=false) and update CSS selectors

**Timeout errors**: Increase timeout values in `SolidOAuthAutomation.java`

**SSL errors**: The automation ignores HTTPS errors for local development. Remove `setIgnoreHTTPSErrors(true)` for production use.

## Architecture

```
ExpenseControllerTest
    └─> SolidOAuthAutomation.performAuthorizationFlow()
            ├─> Generate PKCE parameters
            ├─> Launch Playwright browser (Chromium)
            ├─> Navigate to authorization URL
            ├─> Fill credentials
            ├─> Handle consent
            ├─> Capture authorization code
            └─> Return OAuthFlowResult
    └─> Exchange code for tokens via OpenIdProvider
```

## Benefits

- **No manual intervention**: Tests run completely automated
- **CI/CD compatible**: Can run in headless mode on build servers
- **Debugging support**: Switch to visible browser for troubleshooting
- **PKCE support**: Uses secure authorization code flow with PKCE

---

# Client Credentials Generation

This project includes two implementations for programmatically generating Solid client credentials:

1. **JavaScript version** (`src/test/js/solid-login.js`)
2. **Java version** (`src/test/java/.../SolidClientCredentialsGenerationTest.java`)

Both implementations follow the same flow as documented in the [Solid Community Server documentation](https://communitysolidserver.github.io/CommunitySolidServer/latest/usage/client-credentials/).

## JavaScript Version

### Prerequisites

```bash
cd src/test/js
npm install
```

### Running

```bash
cd src/test/js
LOCAL_SOLID_USERNAME=your-email@example.com LOCAL_SOLID_PASSWORD=your-password node solid-login.js
```

Or using npm script:

```bash
cd src/test/js
LOCAL_SOLID_USERNAME=your-email@example.com LOCAL_SOLID_PASSWORD=your-password npm run login
```

### How it works

The script:
1. Requests account API controls from `/.account/`
2. Logs in with email/password credentials
3. Requests authenticated account controls
4. Generates client credentials (ID and secret)
5. Uses DPoP to exchange credentials for an access token

## Java Version

### Running the JUnit Test

```bash
# Set required environment variables
export LOCAL_SOLID_USERNAME="your-email@example.com"
export LOCAL_SOLID_PASSWORD="your-password"
export LOCAL_SOLID_SERVER="http://localhost:3000"  # Optional, defaults to localhost:3000
export LOCAL_SOLID_WEBID="http://localhost:3000/your-username/profile/card#me"  # Optional

# Run the test
mvn test -Dtest=SolidClientCredentialsGenerationTest
```

### How it works

The test class `SolidClientCredentialsGenerationTest`:
1. Uses Spring's `RestTemplate` to interact with Solid server's account API
2. Logs in with username/password from environment variables
3. Generates client credentials via the account API
4. Uses Inrupt Java SDK (`OpenIdProvider` and `DPoP`) to exchange credentials for tokens
5. Outputs the generated credentials and instructions for setting environment variables

### Output

The test will output:
- Generated client ID and secret
- Access token (and ID token if available)
- Environment variable export commands for easy copy-paste

Example output:
```
Client credentials generated successfully:
  Client ID: <your-client-id>
  Client Secret: <your-client-secret>
  Resource: http://localhost:3000/.account/...
IMPORTANT: Store the secret somewhere safe - it cannot be retrieved again!

Access token obtained successfully!
  Access Token: eyJhbGc...

To use these credentials in your application, set these environment variables:
export LOCAL_SOLID_CLIENT_ID="<your-client-id>"
export LOCAL_SOLID_CLIENT_SECRET="<your-client-secret>"
export LOCAL_SOLID_IDP="http://localhost:3000/"
```

## Use Cases

Use these scripts to:
- **Bootstrap development**: Generate credentials for local Solid Community Server
- **Automated testing**: Create fresh credentials in CI/CD pipelines
- **Multi-pod testing**: Generate separate credentials for different test users
- **Token refresh**: Programmatically obtain new access tokens

## Security Notes

⚠️ **Important Security Considerations:**

1. **Never commit credentials** to version control
2. **Store client secrets securely** - they cannot be retrieved again after generation
3. **Use environment variables** for sensitive data
4. **Rotate credentials regularly** in production environments
5. **Delete unused credentials** via the account API resource URL

## Comparison

| Feature | JavaScript Version | Java Version |
|---------|-------------------|--------------|
| Language | Node.js (ES modules) | Java 21 (JUnit) |
| Dependencies | `@inrupt/solid-client-authn-core` | Inrupt Java SDK + Spring |
| HTTP Client | Native `fetch()` | Spring `RestTemplate` |
| DPoP | Inrupt SDK | Inrupt Java SDK |
| Use Case | Standalone script | Integrated test |
| Output | Console logging | JUnit assertions + logging |
