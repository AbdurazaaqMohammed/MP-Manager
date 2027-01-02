package io.github.abdurazaaqmohammed.domain.apk.endpoints;

import java.util.List;

/** Result of scanning DEX, ARSC, and Flutter Dart strings of one APK. */
public record ApkEndpointReport(
        List<ApkEndpointEntry> entries,
        int dexFilesScanned,
        int dexStringsScanned,
        int arscStringsScanned,
        boolean resourcesArscPresent,
        int dartFilesScanned,
        int dartStringsScanned) {

    public ApkEndpointReport(List<ApkEndpointEntry> entries, int dexFilesScanned,
                             int dexStringsScanned, int arscStringsScanned,
                             boolean resourcesArscPresent) {
        this(entries, dexFilesScanned, dexStringsScanned, arscStringsScanned,
                resourcesArscPresent, 0, 0);
    }

    public ApkEndpointReport {
        entries = entries == null ? List.of() : List.copyOf(entries);
        dexFilesScanned = Math.max(0, dexFilesScanned);
        dexStringsScanned = Math.max(0, dexStringsScanned);
        arscStringsScanned = Math.max(0, arscStringsScanned);
        dartFilesScanned = Math.max(0, dartFilesScanned);
        dartStringsScanned = Math.max(0, dartStringsScanned);
    }

    public int urlCount() {
        return count(EndpointCategory.URL);
    }

    public int endpointCount() {
        return count(EndpointCategory.ENDPOINT);
    }

    private int count(EndpointCategory category) {
        int total = 0;
        for (ApkEndpointEntry entry : entries) {
            if (entry.category() == category) total++;
        }
        return total;
    }

    /** Plain-text report used by the dialog export action and tests. */
    public String toText() {
        StringBuilder out = new StringBuilder(256);
        out.append("# APK Endpoint Report\n");
        out.append("# URLs: ").append(urlCount())
                .append(" | Endpoints: ").append(endpointCount())
                .append(" | DEX files: ").append(dexFilesScanned)
                .append(" | DEX strings: ").append(dexStringsScanned)
                .append(" | ARSC strings: ").append(arscStringsScanned)
                .append('\n');
        if (dartFilesScanned > 0 || dartStringsScanned > 0) {
            out.append("# Dart files: ").append(dartFilesScanned)
                    .append(" | Dart strings: ").append(dartStringsScanned)
                    .append('\n');
        }
        if (!resourcesArscPresent) {
            out.append("# resources.arsc: not found\n");
        }
        out.append('\n');
        for (ApkEndpointEntry entry : entries) {
            out.append('[').append(entry.category() == EndpointCategory.URL ? "URL" : "Endpoint")
                    .append("] ").append(entry.endpoint()).append('\n');
            for (EndpointEvidence evidence : entry.evidence()) {
                out.append("  ").append(evidence.display()).append('\n');
            }
            out.append('\n');
        }
        return out.toString();
    }
}
