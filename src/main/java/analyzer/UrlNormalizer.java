package analyzer;

import java.util.regex.Pattern;

public class UrlNormalizer {
    // Regex for UUIDs (e.g., 123e4567-e89b-...)
    private static final Pattern UUID_PATTERN = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    // Regex for numeric IDs (e.g., /105)
    private static final Pattern ID_PATTERN = Pattern.compile("/\\d+");

    public static String normalize(String url) {
        if (url == null) return "";

        // 1. Remove query parameters (e.g., ?search=test)
        String cleanUrl = url.split("\\?")[0];

        // 2. Replace UUIDs with {uuid}
        cleanUrl = UUID_PATTERN.matcher(cleanUrl).replaceAll("{uuid}");

        // 3. Replace numeric IDs with /{id}
        cleanUrl = ID_PATTERN.matcher(cleanUrl).replaceAll("/{id}");

        return cleanUrl;
    }
}