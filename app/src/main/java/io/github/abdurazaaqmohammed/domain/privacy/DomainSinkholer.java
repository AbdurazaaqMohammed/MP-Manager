package io.github.abdurazaaqmohammed.domain.privacy;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyBytecodeEngine;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyStats;

/**
 * Neutralizes telemetry, tracking, analytics, and AI streaming endpoints by sinkholing
 * outbound URLs in DEX bytecode to local loopback (http://127.0.0.1/).
 * Outbound connections drop immediately without crashing or network timeouts.
 * <p>Endpoint predicates only: PrivacyBytecodeEngine applies the const-string
 * replacement inline (gated by its sinkhole options and counted in PrivacyStats).</p>
 */
public final class DomainSinkholer {

    private DomainSinkholer() {}

    public static final String SINKHOLE_DESTINATION = "http://127.0.0.1/";

    private static final List<String> KNOWN_TELEMETRY_DOMAINS = Arrays.asList(
            "app-measurement.com",
            "t.appsflyer.com",
            "api2.branch.io",
            "api.segment.io",
            "api.amplitude.com",
            "app.adjust.com",
            "crashlytics.com",
            "siftscience.com",
            "datadoghq.com",
            "braze.com",
            "launchdarkly.com",
            "kochava.com",
            "telemetry.",
            "analytics."
    );

    private static final Pattern TELEMETRY_URL_PATTERN = Pattern.compile(
            "https?://[a-zA-Z0-9.-]*(telemetry|analytics|metrics|tracking\\.|crashlytics|app-measurement|appsflyer|adjust\\.com|branch\\.io|kochava|mixpanel|amplitude|segment\\.io|siftscience|datadoghq|braze\\.com|launchdarkly)[a-zA-Z0-9./_?=&%+:#;-]*",
            Pattern.CASE_INSENSITIVE
    );

    private static final List<String> KNOWN_AI_DOMAINS = Arrays.asList(
            "andistreaminghub.amazon.com",
            "andistreaminghub",
            "aiq.xa.comcast.net",
            "aiq.xa",
            "api.openai.com",
            "anthropic.com",
            "generativelanguage.googleapis.com"
    );

    private static final Pattern AI_URL_PATTERN = Pattern.compile(
            "https?://[a-zA-Z0-9.-]*(andistreaminghub|aiq\\.xa|openai\\.com|anthropic\\.com|generativelanguage\\.googleapis\\.com)[a-zA-Z0-9./_?=&%+:#;-]*",
            Pattern.CASE_INSENSITIVE
    );

    /**
     * Checks if a string URL or domain points to a telemetry or tracking collector.
     */
    public static boolean isTelemetryEndpoint(String str) {
        if (str == null || str.length() < 8) return false;
        // Never touch class names, descriptors, method signatures, or package names
        if (str.contains("$") || str.contains(";") || str.contains("(") || str.contains(" ") || str.contains("\n")) {
            return false;
        }
        if (str.startsWith("com.") || str.startsWith("org.") || str.startsWith("android.")
                || str.startsWith("androidx.") || str.startsWith("io.") || str.startsWith("java.")
                || str.startsWith("javax.") || str.startsWith("kotlin.") || str.startsWith("dalvik.")) {
            return false;
        }

        String lower = str.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("ws://") || lower.startsWith("wss://")) {
            for (String domain : KNOWN_TELEMETRY_DOMAINS) {
                if (lower.contains(domain)) return true;
            }
            return TELEMETRY_URL_PATTERN.matcher(str).matches();
        }

        for (String domain : KNOWN_TELEMETRY_DOMAINS) {
            if ("telemetry.".equals(domain) || "analytics.".equals(domain)) {
                if (lower.startsWith(domain) && lower.contains(".") && !lower.contains("/")) {
                    return true;
                }
            } else if (lower.equals(domain) || lower.endsWith("." + domain)) {
                return true;
            }
        }

        return false;
    }

    /**
     * Checks if a string URL or domain points to an AI streaming or LLM API endpoint.
     */
    public static boolean isAiEndpoint(String str) {
        if (str == null || str.length() < 6) return false;
        if (str.contains("$") || str.contains(";") || str.contains("(") || str.contains(" ") || str.contains("\n")) {
            return false;
        }
        if (str.startsWith("com.") || str.startsWith("org.") || str.startsWith("android.")
                || str.startsWith("androidx.") || str.startsWith("io.") || str.startsWith("java.")
                || str.startsWith("javax.") || str.startsWith("kotlin.") || str.startsWith("dalvik.")) {
            return false;
        }

        String lower = str.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("ws://") || lower.startsWith("wss://")) {
            for (String domain : KNOWN_AI_DOMAINS) {
                if (lower.contains(domain)) return true;
            }
            return AI_URL_PATTERN.matcher(str).matches();
        }

        for (String domain : KNOWN_AI_DOMAINS) {
            if (lower.equals(domain) || lower.endsWith("." + domain)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Checks if a string URL or domain points to either an AI streaming endpoint or a telemetry collector.
     */
    public static boolean isAiOrTelemetryEndpoint(String str) {
        return isAiEndpoint(str) || isTelemetryEndpoint(str);
    }

    /**
     * Returns a syntactically valid sinkhole replacement matching URL vs bare-hostname inputs.
     */
    public static String replacementFor(String original) {
        if (original == null) return "127.0.0.1";
        String lower = original.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("ws://") || lower.startsWith("wss://")) {
            return SINKHOLE_DESTINATION;
        }
        return "127.0.0.1";
    }

}
