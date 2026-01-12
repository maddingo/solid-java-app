package no.maddin.solid.myapp.tokenverifier.cache;

import com.nimbusds.jose.jwk.JWKSet;

/**
 * Cache for Identity Provider JSON Web Key Sets
 * Caches JWKS retrieved from issuer endpoints for performance
 */
public class IssuerKeySetCache {
    private final LRUCache<String, JWKSet> cache;

    /**
     * Create a new issuer key set cache
     *
     * @param maxSize Maximum number of key sets to cache
     */
    public IssuerKeySetCache(int maxSize) {
        this.cache = new LRUCache<>(maxSize);
    }

    /**
     * Create a new issuer key set cache with default size of 100
     */
    public IssuerKeySetCache() {
        this(100);
    }

    /**
     * Get a cached JWK set for an issuer
     *
     * @param issuer Issuer URI
     * @return Cached JWKSet or null if not found
     */
    public synchronized JWKSet get(String issuer) {
        return cache.get(issuer);
    }

    /**
     * Cache a JWK set for an issuer
     *
     * @param issuer Issuer URI
     * @param jwkSet JWK set to cache
     */
    public synchronized void put(String issuer, JWKSet jwkSet) {
        cache.put(issuer, jwkSet);
    }

    /**
     * Clear the cache
     */
    public synchronized void clear() {
        cache.clear();
    }

    /**
     * Get cache size
     */
    public synchronized int size() {
        return cache.size();
    }
}
