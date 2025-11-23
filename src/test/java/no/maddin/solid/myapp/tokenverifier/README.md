# Solid OIDC Access Token Verifier - Java Implementation

A Java port of the [CommunitySolidServer/access-token-verifier](https://github.com/CommunitySolidServer/access-token-verifier) TypeScript library.

## Overview

This library validates Solid OIDC (OpenID Connect) access tokens by verifying their `webid` claim, thereby confirming WebID ownership. The implementation follows the Solid OIDC specification to enable secure token verification in Solid protocol implementations.

## Features

- **DPoP Bound Access Tokens** - Demonstration of Proof-of-Possession token verification
- **Bearer Access Tokens** - Standard OAuth2 style token verification
- **Multi-level Caching** - Performance optimization through caching of:
  - WebID Identity Providers
  - Identity Provider JSON Web Key Sets (JWKS)
  - DPoP token identifiers for replay attack mitigation

## Architecture

### Package Structure

```
no.maddin.solid.myapp.tokenverifier/
├── type/                          # Data classes and types
│   ├── SolidAccessTokenPayload.java
│   ├── DPoPTokenPayload.java
│   ├── DPoPOptions.java
│   ├── RequestMethod.java
│   ├── SolidAuthenticationScheme.java
│   └── SolidTokenVerificationException.java
├── cache/                         # Caching implementations
│   ├── LRUCache.java
│   ├── DPoPJTICache.java
│   ├── IssuerKeySetCache.java
│   └── WebIDIssuersCache.java
├── algorithm/                     # Verification algorithms
│   ├── TokenParser.java
│   ├── WebIDIssuerRetriever.java
│   ├── JWKSetRetriever.java
│   ├── DPoPVerifier.java
│   └── AccessTokenVerifier.java
└── SolidTokenVerifier.java       # Main entry point
```

### Core Components

#### SolidTokenVerifier
Main entry point class that coordinates the verification process. Provides simple API for token verification with support for both Bearer and DPoP-bound tokens.

#### AccessTokenVerifier
Core verification logic that:
1. Parses and validates JWT structure
2. Extracts and validates token payload
3. Verifies issuer is trusted for the WebID
4. Validates JWT signature using issuer's JWKS
5. Performs DPoP binding verification if applicable

#### DPoPVerifier
Handles DPoP proof token verification:
- Validates DPoP JWT signature using embedded JWK
- Verifies token age (max 60 seconds)
- Confirms JWK thumbprint matches access token cnf claim
- Validates HTTP method and URI
- Detects replay attacks using JTI cache
- Optionally verifies access token hash

#### WebIDIssuerRetriever
Fetches and parses WebID profiles to extract trusted OIDC issuers:
- Fetches WebID profile over HTTPS
- Parses RDF (Turtle, JSON-LD, RDF/XML, N3)
- Extracts `solid:oidcIssuer` predicates
- Caches results for performance

#### JWKSetRetriever
Retrieves JSON Web Key Sets from OIDC issuer endpoints:
- Fetches OpenID configuration from well-known endpoint
- Retrieves JWKS from issuer's jwks_uri
- Caches key sets for performance

### Cache Implementations

#### DPoPJTICache
Thread-safe cache for DPoP JWT identifiers to prevent replay attacks. Automatically expires entries after 60 seconds.

#### IssuerKeySetCache
LRU cache for issuer JWK sets (default: 100 entries). Thread-safe implementation.

#### WebIDIssuersCache
LRU cache for WebID trusted issuers (default: 100 entries). Thread-safe implementation.

## Dependencies

### Required Dependencies

```xml
<!-- Nimbus JOSE+JWT for JWT verification -->
<dependency>
    <groupId>com.nimbusds</groupId>
    <artifactId>nimbus-jose-jwt</artifactId>
    <version>9.37.3</version>
</dependency>

<!-- Apache Jena for RDF parsing -->
<dependency>
    <groupId>org.apache.jena</groupId>
    <artifactId>jena-core</artifactId>
    <version>5.0.0</version>
</dependency>
```

### Java Version
- **Java 21** (uses Java Records for immutable data types)

## Usage

### Basic Usage - Bearer Token

```java
import no.maddin.solid.myapp.tokenverifier.SolidTokenVerifier;
import no.maddin.solid.myapp.tokenverifier.type.SolidAccessTokenPayload;
import no.maddin.solid.myapp.tokenverifier.type.SolidTokenVerificationException;

// Create verifier instance
SolidTokenVerifier verifier = SolidTokenVerifier.create();

try {
    // Verify Bearer token
    String authHeader = "Bearer eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9...";
    SolidAccessTokenPayload payload = verifier.verify(authHeader);

    System.out.println("Verified WebID: " + payload.webid());
    System.out.println("Client ID: " + payload.clientId());
    System.out.println("Issuer: " + payload.iss());

} catch (SolidTokenVerificationException e) {
    System.err.println("Token verification failed: " + e.getMessage());
}
```

### DPoP-Bound Token

```java
import no.maddin.solid.myapp.tokenverifier.type.DPoPOptions;
import no.maddin.solid.myapp.tokenverifier.type.RequestMethod;

SolidTokenVerifier verifier = SolidTokenVerifier.create();

try {
    String authHeader = "DPoP eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9...";
    String dpopHeader = "eyJhbGciOiJFUzI1NiIsInR5cCI6ImRwb3Arand0In0...";

    DPoPOptions options = new DPoPOptions(
        dpopHeader,
        RequestMethod.GET,
        "https://storage.example/resource"
    );

    SolidAccessTokenPayload payload = verifier.verify(authHeader, options);

    System.out.println("Verified DPoP-bound WebID: " + payload.webid());
    System.out.println("Is DPoP-bound: " + payload.isDPoPBound());

} catch (SolidTokenVerificationException e) {
    System.err.println("DPoP verification failed: " + e.getMessage());
}
```

### Custom Cache Configuration

```java
import no.maddin.solid.myapp.tokenverifier.cache.*;

// Create custom caches
DPoPJTICache jtiCache = new DPoPJTICache(120); // 120 second expiration
IssuerKeySetCache keySetCache = new IssuerKeySetCache(50); // 50 entry limit
WebIDIssuersCache issuersCache = new WebIDIssuersCache(50); // 50 entry limit

// Create verifier with custom caches
SolidTokenVerifier verifier = new SolidTokenVerifier(
    jtiCache,
    keySetCache,
    issuersCache
);
```

## Verification Flow

The verification process follows these steps:

1. **Parse Authorization Header**
   - Extract authentication scheme (Bearer or DPoP)
   - Extract JWT token

2. **Parse and Validate JWT**
   - Split JWT into header, payload, signature
   - Decode and parse claims
   - Validate required claims (iss, webid, exp, iat, aud)

3. **Validate Security Requirements**
   - Ensure issuer and webid use HTTPS
   - Verify audience is "solid"
   - Check token expiration

4. **Verify Issuer Trust**
   - Fetch WebID profile (with caching)
   - Parse RDF to extract trusted issuers
   - Confirm token issuer is in trusted list

5. **Verify JWT Signature**
   - Fetch issuer's JWKS (with caching)
   - Find matching key by kid or algorithm
   - Verify signature using public key

6. **DPoP Verification (if applicable)**
   - Parse DPoP proof token
   - Verify DPoP signature using embedded JWK
   - Validate token age (max 60 seconds)
   - Verify JWK thumbprint matches access token
   - Confirm HTTP method and URI match
   - Check for replay attacks using JTI cache
   - Verify access token hash if present

## Error Handling

All verification errors throw `SolidTokenVerificationException` with descriptive messages:

```java
try {
    verifier.verify(authHeader);
} catch (SolidTokenVerificationException e) {
    // Handle specific error cases
    String message = e.getMessage();

    if (message.contains("expired")) {
        // Token expired
    } else if (message.contains("signature")) {
        // Signature verification failed
    } else if (message.contains("replay")) {
        // DPoP replay attack detected
    }
}
```

## Security Considerations

### HTTPS Enforcement
- All WebID and issuer URIs must use HTTPS
- HTTP URIs are rejected during validation

### Token Age Limits
- Access tokens: Maximum 24 hour age check
- DPoP tokens: Maximum 60 second age (for freshness)

### Replay Attack Protection
- DPoP JTI values are cached and checked for duplicates
- Cache automatically expires old entries

### Cryptographic Validation
- JWT signatures verified using issuer's public keys
- Only asymmetric algorithms supported (RSA, ECDSA)
- DPoP proof signatures verified using embedded JWK

## Testing

The implementation includes unit tests in `SolidTokenVerifierTest.java`:

```bash
# Run all tests
mvn test -Dtest=SolidTokenVerifierTest

# Run specific test
mvn test -Dtest=SolidTokenVerifierTest#testDPoPJTICache
```

## Comparison with TypeScript Implementation

This Java implementation closely follows the TypeScript original:

| Feature | TypeScript | Java |
|---------|-----------|------|
| Language | TypeScript | Java 21 |
| Data Types | Interfaces | Records |
| JWT Library | jose | Nimbus JOSE+JWT |
| RDF Library | n3 | Apache Jena |
| HTTP Client | node-fetch | java.net.http.HttpClient |
| Caching | lru-cache | Custom LRUCache |
| Testing | Jest | JUnit 5 |

### API Differences

**TypeScript:**
```typescript
const verifier = createSolidTokenVerifier();
const { webid, client_id } = await verifier(authHeader, dpopOptions);
```

**Java:**
```java
SolidTokenVerifier verifier = SolidTokenVerifier.create();
SolidAccessTokenPayload payload = verifier.verify(authHeader, dpopOptions);
String webid = payload.webid();
String clientId = payload.clientId();
```

## Future Enhancements

Planned improvements to match the TypeScript roadmap:

- [ ] Enhanced input validation and type guards
- [ ] Optimized default caching strategies
- [ ] Additional RDF format support
- [ ] Configurable token age limits
- [ ] Metrics and monitoring hooks
- [ ] Integration with Spring Security

## License

This implementation follows the license of the original CommunitySolidServer project.

## References

- [Original TypeScript Implementation](https://github.com/CommunitySolidServer/access-token-verifier)
- [Solid OIDC Specification](https://solid.github.io/solid-oidc/)
- [DPoP Specification](https://datatracker.ietf.org/doc/html/rfc9449)
- [Nimbus JOSE+JWT Documentation](https://connect2id.com/products/nimbus-jose-jwt)
- [Apache Jena Documentation](https://jena.apache.org/)
