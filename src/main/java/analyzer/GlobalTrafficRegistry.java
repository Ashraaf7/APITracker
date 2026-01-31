package analyzer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;

public class GlobalTrafficRegistry {

    // Added Logger for debugging/tracking
    private static final Logger log = LoggerFactory.getLogger(GlobalTrafficRegistry.class);

    // The central database of all API calls
    private static final ConcurrentHashMap<String, ApiUsageStats> REGISTRY = new ConcurrentHashMap<>();

    public static void record(String method, String rawUrl, String pageUrl, String pageTitle, int statusCode, long durationMs, String errorBody) {
        // 1. Normalize URL (e.g., /users/123 -> /users/{id})
        // Ensure you have the UrlNormalizer class, otherwise use rawUrl
        String normalizedUrl = UrlNormalizer.normalize(rawUrl);

        ApiSignature signature = new ApiSignature(method, normalizedUrl);

        // 2. Thread-Safe Update
        REGISTRY.compute(signature.toString(), (k, stats) -> {
            if (stats == null) {
                // Feature 4 Support: Log when a NEW unique API is found
                log.info("🆕 Discovery: {} {}", method, normalizedUrl);
                stats = new ApiUsageStats(signature);
            }

            // Pass data to Stats for SLA/Duplicate/Error processing
            stats.recordUsage(pageUrl, pageTitle, statusCode, durationMs, errorBody);

            // Debug Log for every call (visible only if debug enabled)
            log.debug("📊 Recorded: {} {} ({}ms)", method, normalizedUrl, durationMs);

            return stats;
        });
    }

    public static ConcurrentHashMap<String, ApiUsageStats> getRegistry() {
        return REGISTRY;
    }

    // Optional: Helper to clear data between tests if needed
    public static void clear() {
        REGISTRY.clear();
        log.info("🧹 Registry cleared");
    }
}