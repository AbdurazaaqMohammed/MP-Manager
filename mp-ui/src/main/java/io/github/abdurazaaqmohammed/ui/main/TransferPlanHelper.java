package io.github.abdurazaaqmohammed.ui.main;



import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.util.io.FileUtils;







import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


/** Static collection of planned transfer targets for shell confirmation dialogs. */
final class TransferPlanHelper {

    private final FileOperationsHelper host;

    TransferPlanHelper(FileOperationsHelper host) {
        this.host = host;
    }

    static List<String> collectPlanTargets(Map<Object, File> plan, boolean includeSources) {
        List<String> targets = new ArrayList<>();
        for (Map.Entry<Object, File> entry : plan.entrySet()) {
            File destination = entry.getValue();
            if (destination == null) continue;
            if (entry.getKey() instanceof File source
                    && io.github.abdurazaaqmohammed.util.io.RenameUtil.sameFile(source, destination)) continue;
            if (includeSources && entry.getKey() instanceof File src) {
                targets.add(src.getAbsolutePath());
            }
            targets.add(destination.getAbsolutePath());
        }
        return targets;
    }

    /**
     * Works out where every item should land before anything is written, so all
     * name conflicts in a multi-item copy can be shown in one dialog with a
     * choice that applies to all of them.
     *
     * @return source -> destination (null value means "skip"), or null when the
     *         user aborted the whole copy.
     */
    Map<Object, File> planCopies(List<Object> items, File destinationFolder, boolean useElevated)
            throws IOException {
        return planTransfers(items, destinationFolder, useElevated, false);
    }

    /**
     * Same conflict handling as {@link #planCopies} for moves, so a move offers
     * the identical replace / skip / keep-both choices a copy does.
     */
    Map<Object, File> planMoves(List<Object> items, File destinationFolder, boolean useElevated)
            throws IOException {
        return planTransfers(items, destinationFolder, useElevated, true);
    }

    Map<Object, File> planTransfers(List<Object> items, File destinationFolder,
                                           boolean useElevated, boolean isMove) throws IOException {
        int singleTitle = isMove ? R.string.move_conflict_title : R.string.copy_conflict_title;
        int allTitle = isMove ? R.string.move_conflict_title_all : R.string.copy_conflict_title_all;
        Map<Object, File> plan = new LinkedHashMap<>();
        List<CopyConflictDialog.Conflict> conflicts = new ArrayList<>();
        for (Object item : items) {
            if (item instanceof File f) {
                plan.put(f, null);
                File existing = new File(destinationFolder, f.getName());
                if (existsAt(destinationFolder, f, existing, useElevated)) {
                    conflicts.add(describeConflict(f, existing, destinationFolder, useElevated));
                } else {
                    plan.put(f, host.getUnusedDest(destinationFolder, f.getName(), useElevated));
                }
            } else if (item instanceof ZipEntryInfo z) {
                plan.put(z, null);
                File existing = new File(destinationFolder, z.getName());
                if (candidateExists(destinationFolder, z.getName(), existing, useElevated)) {
                    conflicts.add(describeZipConflict(z, existing, destinationFolder, useElevated));
                } else {
                    plan.put(z, host.getUnusedDest(destinationFolder, z.getName(), useElevated));
                }
            }
        }
        if (conflicts.isEmpty()) return plan;

        int bulkAction = -1;
        for (int i = 0; i < conflicts.size(); i++) {
            CopyConflictDialog.Conflict c = conflicts.get(i);
            int action;
            if (bulkAction >= 0) {
                action = bulkAction;
            } else {
                host.dismissActiveProgress();
                List<CopyConflictDialog.Conflict> remaining = conflicts.subList(i, conflicts.size());
                CopyConflictDialog.Decision decision = CopyConflictDialog.askConflict(
                        host.context, host.dialogUtil, singleTitle, allTitle, remaining,
                        () -> {
                            host.showActiveProgress(transferLabel(isMove, CopyMoveEntryHelper.summarizeItems(host, items)),
                                    isMove ? R.string.op_moving : R.string.op_copying);
                            // Cached by the worker before planning; measuring a
                            // root-only tree here would block the UI thread.
                            host.applyMeasure(host.measure.cachedMeasure(items));
                        });
                if (decision == null || decision.action == CopyConflictDialog.ACTION_CANCEL) return null;
                action = decision.action;
                if (decision.applyToAll) {
                    bulkAction = action;
                }
            }
            plan.put(c.source, resolveDestination(c, destinationFolder, action, useElevated));
        }
        return plan;
    }

