package analyzer;

import org.apache.commons.io.FileUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

public class ReportGenerator {
    // --- REPORT GENERATION WITH ENHANCED METRICS SUPPORT ---
    // Logger
    private static org.slf4j.Logger log =  org.slf4j.LoggerFactory.getLogger(ReportGenerator.class);


    private static final String REPORT_DIR = "target/api-tracking/";
    private static final String REPORT_FILE = "api-impact-dashboard.html";
    private static final String REPORT_FULL_PATH = REPORT_DIR + REPORT_FILE;

    private static final String BASELINE_PATH = "src/test/resources/baseline-api.json";
    private static final String TEMPLATE_PATH = "src/test/resources/report-template.html";

    public static void cleanOldReport() {
        try {
            Path path = Paths.get(REPORT_DIR);
            if (Files.exists(path)) {
                FileUtils.deleteQuietly(path.toFile());
            }
        } catch (Exception e) {
            log.error( e.getMessage(), e);
        }
    }

    public static void generateInteractiveReport() {
        try {
            // 1. Ensure Directory Exists
            Path reportPath = Paths.get(REPORT_FULL_PATH);
            if (reportPath.getParent() != null) {
                Files.createDirectories(reportPath.getParent());
            }

            // 2. Process Data
            Map<String, ApiUsageStats> registry = GlobalTrafficRegistry.getRegistry();
            List<BaselineComparator.Change> changes = BaselineComparator.compare(BASELINE_PATH, registry);

            // 3. Convert to JSON (With new metrics)
            String json = convertRegistryToJson(registry);
            String changesJson = convertChangesToJson(changes);

            // 4. Update Baseline for next run
            saveBaseline(json);

            // 5. Load Template & Inject Data
            String htmlTemplate = "";
            if (Files.exists(Paths.get(TEMPLATE_PATH))) {
                htmlTemplate = Files.readString(Paths.get(TEMPLATE_PATH), StandardCharsets.UTF_8);
            } else {
                // Fallback if template missing (prevents crash)
                log.error("⚠️ Template file not found at " + TEMPLATE_PATH);
                return;
            }

            String finalHtml = htmlTemplate
                    .replace("%JSON_DATA%", json)
                    .replace("%JSON_CHANGES%", changesJson);

            // 6. Write Report
            Files.writeString(reportPath, finalHtml);
            log.info("✅ Dashboard Generated: {}", reportPath.toAbsolutePath());

        } catch (IOException e) {
            log.error("❌ Error generating report: {}", e.getMessage());

        }
    }

    private static void saveBaseline(String jsonContent) {
        try {
            Path path = Paths.get(BASELINE_PATH);
            if (path.getParent() != null) Files.createDirectories(path.getParent());
            Files.writeString(path, jsonContent);
        } catch (IOException e) {
            log.warn("⚠ Could not update baseline file: {}", e.getMessage());
        }
    }

    // --- UPDATED JSON CONVERTER (Supports Features 1, 2, 3, 4) ---
    private static String convertRegistryToJson(Map<String, ApiUsageStats> registry) {
        StringBuilder json = new StringBuilder("[");
        boolean first = true;

        for (ApiUsageStats stat : registry.values()) {
            if (!first) json.append(",");

            // Serialize Basic Stats + NEW METRICS (Duplicates, SLA, Errors)
            json.append(String.format(
                    "{" +
                            "\"method\":\"%s\", " +
                            "\"url\":\"%s\", " +
                            "\"count\":%d, " +
                            "\"avgTime\":%.2f, " +
                            "\"maxTime\":%d, " +
                            "\"duplicates\":%d, " +   // Feature 1: Duplicates
                            "\"slaWarn\":%d, " +      // Feature 3: SLA Warnings
                            "\"slaFail\":%d, " +      // Feature 3: SLA Failures
                            "\"errors\":%s, " +       // Feature 2: Error Bodies
                            "\"pages\":[",

                    stat.getSignature().getMethod(),
                    stat.getSignature().getUrlTemplate(),
                    stat.getCallFrequency().get(),
                    stat.getAvgResponseTime(),
                    stat.getMaxResponseTime(),
                    stat.getDuplicateCount(),
                    stat.getSlaWarnings(),
                    stat.getSlaFailures(),
                    listToJson(stat.getErrorSamples())
            ));

            // Serialize Pages
            boolean pFirst = true;
            for (String pageUrl : stat.getImpactedPages()) {
                if (!pFirst) json.append(",");
                String title = stat.getTitleForPage(pageUrl).replace("\"", "\\\"");
                json.append(String.format("{\"url\":\"%s\", \"title\":\"%s\"}", pageUrl, title));
                pFirst = false;
            }
            json.append("]}");
            first = false;
        }
        json.append("]");
        return json.toString();
    }

    private static String convertChangesToJson(List<BaselineComparator.Change> changes) {
        if(changes.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder("[");
        for(int i=0; i<changes.size(); i++) {
            if(i>0) sb.append(",");
            BaselineComparator.Change c = changes.get(i);
            // Escape quotes in message to prevent JSON break
            String safeMsg = c.message().replace("\"", "'").replace("\\", "\\\\");
            sb.append(String.format("{\"type\":\"%s\", \"msg\":\"%s\", \"severity\":\"%s\"}", c.type(), safeMsg, c.severity()));
        }
        sb.append("]");
        return sb.toString();
    }

    private static String listToJson(List<String> list) {
        if(list.isEmpty()) return "[]";
        // Join with quotes, escape internal quotes
        return "[\"" + String.join("\",\"", list).replace("\"", "\\\"").replace("\n", " ") + "\"]";
    }
}