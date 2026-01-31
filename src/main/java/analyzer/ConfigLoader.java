package analyzer;

import java.io.InputStream;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class ConfigLoader {
    private static final Properties props = new Properties();
    private static final Set<String> DEFAULT_IGNORED = new HashSet<>(Arrays.asList(
            "js", "css", "png", "jpg", "jpeg", "gif", "ico", "woff", "woff2", "ttf", "svg", "mp4", "mp3", "m3u8", "ts", "webm"
    ));

    static {
        try (InputStream is = ConfigLoader.class.getClassLoader().getResourceAsStream("api-tracker.properties")) {
            if (is != null) {
                props.load(is);
            } else {
                System.out.println("⚠️ api-tracker.properties not found, using defaults.");
            }
        } catch (Exception e) {
            System.err.println("❌ Error loading config: " + e.getMessage());
        }
    }

    public static Pattern getIgnoredPattern() {
        String extensions = props.getProperty("ignored.extensions");
        Set<String> ignoreSet = new HashSet<>(DEFAULT_IGNORED);

        if (extensions != null && !extensions.isEmpty()) {
            ignoreSet.addAll(Arrays.asList(extensions.split(",")));
        }

        // Escape dots to ensure regex safety
        String regex = ".*\\.(" + String.join("|", ignoreSet) + ")(\\?.*)?$";
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
    }

    public static List<String> getTargetHosts() {
        String hosts = props.getProperty("capture.target.hosts");
        if (hosts == null || hosts.trim().isEmpty()) {
            return Collections.emptyList();
        }
        return Arrays.stream(hosts.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
    }

    public static boolean isCaptureErrors() {
        return Boolean.parseBoolean(props.getProperty("capture.error.bodies", "true"));
    }

    // --- NEW: SLA CONFIGURATIONS ---

    // Default Warning Threshold: 300ms
    public static long getSlaWarningThreshold() {
        return parseLong(props.getProperty("sla.latency.warning"), 300);
    }

    // Default Critical Threshold: 1000ms
    public static long getSlaCriticalThreshold() {
        return parseLong(props.getProperty("sla.latency.critical"), 1000);
    }

    private static long parseLong(String val, long def) {
        if (val == null) return def;
        try {
            return Long.parseLong(val.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}