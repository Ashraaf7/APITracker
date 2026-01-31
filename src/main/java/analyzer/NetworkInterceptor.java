package analyzer;

import org.openqa.selenium.WebDriver;
import org.openqa.selenium.devtools.DevTools;
import org.openqa.selenium.devtools.HasDevTools;
import org.openqa.selenium.devtools.v143.network.Network;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public class NetworkInterceptor {

    private static final Logger log = LoggerFactory.getLogger(NetworkInterceptor.class);

    private final DevTools devTools;
    private final ConcurrentHashMap<String, RequestContext> pendingRequests = new ConcurrentHashMap<>();

    private static final Pattern IGNORED_PATTERN = Pattern.compile(
            ".*\\.(js|css|png|jpg|jpeg|gif|ico|woff|woff2|ttf|svg|mp4|mp3|m3u8|ts|webm|json)(\\?.*)?$|" +
                    ".*(google-analytics|doubleclick|pagead|fbevents|recaptcha|googleads|sentry|hotjar|fundingchoices|googlesyndication).*",
            Pattern.CASE_INSENSITIVE
    );

    private final List<String> targetHosts;

    private static class RequestContext {
        String url, method, pageUrl, pageTitle;
        double startTime;

        RequestContext(String u, String m, String pu, String pt, double start) {
            url=u; method=m; pageUrl=pu; pageTitle=pt; startTime=start;
        }
    }

    public NetworkInterceptor(WebDriver driver) {
        // Ensure ConfigLoader package matches your project structure
        this.targetHosts = ConfigLoader.getTargetHosts();

        if (driver instanceof HasDevTools) {
            this.devTools = ((HasDevTools) driver).getDevTools();
            this.devTools.createSession();
            log.info("✅ CDP Session Established for Thread: {}", Thread.currentThread().getId());
        } else {
            log.error("❌ Driver does not support CDP!");
            throw new RuntimeException("Driver does not support CDP!");
        }
    }

    public void start() {
        devTools.send(Network.enable(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()));

        // 1. CAPTURE REQUEST START
        devTools.addListener(Network.requestWillBeSent(), event -> {
            String url = event.getRequest().getUrl();

            if (shouldCapture(url)) {
                String docUrl = event.getDocumentURL();
                String pageTitle = humanizeUrl(docUrl);
                double timestamp = event.getTimestamp().toJson().doubleValue();

                log.debug("➡️ Request: [{}] {}", event.getRequest().getMethod(), url);

                RequestContext ctx = new RequestContext(
                        url, event.getRequest().getMethod(), docUrl, pageTitle, timestamp
                );
                pendingRequests.put(event.getRequestId().toString(), ctx);
            }
        });

        // 2. CAPTURE RESPONSE END & ERROR BODIES
        devTools.addListener(Network.responseReceived(), event -> {
            String id = event.getRequestId().toString();
            RequestContext ctx = pendingRequests.get(id);

            if (ctx != null) {
                double endTime = event.getTimestamp().toJson().doubleValue();
                long durationMs = (long)((endTime - ctx.startTime) * 1000);
                int status = event.getResponse().getStatus();

                // NEW: Capture Error Body if Status >= 400
                String errorBody = null;
                if (status >= 400 && ConfigLoader.isCaptureErrors()) {
                    try {
                        // Retrieve body from browser memory
                        Network.GetResponseBodyResponse resp = devTools.send(Network.getResponseBody(event.getRequestId()));
                        errorBody = resp.getBody();
                    } catch (Exception e) {
                        errorBody = "Failed to fetch body: " + e.getMessage();
                    }
                    log.warn("⚠️ Failed: [{}] {} ({}ms)", status, ctx.url, durationMs);
                } else {
                    log.debug("⬅️ Response: [{}] {} ({}ms)", status, ctx.url, durationMs);
                }

                // Pass the errorBody (can be null) to the registry
                GlobalTrafficRegistry.record(
                        ctx.method, ctx.url, ctx.pageUrl, ctx.pageTitle,
                        status, durationMs, errorBody
                );
                pendingRequests.remove(id);
            }
        });
    }

    private boolean shouldCapture(String url) {
        if (!url.startsWith("http")) return false;
        if (IGNORED_PATTERN.matcher(url).matches()) return false;

        if (targetHosts.isEmpty()) return true;
        for (String host : targetHosts) {
            if (url.contains(host)) return true;
        }
        return false;
    }

    // ---------------------------------------------------------
    // URL PARSING LOGIC (Kept your improved version)
    // ---------------------------------------------------------
    private String humanizeUrl(String url) {
        if (url == null || url.isEmpty()) return "Unknown Page";

        try {
            URI uri = new URI(url);
            String path = uri.getPath();

            if (path == null || path.equals("/") || path.isEmpty()) {
                return "Home Page";
            }

            String[] rawSegments = path.split("/");
            List<String> segments = new java.util.ArrayList<>();
            for (String s : rawSegments) {
                if (s != null && !s.isEmpty()) segments.add(s);
            }

            if (segments.isEmpty()) return "Root Page";

            String last = segments.get(segments.size() - 1);
            String title = last;

            // FIX: "payment_done/400" -> "Payment Done 400"
            if (last.matches("^\\d+$") && segments.size() > 1) {
                String prev = segments.get(segments.size() - 2);
                title = prev + " " + last;
            }

            if (title.contains(".")) {
                title = title.substring(0, title.lastIndexOf('.'));
            }

            String humanized = title.replaceAll("[-_]", " ");

            StringBuilder sb = new StringBuilder();
            for (String word : humanized.split(" ")) {
                if (!word.isEmpty()) {
                    sb.append(Character.toUpperCase(word.charAt(0)));
                    sb.append(word.substring(1).toLowerCase());
                    sb.append(" ");
                }
            }
            return sb.toString().trim();

        } catch (Exception e) {
            return "Page: " + url;
        }
    }
}