package io.github.abdu.feature.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import io.github.abdu.feature.apk.FolderCompiler;

public class FolderCompilerTest {

    @Test
    public void folderKindsByName() throws Exception {
        File root = Files.createTempDirectory("folder-compile").toFile();
        try {
            File res = mkdir(root, "res");
            File resources = mkdir(root, "resources");
            File smali = mkdir(root, "smali");
            File smaliClasses2 = mkdir(root, "smali_classes2");
            File other = mkdir(root, "values");

            assertEquals(FolderCompiler.Kind.RESOURCES, FolderCompiler.kindOf(res));
            assertEquals(FolderCompiler.Kind.RESOURCES, FolderCompiler.kindOf(resources));
            assertEquals(FolderCompiler.Kind.SMALI, FolderCompiler.kindOf(smali));
            assertEquals(FolderCompiler.Kind.SMALI, FolderCompiler.kindOf(smaliClasses2));
            assertNull(FolderCompiler.kindOf(other));
            assertNull(FolderCompiler.kindOf(new File(root, "missing")));
            assertTrue(FolderCompiler.isResourceFolder(resources));
            assertTrue(FolderCompiler.isSmaliFolder(smaliClasses2));
            assertFalse(FolderCompiler.isSmaliFolder(res));
        } finally {
            deleteTree(root);
        }
    }

    @Test
    public void dexNamesBySmaliFolder() {
        assertEquals("classes.dex", FolderCompiler.dexNameFor("smali"));
        assertEquals("classes2.dex", FolderCompiler.dexNameFor("smali_classes2"));
        assertEquals("classes12.dex", FolderCompiler.dexNameFor("smali_classes12"));
    }

    @Test
    public void manifestSearchWalksUpFromNestedRes() throws Exception {
        File root = Files.createTempDirectory("folder-compile-manifest").toFile();
        try {
            File manifest = new File(root, "AndroidManifest.xml");
            assertTrue(manifest.createNewFile());
            File res = new File(root, "resources/package_1/res");
            assertTrue(res.mkdirs());
            assertEquals(manifest, FolderCompiler.findManifest(res));
            File smali = new File(root, "smali");
            assertTrue(smali.mkdirs());
            assertEquals(manifest, FolderCompiler.findManifest(smali));
        } finally {
            deleteTree(root);
        }
    }

    @Test
    public void resolveCompileResDirPrefersNestedPackageRes() throws Exception {
        File root = Files.createTempDirectory("folder-compile-resdir").toFile();
        try {
            File nested = new File(root, "resources/package_1/res");
            assertTrue(nested.mkdirs());
            assertEquals(nested, FolderCompiler.resolveCompileResDir(new File(root, "resources")));
            File plainRes = mkdir(root, "res");
            assertEquals(plainRes, FolderCompiler.resolveCompileResDir(plainRes));
        } finally {
            deleteTree(root);
        }
    }

    private static File mkdir(File parent, String name) {
        File dir = new File(parent, name);
        assertTrue(dir.mkdirs() || dir.isDirectory());
        return dir;
    }

    private static void deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        file.delete();
    }
}
