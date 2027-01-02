package io.github.abdu.ui.editor.dex.fragment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import io.github.abdu.ui.editor.dex.model.TreeNode;
import io.github.abdu.ui.editor.dex.fragment.SearchFragment;

public class SearchTreeStructureTest {
    @Test
    public void rootlessClassNameWithoutSlashRemainsARoot() {
        TreeNode rootClass = node("Root", "Root", false);

        List<TreeNode> roots = SearchFragment.buildSearchTreeStructure(List.of(rootClass));

        assertEquals(1, roots.size());
        assertEquals(rootClass, roots.get(0));
        assertEquals("Root", roots.get(0).getName());
        assertTrue(roots.get(0).getChildren().isEmpty());
    }

    @Test
    public void classesInSamePackageShareOneExpandedPackageNode() {
        TreeNode alpha = node("Alpha", "com/example/Alpha", false);
        TreeNode beta = node("Beta", "com/example/Beta", false);

        List<TreeNode> roots = SearchFragment.buildSearchTreeStructure(List.of(beta, alpha));

        assertEquals(1, roots.size());
        TreeNode packageNode = roots.get(0);
        assertEquals("com.example", packageNode.getName());
        assertEquals("com/example", packageNode.getFullName());
        assertTrue(packageNode.isDirectory());
        assertTrue(packageNode.isExpanded());
        assertEquals(List.of("Alpha", "Beta"), sortedClassNames(packageNode));
        assertTrue(packageNode.getChildren().contains(alpha));
        assertTrue(packageNode.getChildren().contains(beta));
    }

    @Test
    public void differentAndNestedPackagesUseTheirOwnPackageNodes() {
        TreeNode app = node("App", "org/App", false);
        TreeNode deep = node("Deep", "org/lib/nested/Deep", false);
        TreeNode only = node("Only", "other/Only", false);

        List<TreeNode> roots = SearchFragment.buildSearchTreeStructure(List.of(app, deep, only));

        assertEquals(3, roots.size());
        assertEquals("org", roots.get(0).getName());
        assertEquals("org.lib.nested", roots.get(1).getName());
        assertEquals("other", roots.get(2).getName());
        assertEquals(List.of(app), packageNode(roots, "org").getChildren());
        assertEquals(List.of(deep), packageNode(roots, "org/lib/nested").getChildren());
        assertEquals(List.of(only), packageNode(roots, "other").getChildren());
    }

    @Test
    public void sortingPutsDirectoriesBeforeFilesAndSortsNames() {
        TreeNode zeta = node("zeta", "demo/zeta", false);
        TreeNode alphaFile = node("alphaFile", "demo/alphaFile", false);
        TreeNode betaDirectory = node("BetaDirectory", "demo/BetaDirectory", true);

        List<TreeNode> roots = SearchFragment.buildSearchTreeStructure(
                List.of(zeta, alphaFile, betaDirectory));

        assertEquals(1, roots.size());
        assertEquals(List.of(betaDirectory, alphaFile, zeta), roots.get(0).getChildren());
    }

    @Test
    public void buildDoesNotChangeInputListOrder() {
        TreeNode alpha = node("Alpha", "com/example/Alpha", false);
        TreeNode beta = node("Beta", "com/other/Beta", false);
        List<TreeNode> input = new ArrayList<>(List.of(beta, alpha));
        List<TreeNode> expected = new ArrayList<>(input);

        SearchFragment.buildSearchTreeStructure(input);

        assertEquals(expected, input);
    }

    private static TreeNode node(String name, String fullName, boolean directory) {
        return new TreeNode(name, fullName, 0, directory);
    }

    private static List<String> sortedClassNames(TreeNode packageNode) {
        List<String> names = new ArrayList<>();
        for (TreeNode child : packageNode.getChildren()) names.add(child.getName());
        return names;
    }

    private static TreeNode packageNode(List<TreeNode> roots, String fullName) {
        for (TreeNode root : roots) {
            if (fullName.equals(root.getFullName())) return root;
        }
        throw new AssertionError("Missing package node: " + fullName);
    }
}