package analyzer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class BaselineComparator {

    public record Change(String type, String message, String severity) {}

    public static List<Change> compare(String baselinePath, Map<String, ApiUsageStats> currentRegistry) {
        List<Change> changes = new ArrayList<>();

        // Load SLA Thresholds
        long warnLimit = ConfigLoader.getSlaWarningThreshold();
        long critLimit = ConfigLoader.getSlaCriticalThreshold();

        try {
            // 1. ANALYZE CURRENT RUN FOR VIOLATIONS (SLA & Errors)
            for (ApiUsageStats stats : currentRegistry.values()) {
                String apiLabel = stats.getSignature().toString();

                // Check SLA
                double avgTime = stats.getAvgResponseTime();
                if (avgTime > critLimit) {
                    changes.add(new Change("SLA_FAIL",
                            String.format("Critical Latency: %s took %.0fms (>%dms)", apiLabel, avgTime, critLimit),
                            "ERROR"));
                } else if (avgTime > warnLimit) {
                    changes.add(new Change("SLA_WARN",
                            String.format("Slow API: %s took %.0fms (>%dms)", apiLabel, avgTime, warnLimit),
                            "WARNING"));
                }

                // Check Error Rates
                if (!stats.getErrorSamples().isEmpty()) {
                    changes.add(new Change("API_FAILURE",
                            apiLabel + " returned error codes (4xx/5xx)",
                            "ERROR"));
                }

                // Check Duplicates
                if (stats.getDuplicateCount() > 0) {
                    changes.add(new Change("REDUNDANCY",
                            String.format("%s called %d times redundantly (<300ms gap)", apiLabel, stats.getDuplicateCount()),
                            "WARNING"));
                }
            }

            // 2. COMPARE AGAINST BASELINE (Historical Regression)
            if (!Files.exists(Paths.get(baselinePath))) return changes;

            String content = Files.readString(Paths.get(baselinePath));
            JSONArray baselineArray = new JSONArray(content);

            for (int i = 0; i < baselineArray.length(); i++) {
                JSONObject baseApi = baselineArray.getJSONObject(i);
                String method = baseApi.getString("method");
                String url = baseApi.getString("url");
                String key = method + " " + url;

                if (!currentRegistry.containsKey(key)) {
                    // It's okay if an API is missing, maybe we didn't run that test.
                    // But useful to know.
                    changes.add(new Change("MISSING", "API not hit in this run: " + key, "INFO"));
                } else {
                    // Compare Performance
                    ApiUsageStats currentStats = currentRegistry.get(key);
                    double currentAvg = currentStats.getAvgResponseTime();
                    // We assume baseline JSON has "avgTime". If reading old baseline, handle fallback.
                    double baseAvg = baseApi.optDouble("avgTime", 0.0);

                    if (baseAvg > 0 && currentAvg > baseAvg * 1.5) { // 50% Slower
                        changes.add(new Change("PERF_REGRESSION",
                                String.format("%s is 50%% slower than baseline (%.0fms vs %.0fms)", key, currentAvg, baseAvg),
                                "WARNING"));
                    }
                }
            }

            // Check for NEW APIs
            for (String currentKey : currentRegistry.keySet()) {
                boolean found = false;
                for (int i = 0; i < baselineArray.length(); i++) {
                    JSONObject baseApi = baselineArray.getJSONObject(i);
                    String baseKey = baseApi.getString("method") + " " + baseApi.getString("url");
                    if (baseKey.equals(currentKey)) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    changes.add(new Change("NEW_ENDPOINT", "New API detected: " + currentKey, "INFO"));
                }
            }

        } catch (Exception e) {
            changes.add(new Change("SYSTEM_ERROR", "Failed to analyze baseline: " + e.getMessage(), "ERROR"));
        }
        return changes;
    }
}