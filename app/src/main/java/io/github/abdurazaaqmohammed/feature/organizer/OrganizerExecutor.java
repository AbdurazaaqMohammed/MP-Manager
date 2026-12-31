package io.github.abdurazaaqmohammed.feature.organizer;

import android.content.Context;
import android.os.Handler;


import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Runs an {@link OrganizerRule} off the main thread: scans the source folder,
 * matches files against the rule conditions, then applies the chosen action.
 * Supports a preview pass (no writes) and cooperative cancellation.
 */
public final class OrganizerExecutor {

    /** Organizer texts; the composition root binds them via {@link #setTexts}. */
    private static volatile java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.files.OrganizerTexts> texts =
            () -> { throw new IllegalStateException("OrganizerTexts not bound"); };

    /** Binds the organizer texts at the composition root. */
    public static void setTexts(java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.files.OrganizerTexts> supplier) { texts = supplier; }

    /** One planned file operation, shown in preview and consumed by execute(). */
    public static final class Plan {
        public final String srcAbs;
        public final String destAbs;
        public final String displayName;
        /** User may uncheck a file in the preview to exclude it from the run. */
        public boolean enabled = true;
        /**
         * Non-null when the file matches the rule but its target already exists
         * under the SKIP policy. It stays in the preview (so the user can see
         * the file WAS matched) but is disabled by default and skipped on run.
         */
        public String skipReason;

        Plan(String srcAbs, String destAbs, String displayName) {
            this.srcAbs = srcAbs;
            this.destAbs = destAbs;
            this.displayName = displayName;
        }
    }

    /** Destination resolution result: path, whether SKIP applies, and why. */
    private static final class Dest {
        final String path;
        final boolean skip;
        final String skipReason;

        Dest(String path, boolean skip) {
            this(path, skip, null);
        }

        Dest(String path, boolean skip, String skipReason) {
            this.path = path;
            this.skip = skip;
            this.skipReason = skipReason;
        }
    }

    public interface Callback {
        void onLog(String message);
        void onProgress(int done, int total);
        void onPlan(List<Plan> plans);
        void onFinished(boolean stopped, int done, int failed, int skipped,
                        boolean preview);
    }

    /** Hard cap for recursive scans: a deep tree must not exhaust the stack. */
    private static final int MAX_SCAN_DEPTH = 64;

    private final Context context;
    private final OrganizerRule rule;
    private final Callback callback;
    private final Handler main = AppExecutors.mainHandler();
    private volatile boolean stopRequested;

    public OrganizerExecutor(Context context, OrganizerRule rule, Callback callback) {
        this.context = context.getApplicationContext();
        this.rule = rule;
        this.callback = callback;
    }

    public void stop() {
        stopRequested = true;
    }

