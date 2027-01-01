package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import java.util.List;
import java.util.Set;
import java.util.HashSet;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;

/** Stores tree expansion paths during rename operations. */
public final class DexTreeExpansionSupport {
    private DexTreeExpansionSupport() {}

    public static void collectExpandedPaths(List<TreeNode> nodes, Set<String> out) {
        if (nodes == null) return;
        for (TreeNode n : nodes) {
            if (n.isDirectory() && n.isExpanded()) {
                out.add(n.getFullName());
            }
            if (!n.getChildren().isEmpty()) {
                collectExpandedPaths(n.getChildren(), out);
            }
        }
    }

    public static Set<String> remapExpandedPaths(Set<String> expanded,
                                                  String oldSlash,
                                                  String newSlash,
                                                  boolean isPackage) {
        Set<String> out = new HashSet<>();
        if (!isPackage) {
            out.addAll(expanded);
            return out;
        }
        String prefix = oldSlash + "/";
        for (String p : expanded) {
            if (p.equals(oldSlash)) {
                out.add(newSlash);
            } else if (p.startsWith(prefix)) {
                out.add(newSlash + p.substring(oldSlash.length()));
            } else {
                out.add(p);
            }
        }
        return out;
    }

    public static void addAncestorPaths(Set<String> out, String slashPath) {
        int idx = 0;
        while ((idx = slashPath.indexOf('/', idx)) != -1) {
            out.add(slashPath.substring(0, idx));
            idx++;
        }
    }

    public static void restoreExpandedPaths(List<TreeNode> nodes, Set<String> expanded) {
        if (nodes == null || expanded.isEmpty()) return;
        for (TreeNode n : nodes) {
            if (n.isDirectory() && expanded.contains(n.getFullName())) {
                n.setExpanded(true);
            }
            if (!n.getChildren().isEmpty()) {
                restoreExpandedPaths(n.getChildren(), expanded);
            }
        }
    }
}
