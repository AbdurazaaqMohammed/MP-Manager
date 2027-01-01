package io.github.abdurazaaqmohammed.domain.io;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure rename conflict resolution extracted from util/io/RenameUtil.java.
 * Body moved verbatim; see the method's origin citation.
 */
public class RenameConflicts {

    /**
     * Moved verbatim from util/io/RenameUtil.java:317-350 (row 5), renamed
     * resolveConflicts -> resolve. Mutates newName/noop/error; parent.listFiles
     * at origin :330 (java.io.File allowed per card).
     */
    public static void resolve(List<RenamePlan> plans) {
        Set<String> originalNames = new HashSet<>();
        Set<String> used = new HashSet<>();
        File parent = null;
        for (RenamePlan p : plans) {
            originalNames.add(p.originalName);
            if (p.item instanceof File) parent = ((File) p.item).getParentFile();
            // Untouched files are never staged by the worker. Reserve their
            // destinations before assigning any names, regardless of row order.
            p.noop = p.originalName.equals(p.newName);
            if (p.noop) used.add(p.originalName);
        }
        Set<String> existing = new HashSet<>();
        File[] files = parent == null ? null : parent.listFiles();
        if (files != null) for (File f : files) existing.add(f.getName());
        for (RenamePlan p : plans) {
            String name = p.newName;
            if (name == null || name.isEmpty() || name.equals(".") || name.equals("..")
                    || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0 || name.indexOf('\0') >= 0) {
                p.error = "Invalid file name";
                continue;
            }
            if (p.noop) continue;
            String candidate = name;
            int counter = 1;
            while (used.contains(candidate) || (existing.contains(candidate) && !originalNames.contains(candidate))) {
                candidate = name + " (" + counter + ")";
                counter++;
            }
            used.add(candidate);
            if (!candidate.equals(name)) p.newName = candidate;
            p.noop = candidate.equals(p.originalName);
        }
    }
}