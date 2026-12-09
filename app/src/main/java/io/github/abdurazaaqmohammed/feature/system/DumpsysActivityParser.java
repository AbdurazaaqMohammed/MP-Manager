package io.github.abdurazaaqmohammed.feature.system;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses the foreground component from {@code dumpsys activity activities} or
 * {@code dumpsys window windows} output. Used as a Root/Shizuku fallback when
 * UsageStats has no recent event.
 */
public final class DumpsysActivityParser {

    // Matches ActivityRecord{... u0 com.pkg/.MainActivity t123} or Window{... u0 com.pkg/com.pkg.MainActivity}.
    // Patterns are tried in priority order over the whole dump (top resumed
    // activity first, window focus last) so an earlier mCurrentFocus line can
    // never shadow the authoritative topResumedActivity further down.
    private static final Pattern[] PRIORITY_PATTERNS = {
            patternFor("topResumedActivity"),
            patternFor("mResumedActivity|ResumedActivity"),
            patternFor("mCurrentFocus"),
            patternFor("mFocusedApp"),
    };

    private static Pattern patternFor(String keyword) {
        return Pattern.compile("(?:" + keyword + ")"
                + "[^\\n]*?([A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+)/(\\.?[A-Za-z0-9_.$]+)");
    }

    private DumpsysActivityParser() {
    }

    /** A resolved foreground package/activity pair. */
    public static final class Component {
        @NonNull public final String packageName;
        @NonNull public final String activityName;

        public Component(@NonNull String packageName, @NonNull String activityName) {
            this.packageName = packageName;
            this.activityName = activityName.startsWith(".")
                    ? packageName + activityName
                    : activityName;
        }

        @NonNull
        public String getComponentString() {
            return packageName + "/" + activityName;
        }
    }

    /**
     * Parses the highest-priority resumed/focused component in the dump,
     * resolving a leading-dot activity name against its package, or
     * {@code null} when the output contains no such component.
     */
    @Nullable
    public static Component parse(@Nullable String dumpsysOutput) {
        if (dumpsysOutput == null || dumpsysOutput.isEmpty()) return null;
        for (Pattern pattern : PRIORITY_PATTERNS) {
            Matcher m = pattern.matcher(dumpsysOutput);
            if (!m.find()) continue;
            String pkg = m.group(1);
            String act = m.group(2);
            if (pkg == null || act == null || act.isEmpty()) continue;
            return new Component(pkg, act);
        }
        return null;
    }
}