    /** Collect the files the rule would touch, without changing anything. */
    public void preview() {
        AppExecutors.io().execute(() -> {
            List<Plan> plans = new ArrayList<>();
            String failure = null;
            try {
                plans = collect();
            } catch (RuntimeException e) {
                // The dialog waits for onPlan: always resolve it, even on a
                // scan error, so the run screen cannot hang in "Scanning".
                failure = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            final List<Plan> result = plans;
            final String error = failure;
            main.post(() -> {
                callback.onPlan(result);
                callback.onFinished(stopRequested, result.size(), error == null ? 0 : 1, 0, true);
                if (error != null) {
                    callback.onLog(String.format(texts.get().logFail(),
                            String.valueOf(rule.sourceDir), error));
                }
            });
        });
    }

    /** Apply the given plan list. */
    public void execute(List<Plan> plans) {
        AppExecutors.io().execute(() -> {
            int done = 0;      // writes actually performed
            int failed = 0;
            int skipped = 0;   // matched but intentionally not written (same path / collision)
            int totalCount = 0;
            for (Plan plan : plans) if (plan.enabled) totalCount++;
            final int total = totalCount;
            for (Plan plan : plans) {
                if (stopRequested) break;
                if (!plan.enabled) continue;
                try {
                    // A skipped file is NOT a success: only count it as done
                    // when a write actually happened (issue #3).
                    if (apply(plan)) done++;
                    else skipped++;
                } catch (Exception e) {
                    failed++;
                    log(String.format(texts.get().logFail(), plan.displayName,
                            e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
                }
                // Progress counts every handled plan so the bar can reach total,
                // while the final "done" count stays truthful.
                final int progress = done + failed + skipped;
                main.post(() -> callback.onProgress(progress, total));
            }
            // skipped travels separately: a plan that matched but was not
            // written (same path, collision under SKIP) is neither a success
            // nor an error, and silently dropping it made the summary add up
            // wrong - the user ticked 10 files and was told "6 done, 0 failed".
            final int d = done, f = failed, s = skipped;
            main.post(() -> callback.onFinished(stopRequested, d, f, s, false));
        });
    }

    // ------------------------------------------------------------------
    // Scanning + matching
    // ------------------------------------------------------------------

    private List<Plan> collect() {
        List<Plan> plans = new ArrayList<>();
        long now = System.currentTimeMillis();
        long cutoff = rule.modifiedWithinDays > 0
                ? now - (long) rule.modifiedWithinDays * 24 * 60 * 60 * 1000
                : Long.MIN_VALUE;
        int indexCounters = 0;
        // Destinations already committed to by earlier plans in this batch.
        // Two source files can map to the same target name (fixed rename
        // template, or MOVE/COPY from recursive subfolders); tracking them
        // makes AUTO_RENAME and SKIP behave consistently within one run.
        Set<String> claimedDest = new HashSet<>();
        for (String file : scan(rule.sourceDir, rule.recursive)) {
            if (stopRequested) break;
            String name = new File(file).getName();
            if (!rule.matchesPattern(name)) continue;
            if (!rule.matchesCategory(name)) continue;
            if (!rule.matchesKeyword(name)) continue;
            // Exclusion runs right after inclusion so a keyword like "img" plus
            // an excluded "thumb" keeps the full picture but drops thumbnails.
            if (rule.matchesExcludeKeyword(name)) continue;
            if (rule.minSizeBytes > 0
                    && PrivilegeManager.Files.getSize(context, file) < rule.minSizeBytes) continue;
            if (rule.modifiedWithinDays > 0) {
                long mtime = PrivilegeManager.Files.getMtime(context, file);
                if (mtime < cutoff) continue;
            }
            indexCounters++;
            Dest resolved = resolveDest(file, name, indexCounters, claimedDest);
            if (resolved == null) continue;
            String dest = resolved.path;
            if (!dest.equals(file)) claimedDest.add(dest);
            Plan plan = new Plan(file, dest, name);
            if (resolved.skip) {
                // Keep colliding files visible in the preview so the user can
                // tell the rule DID match them, but disable by default. This
                // avoids the false "no files matched" when targets already exist.
                plan.enabled = false;
                plan.skipReason = resolved.skipReason != null
                        ? resolved.skipReason
                        : texts.get().skipExists();
            }
            plans.add(plan);
        }
        return plans;
    }

    private List<String> scan(String dir, boolean recursive) {
        List<String> out = new ArrayList<>();
        if (dir == null || dir.trim().isEmpty()) return out;
        // A symlink can point at one of its own parents; without a visited set
        // the recursive listing would never end.
        scanInto(dir, recursive, out, new HashSet<>(), 0);
        return out;
    }

    private void scanInto(String dir, boolean recursive, List<String> out,
                          Set<String> visited, int depth) {
        if (stopRequested || dir == null || dir.trim().isEmpty() || depth > MAX_SCAN_DEPTH) return;
        String key;
        try {
            key = new File(dir).getCanonicalPath();
        } catch (IOException e) {
            key = new File(dir).getAbsolutePath();
        }
        if (!visited.add(key)) return;
        // listWithStat only works with an elevated backend (root/Shizuku) and
        // returns null otherwise — use plain File first so the feature works
        // for ordinary users, then fall back to the privileged listing.
        File[] entries = new File(dir).listFiles();
        // A directory that needs elevation can return an EMPTY array (not null)
        // to an unprivileged process — e.g. /Android/data. In that case the old
        // code never tried the privileged backend and reported "no files matched"
        // even though the folder is full (issue #3). Fall back on empty results
        // too whenever the path may need elevation.
        boolean emptyPlain = entries == null || entries.length == 0;
        if (emptyPlain) {
            File[] elevated = PrivilegeManager.Files.listWithStat(context, dir);
            if (elevated != null && elevated.length > 0) entries = elevated;
        }
        if (entries == null) return;
        for (File f : entries) {
            if (stopRequested) break;
            if (f == null) continue;
            String path = f.getAbsolutePath();
            // f.isDirectory() is unreliable for privileged listings; the
            // privilege API falls back to java.io.File when unprivileged.
            boolean isDir = f.isDirectory() || PrivilegeManager.Files.isDirectory(context, path);
            if (isDir) {
                // Never descend into our own recycle bin: re-running a
                // delete rule must not consume the files it just parked.
                if (".trash".equals(f.getName())) continue;
                if (recursive) scanInto(path, true, out, visited, depth + 1);
            } else {
                out.add(path);
            }
        }
    }

    /**
     * Resolve the destination path for a matched file, applying the rename
     * template and the selected conflict policy uniformly for every action.
     *
     * @return the destination plus a SKIP flag. A SKIP collision is no longer
     *         dropped here: the file stays in the preview (disabled) so the
     *         user can see it was matched, and apply() re-checks before writing.
     */
    private Dest resolveDest(String src, String name, int index, Set<String> claimedDest) {
        if (rule.action == OrganizerRule.Action.DELETE) {
            return new Dest(src, false); // no destination
        }

        String dest;
        if (rule.action == OrganizerRule.Action.RENAME) {
            String parent = new File(src).getParent() == null ? "" : new File(src).getParent();
            String renamed = applyTemplate(name, index);
            dest = parent.isEmpty() ? renamed : parent + File.separator + renamed;
        } else {
            // MOVE / COPY — targetDir may contain date/name templates, e.g.
            // "/sdcard/Pictures/{year}/{month}" to archive by modification date.
            String targetDir = rule.targetDir == null ? "" : rule.targetDir.trim();
            if (!targetDir.isEmpty()) targetDir = applyDirTemplate(targetDir, src, name, index);
            dest = targetDir.isEmpty() ? src : targetDir + File.separator + name;
        }

        // A target equal to the source is a no-op (RENAME template producing
        // the original name, or an empty targetDir); it is not a collision and
        // apply() will reject it as a same-path write.
        if (dest.equals(src)) return new Dest(dest, false);

        boolean claimed = claimedDest.contains(dest);
        boolean existed = PrivilegeManager.Files.exists(context, dest);
        if (!claimed && !existed) return new Dest(dest, false);

        switch (rule.conflict) {
            case SKIP:
                // Tell the user WHY this match is skipped: either two sources
                // mapped to the same target in this batch, or the target file
                // is already on disk. Both stay visible but disabled in preview.
                String reason = claimed
                        ? texts.get().skipNameClash()
                        : texts.get().skipExists();
                return new Dest(dest, true, reason);
            case AUTO_RENAME:
                String unique = uniquePath(dest, claimedDest);
                if (unique == null) {
                    return new Dest(dest, true,
                            texts.get().skipConflictLimit());
                }
                return new Dest(unique, false);
            case OVERWRITE:
            default:
                // prepareDest() deletes an existing target just before the write.
                return new Dest(dest, false);
        }
    }

    private String applyTemplate(String name, int index) {
        // Single source of truth: the editor's live preview calls the same
        // method, so what the user sees is exactly what gets executed.
        return OrganizerRule.renameFor(name, rule.renameTemplate, index);
    }

    /**
     * Expand date/name variables in a destination directory. Uses the source
     * file's modification time for {year}/{month}/{date} so photos and downloads
     * archive into their own date buckets. Any path separator produced by a
     * variable (e.g. {year}/{month}) is preserved; other variables are
     * sanitized to be path-safe.
     */
    private String applyDirTemplate(String template, String src, String name, int index) {
        if (template.indexOf('{') < 0) return template;
        long mtime = 0;
        try {
            mtime = PrivilegeManager.Files.getMtime(context, src);
        } catch (Throwable ignored) {
        }
        if (mtime <= 0) mtime = System.currentTimeMillis();
        Date dateValue = new Date(mtime);
        String year = new SimpleDateFormat("yyyy", Locale.getDefault()).format(dateValue);
        String month = new SimpleDateFormat("MM", Locale.getDefault()).format(dateValue);
        String date = new SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(dateValue);
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 && dot < name.length() - 1 ? name.substring(dot + 1) : "";
        return template.replace("{year}", year)
                .replace("{month}", month)
                .replace("{date}", date)
                .replace("{name}", pathSafe(base))
                .replace("{ext}", pathSafe(ext))
                .replace("{index}", String.valueOf(index));
    }

    /** Strip path separators and other unsafe chars from a name variable. */
    private static String pathSafe(String s) {
        if (s == null) return "";
        return s.replace('/', '_').replace('\\', '_')
                .replace('\n', ' ').replace('\r', ' ').trim();
    }

    private String uniquePath(String dest, Set<String> claimedDest) {
        File f = new File(dest);
        String parent = f.getParent() == null ? "" : f.getParent();
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        String base = dot > 0 ? n.substring(0, dot) : n;
        String ext = dot > 0 ? n.substring(dot) : "";
        for (int i = 1; i < 10000; i++) {
            String candidate = (parent.isEmpty() ? "" : parent + File.separator)
                    + base + "_" + i + ext;
            if (!claimedDest.contains(candidate)
                    && !PrivilegeManager.Files.exists(context, candidate)) {
                return candidate;
            }
        }
        // Every suffix taken. Returning the occupied path would let MOVE/COPY
        // clobber a file the user never agreed to overwrite, so signal "no
        // name available" and let the caller skip this plan.
        return null;
    }

    // ------------------------------------------------------------------
    // Action execution
    // ------------------------------------------------------------------

    /** @return true if a write was actually performed, false if the plan was skipped. */
    private boolean apply(Plan plan) throws Exception {
        // Source and destination can need different backends: e.g. moving from
        // /sdcard/Download (directly accessible) into /Android/data (elevated).
        // Judge each path on its own, otherwise every write to the target uses
        // the plain java.io path and silently fails when only the target needs
        // elevation.
        boolean srcElevated = PrivilegeManager.Files.needsElevated(context, plan.srcAbs);
        boolean destElevated = plan.destAbs == null ? srcElevated
                : PrivilegeManager.Files.needsElevated(context, plan.destAbs);
        if (rule.action == OrganizerRule.Action.DELETE) {
            if (rule.trashOnDelete) {
                // Recycle instead of erase: the file keeps its name inside a
                // ".trash" folder next to it, so a wrong run stays undoable.
                String trash = trashPathFor(plan.srcAbs);
                if (trash == null) {
                    log(String.format(texts.get().logConflictLimit(),
                            plan.displayName));
                    return false;
                }
                boolean trashElevated = PrivilegeManager.Files.needsElevated(context, trash);
                ensureParent(trash, trashElevated);
                log(String.format(texts.get().logTrash(), plan.displayName));
                PrivilegeManager.Files.move(context, plan.srcAbs, trash, srcElevated || trashElevated);
                return true;
            }
            log(String.format(texts.get().logDelete(), plan.displayName));
            PrivilegeManager.Files.delete(context, plan.srcAbs, srcElevated);
            return true;
        }
        // Never let MOVE/COPY/RENAME resolve onto the source itself; OVERWRITE
        // would otherwise delete the source before moving it.
        if (plan.destAbs == null || plan.destAbs.equals(plan.srcAbs)) {
            log(String.format(texts.get().logSame(), plan.displayName));
            return false;
        }
        // A SKIP-collision plan stays visible in preview but is disabled. Even
        // if the user re-checks it, never write over an occupied target.
        if (plan.skipReason != null) {
            log(String.format(texts.get().logSkip(), plan.displayName));
            return false;
        }
        // The preview can be stale: a destination may appear between the scan
        // and the run. Re-check the conflict policy on the effective path so
        // SKIP never overwrites an existing file.
        String dest = plan.destAbs;
        if (PrivilegeManager.Files.exists(context, dest)) {
            switch (rule.conflict) {
                case SKIP -> {
                    log(String.format(texts.get().logSkip(), plan.displayName));
                    return false;
                }
                case AUTO_RENAME -> {
                    String unique = uniquePath(dest, new HashSet<>());
                    if (unique == null) {
                        log(String.format(texts.get().logConflictLimit(),
                                plan.displayName));
                        return false;
                    }
                    dest = unique;
                }
                case OVERWRITE -> { /* prepareDest deletes the destination below */ }
            }
        }
        // A write touches both paths: elevate if either side needs it.
        boolean transferElevated = srcElevated || destElevated;
        prepareDest(dest, destElevated);
        switch (rule.action) {
            case MOVE -> {
                log(String.format(texts.get().logMove(), plan.displayName));
                PrivilegeManager.Files.move(context, plan.srcAbs, dest, transferElevated);
            }
            case COPY -> {
                log(String.format(texts.get().logCopy(), plan.displayName));
                PrivilegeManager.Files.copyFile(context, plan.srcAbs, dest, transferElevated);
            }
            case RENAME -> {
                log(String.format(texts.get().logRename(), plan.displayName));
                PrivilegeManager.Files.rename(context, plan.srcAbs, dest, transferElevated);
            }
        }
        return true;
    }

    private void prepareDest(String destAbs, boolean elevated) throws Exception {
        ensureParent(destAbs, elevated);
        if (PrivilegeManager.Files.exists(context, destAbs)
                && rule.conflict == OrganizerRule.Conflict.OVERWRITE) {
            PrivilegeManager.Files.delete(context, destAbs, elevated);
        }
    }

    private void ensureParent(String destAbs, boolean elevated) throws Exception {
        File parent = new File(destAbs).getParentFile();
        if (parent != null && !PrivilegeManager.Files.exists(context, parent.getAbsolutePath())) {
            PrivilegeManager.Files.mkdir(context, parent.getAbsolutePath(), elevated);
        }
    }

    /**
     * Path inside a ".trash" folder beside the source. Reuses the same
     * unique-path logic as AUTO_RENAME, so two files that share a name end up
     * as "report.pdf" and "report_1.pdf" instead of one overwriting the other.
     */
    private String trashPathFor(String srcAbs) {
        File parent = new File(srcAbs).getParentFile();
        String parentPath = parent == null ? "" : parent.getAbsolutePath();
        String trashDir = parentPath.isEmpty()
                ? ".trash" : parentPath + File.separator + ".trash";
        String name = new File(srcAbs).getName();
        return uniquePath(trashDir + File.separator + name, new HashSet<>());
    }

    private void log(String message) {
        main.post(() -> callback.onLog(message));
    }
}
