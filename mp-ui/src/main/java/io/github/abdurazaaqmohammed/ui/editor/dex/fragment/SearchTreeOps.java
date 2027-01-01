package io.github.abdurazaaqmohammed.ui.editor.dex.fragment;

import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Search-result tree structure operations.
 * Extracted from SearchFragment. W-13 pass 1.
 */
final class SearchTreeOps {

    private SearchTreeOps() {
    }

    static List<TreeNode> buildSearchTreeStructure(List<TreeNode> classNodes) {
        Map<String, TreeNode> packageMap = new HashMap<>(); List<TreeNode> roots = new ArrayList<>();
        for (TreeNode classNode : classNodes) {
            String fullName = classNode.getFullName();
            String pkgName = fullName.contains("/") ? fullName.substring(0, fullName.lastIndexOf('/')) : "";
            if (pkgName.isEmpty()) {
                roots.add(classNode);
            } else {
                TreeNode pkgNode = packageMap.get(pkgName);
                if (pkgNode == null) {
                    pkgNode = new TreeNode(pkgName.replace('/', '.'), pkgName, 0, true); pkgNode.setExpanded(true); packageMap.put(pkgName, pkgNode); roots.add(pkgNode);
                }
                pkgNode.addChild(classNode);
            }
        }
        for (TreeNode root : roots) sortSearchTreeChildren(root);
        return roots;
    }

    static void sortSearchTreeChildren(TreeNode node) {
        if (node.isDirectory()) {
            Collections.sort(node.getChildren(), (n1, n2) -> {
                if (n1.isDirectory() != n2.isDirectory()) return n1.isDirectory() ? -1 : 1;
                return n1.getName().compareTo(n2.getName());
            });
            for (TreeNode child : node.getChildren()) sortSearchTreeChildren(child);
        }
    }
}