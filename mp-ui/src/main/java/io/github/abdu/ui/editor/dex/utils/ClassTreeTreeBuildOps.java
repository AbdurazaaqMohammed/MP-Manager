package io.github.abdu.ui.editor.dex.utils;

import io.github.abdu.ui.editor.dex.model.TreeNode;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

// ClassTree tree build, clear, and file read/save bodies. Bodies move verbatim from ClassTree.
public final class ClassTreeTreeBuildOps {

    public static List<TreeNode> buildFullTree(ClassTree host) {
        List<String> sortedKeys = new ArrayList<>(host.classMap.keySet());
        Collections.sort(sortedKeys);
        return buildTreeFrom(host, sortedKeys);
    }

    public static Map<String, String> getPendingSmaliMap(ClassTree host) {
        return host.pendingSmaliMap;
    }

    public static List<TreeNode> buildEditedFullTree(ClassTree host) {
        List<String> editedClasses = new ArrayList<>();
        for (HashSet<String> classes : host.editedClassMap.values()) {
            editedClasses.addAll(classes);
        }
        Collections.sort(editedClasses);
        return buildTreeFrom(host, editedClasses);
    }

    /** Builds a package tree from sorted class type names. */
    public static List<TreeNode> buildTreeFrom(ClassTree host, List<String> sortedKeys) {
        Map<String, TreeNode> allNodes = new HashMap<>();
        List<TreeNode> roots = new ArrayList<>();

        for (String type : sortedKeys) {
            String[] parts = type.split("/");
            TreeNode parent = null;
            String pathStr = "";

            for (int i = 0; i < parts.length; i++) {
                String part = parts[i];
                pathStr = pathStr.isEmpty() ? part : pathStr + "/" + part;
                boolean isLast = (i == parts.length - 1);

                TreeNode node = allNodes.get(pathStr);
                if (node == null) {
                    node = new TreeNode(part, pathStr, i, !isLast);
                    allNodes.put(pathStr, node);
                    if (parent == null) {
                        roots.add(node);
                    } else {
                        parent.addChild(node);
                    }
                } else {
                    if (!isLast) {
                        node.setDirectory(true);
                    }
                }
                parent = node;
            }
        }
        sortNodes(host, roots);
        compactTree(host, roots);
        return roots;
    }

    public static void sortNodes(ClassTree host, List<TreeNode> nodes) {
        Collections.sort(nodes, (a, b) -> {
            if (a.isDirectory() != b.isDirectory()) {
                return a.isDirectory() ? -1 : 1;
            }
            return a.getName().compareToIgnoreCase(b.getName());
        });
        for (TreeNode node : nodes) {
            if (!node.getChildren().isEmpty()) {
                sortNodes(host, node.getChildren());
            }
        }
    }

    public static void compactTree(ClassTree host, List<TreeNode> nodes) {
        for (TreeNode node : nodes) {
            if (node.isDirectory()) {
                List<TreeNode> children = node.getChildren();
                while (children.size() == 1 && children.get(0).isDirectory()) {
                    TreeNode singleChild = children.get(0);
                    node.setName(node.getName() + "." + singleChild.getName());
                    node.setFullName(singleChild.getFullName());
                    node.setChildren(singleChild.getChildren());
                    children = node.getChildren();
                }
                compactTree(host, children);
            }
        }
    }

    public static void clearAll(ClassTree host) {
        host.closed = true;
        host.autoSaveEnabled = false;
        try {
            host.autoSaveExecutor.shutdownNow();
        } catch (Exception ignored) {
        }
        synchronized (host.saveCoordinator) {
            host.foregroundWaiting = false;
            if (host.classMap != null) host.classMap.clear();
            host.classMap = null;
            host.path = null;
            host.dexFile = null;
            host.curClassDef = null;
            host.tree = null;
            host.curFile = null;
            host.pureSmaliCache.clear();
            host.classDefIndex.clear();
            host.dexFileByName.clear();
            host.pendingSmaliMap.clear();
            host.editedClassMap.clear();
            host.deletedClassJson.clear();
            host.classDefList.clear();
            host.autosavedDexes.clear();
            // The session owner deletes workDir after releasing its file leases.
        }
    }

    public static byte[] read(ClassTree host, String fileName) throws IOException {
        FileInputStream fis = new FileInputStream(fileName);
        try {
            long len = fis.getChannel().size();
            byte[] out = new byte[(int) len];
            int off = 0;
            while (off < len) {
                int r = fis.read(out, off, (int) (len - off));
                if (r < 0) break;
                off += r;
            }
            if (off == len) return out;
            return Arrays.copyOf(out, off);
        } finally {
            fis.close();
        }
    }

    public static void saveFile(ClassTree host, byte[] bfile, String filePath) throws Exception {
        File file = new File(filePath);
        File dir = file.getParentFile();
        if (dir != null && !dir.exists()) {
            dir.mkdirs();
        }

        FileOutputStream fos = new FileOutputStream(file);
        BufferedOutputStream bos = new BufferedOutputStream(fos);
        bos.write(bfile);
        bos.close();
    }

    public static int getOpenedDexVersion(ClassTree host) {
        return host.dexVersion;
    }
}
