package analyzer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class ApiUsageStats {
    private final ApiSignature signature;
    private final Set<String> impactedPages = new ConcurrentSkipListSet<>();
    private final Map<String, String> pageTitles = new ConcurrentHashMap<>();
    private final AtomicInteger callFrequency = new AtomicInteger(0);
    private final Map<Integer, Integer> statusCodes = new ConcurrentHashMap<>();

    // PERF METRICS
    private final AtomicLong totalResponseTime = new AtomicLong(0);
    private final AtomicLong minResponseTime = new AtomicLong(Long.MAX_VALUE);
    private final AtomicLong maxResponseTime = new AtomicLong(0);

    // NEW: SLA & HEALTH METRICS
    private final AtomicInteger duplicateCalls = new AtomicInteger(0);
    private final AtomicInteger slaWarnings = new AtomicInteger(0); // > 300ms (configurable)
    private final AtomicInteger slaFailures = new AtomicInteger(0); // > 1000ms
    private final AtomicLong lastCallTimestamp = new AtomicLong(0);

    // ERROR CAPTURE
    private final List<String> errorSamples = new ArrayList<>();

    public ApiUsageStats(ApiSignature signature) {
        this.signature = signature;
    }

    public void recordUsage(String pageUrl, String pageTitle, int statusCode, long responseTimeMs, String errorBody) {
        long now = System.currentTimeMillis();

        // 1. UPDATE BASICS
        if (pageUrl != null && !pageUrl.isEmpty()) {
            impactedPages.add(pageUrl);
            pageTitles.merge(pageUrl, pageTitle, (old, n) -> old.equals("Loading...") ? n : old);
        }
        callFrequency.incrementAndGet();
        statusCodes.merge(statusCode, 1, Integer::sum);

        // 2. PERF STATS
        totalResponseTime.addAndGet(responseTimeMs);
        updateMinMax(responseTimeMs);

        // 3. DUPLICATE/BURST DETECTION (Feature 1 & 4)
        // If the same API is called again within 300ms, mark it as redundant/burst
        long lastTime = lastCallTimestamp.getAndSet(now);
        if (lastTime > 0 && (now - lastTime) < 300) {
            duplicateCalls.incrementAndGet();
        }

        // 4. SLA MONITORING (Feature 3)
        // You can make these thresholds configurable via ConfigLoader if needed
        if (responseTimeMs > 1000) {
            slaFailures.incrementAndGet();
        } else if (responseTimeMs > 300) {
            slaWarnings.incrementAndGet();
        }

        // 5. ERROR BODY CAPTURE (Feature 2)
        if (statusCode >= 400 && errorBody != null && errorSamples.size() < 5) {
            // Truncate huge bodies to prevent memory overflow
            String safeBody = errorBody.length() > 500 ? errorBody.substring(0, 500) + "... [Truncated]" : errorBody;
            errorSamples.add("Status " + statusCode + ": " + safeBody);
        }
    }

    private synchronized void updateMinMax(long time) {
        if (time < minResponseTime.get()) minResponseTime.set(time);
        if (time > maxResponseTime.get()) maxResponseTime.set(time);
    }

    public double getAvgResponseTime() {
        int count = callFrequency.get();
        return count == 0 ? 0 : (double) totalResponseTime.get() / count;
    }

    // Getters
    public ApiSignature getSignature() { return signature; }
    public Set<String> getImpactedPages() { return impactedPages; }
    public AtomicInteger getCallFrequency() { return callFrequency; }
    public Map<Integer, Integer> getStatusCodes() { return statusCodes; }
    public String getTitleForPage(String url) { return pageTitles.getOrDefault(url, "Unknown Page"); }
    public long getMinResponseTime() { return minResponseTime.get() == Long.MAX_VALUE ? 0 : minResponseTime.get(); }
    public long getMaxResponseTime() { return maxResponseTime.get(); }
    public List<String> getErrorSamples() { return errorSamples; }

    // NEW GETTERS
    public int getDuplicateCount() { return duplicateCalls.get(); }
    public int getSlaWarnings() { return slaWarnings.get(); }
    public int getSlaFailures() { return slaFailures.get(); }
}