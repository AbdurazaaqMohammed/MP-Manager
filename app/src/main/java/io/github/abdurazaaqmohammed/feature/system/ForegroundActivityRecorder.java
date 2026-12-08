package io.github.abdurazaaqmohammed.feature.system;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;

/**
 * Root/Shizuku fallback recorder for the current foreground Activity using
 * {@code dumpsys activity activities} and {@code dumpsys window windows}.
 * Complements Accessibility/UsageStats tracking with a privilege-backed
 * parser and deduplicated transition history log.
 */
public final class ForegroundActivityRecorder {

    private static final int DEFAULT_MAX_HISTORY = 200;

    // Matches ActivityRecord{... u0 com.pkg/.MainActivity t123} or Window{... u0 com.pkg/com.pkg.MainActivity}
    private static final Pattern RESUMED_LINE_PATTERN = Pattern.compile(
            "(?:topResumedActivity|mResumedActivity|ResumedActivity|mCurrentFocus|mFocusedApp)"
                    + "[^\\n]*?([A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+)/(\\.?[A-Za-z0-9_.$]+)"
    );

    public static final class ActivitySnapshot {
        public final long timestampMs;
        @NonNull public final String packageName;
        @NonNull public final String activityName;

        public ActivitySnapshot(long timestampMs, @NonNull String packageName, @NonNull String activityName) {
            this.timestampMs = timestampMs;
            this.packageName = packageName;
            this.activityName = activityName;
        }

        @NonNull
        public String getResolvedActivityName() {
            if (activityName.startsWith(".")) {
                return packageName + activityName;
            }
            return activityName;
        }

        @NonNull
        public String getComponentString() {
            return packageName + "/" + getResolvedActivityName();
        }
    }

    private final int maxHistory;
    private final Deque<ActivitySnapshot> history = new ArrayDeque<>();

    public ForegroundActivityRecorder() {
        this(DEFAULT_MAX_HISTORY);
    }

    public ForegroundActivityRecorder(int maxHistory) {
        this.maxHistory = Math.max(1, maxHistory);
    }

    /**
     * Parses {@code dumpsys activity activities} or {@code dumpsys window windows} output
     * into an {@link ActivitySnapshot}, or {@code null} if no resumed/focused component is found.
     */
    @Nullable
    public static ActivitySnapshot parseDumpsysOutput(@Nullable String dumpsysOutput, long timestampMs) {
        if (dumpsysOutput == null || dumpsysOutput.isEmpty()) return null;
        Matcher m = RESUMED_LINE_PATTERN.matcher(dumpsysOutput);
        if (!m.find()) return null;
        String pkg = m.group(1);
        String act = m.group(2);
        if (pkg == null || act == null) return null;
        return new ActivitySnapshot(timestampMs, pkg, act);
    }

    /**
     * Queries the current foreground activity using Root/Shizuku shell.
     */
    @Nullable
    public static ActivitySnapshot captureViaShell(long timestampMs) {
        try {
            ShellSession.Result res = PrivilegeManager.shell().exec(
                    "dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity|ResumedActivity'");
            if (res.success && res.stdout != null) {
                ActivitySnapshot parsed = parseDumpsysOutput(res.stdout, timestampMs);
                if (parsed != null) return parsed;
            }
            ShellSession.Result winRes = PrivilegeManager.shell().exec(
                    "dumpsys window windows | grep -E 'mCurrentFocus|mFocusedApp'");
            if (winRes.success && winRes.stdout != null) {
                return parseDumpsysOutput(winRes.stdout, timestampMs);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * Records a snapshot if its component differs from the most recent recorded snapshot.
     *
     * @return {@code true} if the snapshot was appended as a new transition.
     */
    public synchronized boolean recordSnapshot(@Nullable ActivitySnapshot snapshot) {
        if (snapshot == null) return false;
        ActivitySnapshot last = history.peekLast();
        if (last != null && last.getComponentString().equals(snapshot.getComponentString())) {
            return false;
        }
        if (history.size() >= maxHistory) {
            history.removeFirst();
        }
        history.addLast(snapshot);
        return true;
    }

    @NonNull
    public synchronized List<ActivitySnapshot> getHistory() {
        return new ArrayList<>(history);
    }

    public synchronized void clear() {
        history.clear();
    }

    @NonNull
    public synchronized String exportLogText() {
        if (history.isEmpty()) return "";
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        StringBuilder sb = new StringBuilder();
        for (ActivitySnapshot s : history) {
            sb.append('[').append(fmt.format(new Date(s.timestampMs))).append("] ")
                    .append(s.getComponentString()).append('\n');
        }
        return sb.toString();
    }
}
