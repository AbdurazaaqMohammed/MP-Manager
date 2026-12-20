package io.github.abdurazaaqmohammed.feature.organizer;

import java.util.ArrayList;
import java.util.List;

/**
 * One file-organization rule: pick files from a source folder by simple
 * conditions, then apply one action. Plain POJO so Gson can persist it as-is.
 */
public final class OrganizerRule {

    public enum Action { MOVE, COPY, RENAME, DELETE }

    public enum Conflict { SKIP, OVERWRITE, AUTO_RENAME }

    /** Stable id, generated when the rule is created. */
    public String id;
    public String name;
    public String sourceDir;

    /** Wildcard filter such as "*.apk,*.zip" or a plain extension "apk". Empty = all files. */
    public String pattern;
    /** Only files at least this big, in bytes. 0 = no minimum. */
    public long minSizeBytes;
    /** Only files modified within the last N days. 0 = no limit. */
    public int modifiedWithinDays;
    /** Include subfolders when scanning the source directory. */
    public boolean recursive;

    public Action action = Action.MOVE;
    /** Destination folder for MOVE / COPY. */
    public String targetDir;
    /** Filename template for RENAME, supports {name}, {ext}, {index}, {date}. */
    public String renameTemplate;
    public Conflict conflict = Conflict.SKIP;

    public OrganizerRule() {}

    public OrganizerRule(String id, String name, String sourceDir) {
        this.id = id;
        this.name = name;
        this.sourceDir = sourceDir;
    }

    /** Returns a fresh copy so the editor can cancel without mutating the stored rule. */
    public OrganizerRule copy() {
        OrganizerRule r = new OrganizerRule(id, name, sourceDir);
        r.pattern = pattern;
        r.minSizeBytes = minSizeBytes;
        r.modifiedWithinDays = modifiedWithinDays;
        r.recursive = recursive;
        r.action = action;
        r.targetDir = targetDir;
        r.renameTemplate = renameTemplate;
        r.conflict = conflict;
        return r;
    }

    /** True when the rule needs a destination folder to be meaningful. */
    public boolean needsTargetDir() {
        return action == Action.MOVE || action == Action.COPY;
    }

    /** Normalized lowercase extension tokens, e.g. ["apk","zip"], or empty for all. */
    public List<String> extensions() {
        List<String> out = new ArrayList<>();
        if (pattern == null) return out;
        for (String token : pattern.split(",")) {
            String t = token.trim().toLowerCase();
            if (t.isEmpty()) continue;
            if (t.startsWith("*.")) t = t.substring(2);
            else if (t.startsWith(".")) t = t.substring(1);
            else if (t.startsWith("*")) t = t.substring(1);
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    public static String actionLabel(Action action) {
        if (action == null) return "";
        return switch (action) {
            case MOVE -> "MOVE";
            case COPY -> "COPY";
            case RENAME -> "RENAME";
            case DELETE -> "DELETE";
        };
    }
}
