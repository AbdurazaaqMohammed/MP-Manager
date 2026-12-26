package io.github.abdurazaaqmohammed.data.editor.dex;

import java.io.File;
import java.util.Objects;

/**
 * Workspace layout rooted at one directory.
 * Mirrors the ClassTree file placement: the DEX file sits in the
 * workspace root, and deletedclasses.json sits next to it.
 */
public final class RootedDexWorkspaceLayout implements DexWorkspaceLayout {

    private final File root;

    public RootedDexWorkspaceLayout(File root) {
        this.root = Objects.requireNonNull(root, "root");
    }

    @Override
    public File dexFile(String dexFileName) {
        return new File(root, dexFileName);
    }

    @Override
    public File deletedClassesJson() {
        return new File(root, "deletedclasses.json");
    }
}