    String transferLabel(boolean isMove, String items) {
        return isMove ? host.context.rss.getString(R.string.moving_f, items)
                : host.context.rss.getString(R.string.copying, items);
    }

    File resolveDestination(CopyConflictDialog.Conflict c, File destinationFolder,
                                    int action, boolean useElevated) {
        switch (action) {
            case CopyConflictDialog.ACTION_SKIP:
                return null;
            case CopyConflictDialog.ACTION_KEEP_BOTH:
                // Recompute so two conflicts in the same batch cannot both claim
                // the same numbered name.
                return new File(destinationFolder,
                        getDuplicateName(c.sourceName, destinationFolder, useElevated));
            case CopyConflictDialog.ACTION_REPLACE:
            default:
                return new File(destinationFolder, c.sourceName);
        }
    }

    CopyConflictDialog.Conflict describeConflict(File source, File existing,
                                                         File destinationFolder, boolean useElevated) {
        long sourceSize = -1, sourceTime = 0;
        try {
            sourceSize = source.length();
        } catch (Exception ignored) {
        }
        try {
            sourceTime = source.lastModified();
        } catch (Exception ignored) {
        }
        long existingSize = -1, existingTime = 0;
        try {
            existingSize = existing.length();
        } catch (Exception ignored) {
        }
        try {
            existingTime = existing.lastModified();
        } catch (Exception ignored) {
        }
        return new CopyConflictDialog.Conflict(source, source.getName(), sourceSize, sourceTime,
                existing.getName(), existingSize, existingTime,
                getDuplicateName(source.getName(), destinationFolder, useElevated));
    }

    CopyConflictDialog.Conflict describeZipConflict(ZipEntryInfo source, File existing,
                                                             File destinationFolder, boolean useElevated) {
        long sourceSize = -1, sourceTime = 0;
        try {
            sourceSize = source.getSize();
        } catch (Exception ignored) {
        }
        try {
            sourceTime = source.getLastModified();
        } catch (Exception ignored) {
        }
        long existingSize = -1, existingTime = 0;
        try {
            existingSize = existing.length();
        } catch (Exception ignored) {
        }
        try {
            existingTime = existing.lastModified();
        } catch (Exception ignored) {
        }
        return new CopyConflictDialog.Conflict(source, source.getName(), sourceSize, sourceTime,
                existing.getName(), existingSize, existingTime,
                getDuplicateName(source.getName(), destinationFolder, useElevated));
    }

    boolean candidateExists(File destinationFolder, String name, File candidate, boolean useElevated) {
        try {
            if (candidate.exists()) return true;
        } catch (Exception ignored) {
        }
        if (useElevated) {
            try {
                return host.dirHasEntry(destinationFolder, name);
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    /** True when the natural destination name is already taken (or is the source itself). */
    boolean existsAt(File destinationFolder, File source, File candidate, boolean useElevated) {
        if (isSameDirectory(source, destinationFolder)) return true;
        return candidateExists(destinationFolder, source.getName(), candidate, useElevated);
    }

    boolean isSameDirectory(File file, File destinationFolder) {
        File parent = file.getParentFile();
        if (parent == null || destinationFolder == null) return false;
        try {
            return parent.getCanonicalPath().equals(destinationFolder.getCanonicalPath());
        } catch (IOException e) {
            return parent.getAbsolutePath().equals(destinationFolder.getAbsolutePath());
        }
    }

    String getDuplicateName(String fileName, File destinationFolder) {
        return getDuplicateName(fileName, destinationFolder, PrivilegeManager.Files.fileOpsOn(host.context));
    }

    String getDuplicateName(String fileName, File destinationFolder, boolean useElevated) {
        String unique = FileUtils.getUnusedName(fileName, conflictStyle(), candidate -> {
            if (useElevated) {
                try {
                    return host.dirHasEntry(destinationFolder, candidate);
                } catch (Exception ignored) {
                    // fall through to the plain test
                }
            }
            return new File(destinationFolder, candidate).exists();
        });
        return unique;
    }

    /** Reads the files-settings naming style for duplicate operations. */
    FileUtils.ConflictStyle conflictStyle() {
        String saved = host.uiPrefs().conflictNamingStyle();
        if (UiPrefsPort.CONFLICT_NAMING_PAREN.equals(saved)) return FileUtils.ConflictStyle.PAREN;
        if (UiPrefsPort.CONFLICT_NAMING_TIMESTAMP.equals(saved)) return FileUtils.ConflictStyle.TIMESTAMP;
        return FileUtils.ConflictStyle.UNDERSCORE;
    }
}
