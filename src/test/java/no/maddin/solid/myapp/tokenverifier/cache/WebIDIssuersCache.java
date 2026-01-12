package no.maddin.solid.myapp.tokenverifier.cache;

import java.util.List;

/**
 * Cache for WebID trusted OIDC issuers
 * Caches the list of trusted issuers for each WebID
 */
public class WebIDIssuersCache {
    private final LRUCache<String, List<String>> cache;

    /**
     * Create a new WebID issuers cache
     *
     * @param maxSize Maximum number of WebIDs to cache
     */
    public WebIDIssuersCache(int maxSize) {
        this.cache = new LRUCache<>(maxSize);
    }

    /**
     * Create a new WebID issuers cache with default size of 100
     */
    public WebIDIssuersCache() {
        this(100);
    }

    /**
     * Get cached issuers for a WebID
     *
     * @param webid WebID URI
     * @return List of trusted issuer URIs or null if not cached
     */
    public synchronized List<String> get(String webid) {
        return cache.get(webid);
    }

    /**
     * Cache issuers for a WebID
     *
     * @param webid WebID URI
     * @param issuers List of trusted issuer URIs
     */
    public synchronized void put(String webid, List<String> issuers) {
        cache.put(webid, issuers);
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
