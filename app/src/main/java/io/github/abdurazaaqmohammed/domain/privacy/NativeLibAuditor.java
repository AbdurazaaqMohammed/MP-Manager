package io.github.abdurazaaqmohammed.domain.privacy;

import com.reandroid.apk.ApkModule;
import com.reandroid.archive.InputSource;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.domain.privacy.DetectedThreat;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyAuditReport;

/**
 * Audits compiled native ELF (.so) binaries inside APK lib/ directories for
 * low-level surveillance, /proc snooping, and root detection strings using
 * bounded streaming scans to avoid OOM on large native libraries.
 * Flags threats with [Requires Root] where static DEX patching cannot safely reach.
 */
public final class NativeLibAuditor {

    private NativeLibAuditor() {}

    private static final int BUFFER_SIZE = 64 * 1024;

    private static final List<String> ROOT_SURVEILLANCE_STRINGS = Arrays.asList(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/data/local/tmp/su",
            "/proc/mounts",
            "/proc/net/arp",
            "/proc/self/maps",
            "/proc/self/status",
            "ro.debuggable",
            "service.adb.root",
            "ro.secure"
    );

    private static final byte[][] PROBE_BYTES;
    private static final int MAX_PROBE_LEN;

    static {
        PROBE_BYTES = new byte[ROOT_SURVEILLANCE_STRINGS.size()][];
        int maxLen = 0;
        for (int i = 0; i < ROOT_SURVEILLANCE_STRINGS.size(); i++) {
            byte[] b = ROOT_SURVEILLANCE_STRINGS.get(i).getBytes(StandardCharsets.US_ASCII);
            PROBE_BYTES[i] = b;
            if (b.length > maxLen) maxLen = b.length;
        }
        MAX_PROBE_LEN = maxLen;
    }

    /**
     * Audits all native shared libraries inside an APK and appends detected threats to the report.
     */
    public static void auditNativeLibs(ApkModule module, PrivacyAuditReport report) {
        auditNativeLibs(module, report, null);
    }

    /**
     * Audits all native shared libraries inside an APK with cooperative cancellation support.
     */
    public static void auditNativeLibs(ApkModule module, PrivacyAuditReport report, Runnable checkpoint) {
        if (module == null || report == null) return;

        for (InputSource source : module.getInputSources()) {
            if (checkpoint != null) checkpoint.run();
            String name = source.getName();
            if (name == null || !name.startsWith("lib/") || !name.endsWith(".so")) continue;

            try (InputStream is = source.openStream()) {
                Map<String, Integer> hits = scanStream(is, checkpoint);
                for (Map.Entry<String, Integer> entry : hits.entrySet()) {
                    DetectedThreat threat = new DetectedThreat(
                            DetectedThreat.Category.SURVEILLANCE,
                            "Native Binary Root / Environment Probe (" + entry.getKey() + ")",
                            "Compiled native ELF library probes Linux system paths or root binaries via C/C++.",
                            name,
                            "<native ELF>",
                            DetectedThreat.ExcisionType.NOP_INVOKE,
                            true // REQUIRES ROOT: Native checks cannot be bypassed statically without risking ABI crashes
                    );
                    threat.occurrences = entry.getValue();
                    report.addThreat(threat);
                }
            } catch (Exception e) {
                // Cancellation must propagate, never be swallowed as a per-lib audit miss.
                if (e instanceof TransferCancelledException) {
                    throw (TransferCancelledException) e;
                }
                if (TransferCancelledException.isCancellation(e)) {
                    throw new TransferCancelledException("Operation cancelled");
                }
            }
        }
    }

    private static Map<String, Integer> scanStream(InputStream is, Runnable checkpoint) throws Exception {
        Map<String, Integer> counts = new LinkedHashMap<>();
        int overlap = Math.max(0, MAX_PROBE_LEN - 1);
        byte[] buf = new byte[overlap + BUFFER_SIZE];
        int carry = 0;
        int n;
        while ((n = is.read(buf, carry, BUFFER_SIZE)) != -1) {
            if (checkpoint != null) checkpoint.run();
            int total = carry + n;
            for (int p = 0; p < PROBE_BYTES.length; p++) {
                byte[] needle = PROBE_BYTES[p];
                int limit = total - needle.length;
                for (int i = Math.max(0, carry - needle.length + 1); i <= limit; i++) {
                    if (matchesAt(buf, i, needle)) {
                        String key = ROOT_SURVEILLANCE_STRINGS.get(p);
                        Integer prev = counts.get(key);
                        counts.put(key, prev == null ? 1 : prev + 1);
                    }
                }
            }
            if (total > overlap && overlap > 0) {
                System.arraycopy(buf, total - overlap, buf, 0, overlap);
                carry = overlap;
            } else {
                carry = total;
            }
        }
        return counts;
    }

    private static boolean matchesAt(byte[] haystack, int pos, byte[] needle) {
        for (int j = 0; j < needle.length; j++) {
            if (haystack[pos + j] != needle[j]) return false;
        }
        return true;
    }
}
