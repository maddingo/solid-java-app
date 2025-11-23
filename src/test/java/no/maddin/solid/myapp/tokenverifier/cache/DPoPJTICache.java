package no.maddin.solid.myapp.tokenverifier.cache;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cache for DPoP JWT identifiers to prevent replay attacks
 * Stores JTI values with their timestamps and removes expired entries
 */
public class DPoPJTICache {
    private final Map<String, Long> cache;
    private final int maxAgeSeconds;

    /**
     * Create a new DPoP JTI cache
     *
     * @param maxAgeSeconds Maximum age of cached JTI values in seconds
     */
    public DPoPJTICache(int maxAgeSeconds) {
        this.cache = new ConcurrentHashMap<>();
        this.maxAgeSeconds = maxAgeSeconds;
    }

    /**
     * Create a new DPoP JTI cache with default 60-second expiration
     */
    public DPoPJTICache() {
        this(60);
    }

    /**
     * Check if a JTI has been seen before (replay attack detection)
     *
     * @param jti JWT identifier
     * @return true if JTI was already seen, false otherwise
     */
    public boolean hasSeen(String jti) {
        cleanExpired();

        Long timestamp = cache.get(jti);
        if (timestamp != null) {
            long age = Instant.now().getEpochSecond() - timestamp;
            if (age <= maxAgeSeconds) {
                return true;
            } else {
                cache.remove(jti);
            }
        }

        // Record this JTI
        cache.put(jti, Instant.now().getEpochSecond());
        return false;
    }

    /**
     * Clean expired entries from cache
     */
    private void cleanExpired() {
        long now = Instant.now().getEpochSecond();
        cache.entrySet().removeIf(entry -> (now - entry.getValue()) > maxAgeSeconds);
    }

    /**
     * Clear all cached JTI values
     */
    public void clear() {
        cache.clear();
    }

    /**
     * Get cache size
     */
    public int size() {
        cleanExpired();
        return cache.size();
    }
}
