package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.reandroid.apkeditor.compile.BuildOptions;

import java.io.File;
import java.io.IOException;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import io.github.abdu.domain.apk.ApkBuildTypeDetector;

/**
 * Bake cases for ApkBuildTypeDetector (W3-1c, W3a.md test table).
 * Inputs mirror the real call sites: MainActivity pane file lists for
 * the File[] overload and the MainFilesRowMenuHelper folder for the
 * File overload.
 */
public class ApkBuildTypeDetectorTest {

    @Rule
    public final TemporaryFolder tempFolder = new TemporaryFolder();

    // --- detectDecompiledApkBuildType(File[]) ---

    @Test
    public void nullAndEmptyArray() {
        assertNull(ApkBuildTypeDetector.detectDecompiledApkBuildType((File[]) null));
        assertNull(ApkBuildTypeDetector.detectDecompiledApkBuildType(new File[0]));
    }

    @Test
    public void jsonManifestOnly() {
        assertEquals(BuildOptions.TYPE_JSON, ApkBuildTypeDetector.detectDecompiledApkBuildType(
                new File[] { new File("AndroidManifest.xml.json") }));
    }

    @Test
    public void binManifestWithArsc() {
        assertEquals(BuildOptions.TYPE_RAW, ApkBuildTypeDetector.detectDecompiledApkBuildType(
                new File[] { new File("AndroidManifest.xml.bin"), new File("resources.arsc") }));
    }

    @Test
    public void binManifestWithResourcesDir() {
        assertEquals(BuildOptions.TYPE_XML, ApkBuildTypeDetector.detectDecompiledApkBuildType(
                new File[] { new File("AndroidManifest.xml.bin"), new File("resources") }));
    }

    @Test
    public void binManifestWithUncompressedJson() {
        assertEquals(BuildOptions.TYPE_RAW, ApkBuildTypeDetector.detectDecompiledApkBuildType(
                new File[] { new File("AndroidManifest.xml.bin"),
                        new File("uncompressed-files.json") }));
    }

    @Test
    public void binManifestWithSmaliClasses() {
        assertEquals(BuildOptions.TYPE_RAW, ApkBuildTypeDetector.detectDecompiledApkBuildType(
                new File[] { new File("AndroidManifest.xml.bin"), new File("smali_classes2") }));
    }

    @Test
    public void binManifestOnly() {
        assertNull(ApkBuildTypeDetector.detectDecompiledApkBuildType(
                new File[] { new File("AndroidManifest.xml.bin") }));
    }

    @Test
    public void xmlResourcesAndUncompressed() {
        assertEquals(BuildOptions.TYPE_XML, ApkBuildTypeDetector.detectDecompiledApkBuildType(
                new File[] { new File("AndroidManifest.xml"), new File("resources"),
                        new File("uncompressed-files.json") }));
    }

    @Test
    public void xmlNoCodeDir() {
        assertNull(ApkBuildTypeDetector.detectDecompiledApkBuildType(
                new File[] { new File("AndroidManifest.xml"), new File("res") }));
    }

    @Test
    public void xmlCodeAndRes() {
        assertEquals(BuildOptions.TYPE_XML, ApkBuildTypeDetector.detectDecompiledApkBuildType(
                new File[] { new File("AndroidManifest.xml"), new File("smali"),
                        new File("res") }));
    }

    @Test
    public void xmlCodeAndArsc() {
        assertEquals(BuildOptions.TYPE_RAW, ApkBuildTypeDetector.detectDecompiledApkBuildType(
                new File[] { new File("AndroidManifest.xml"), new File("classes.dex"),
                        new File("resources.arsc") }));
    }

    @Test
    public void xmlCodeOnly() {
        assertNull(ApkBuildTypeDetector.detectDecompiledApkBuildType(
                new File[] { new File("AndroidManifest.xml"), new File("dex") }));
    }

    @Test
    public void nullElementIgnored() {
        assertEquals(BuildOptions.TYPE_JSON, ApkBuildTypeDetector.detectDecompiledApkBuildType(
                new File[] { null, new File("AndroidManifest.xml.json") }));
    }

    // --- detectDecompiledApkBuildType(File) ---

    @Test
    public void folderJsonManifest() throws IOException {
        File folder = tempFolder.newFolder("jsonManifest");
        assertTrue(new File(folder, "AndroidManifest.xml.json").createNewFile());
        assertEquals(BuildOptions.TYPE_JSON,
                ApkBuildTypeDetector.detectDecompiledApkBuildType(folder));
    }

    @Test
    public void nullAndNotDirectory() throws IOException {
        File regular = tempFolder.newFile("regular.txt");
        assertNull(ApkBuildTypeDetector.detectDecompiledApkBuildType((File) null));
        assertNull(ApkBuildTypeDetector.detectDecompiledApkBuildType(regular));
    }

    @Test
    public void emptyFolder() throws IOException {
        assertNull(ApkBuildTypeDetector.detectDecompiledApkBuildType(tempFolder.newFolder("empty")));
    }

    @Test
    public void binManifestSmaliClassesDir() throws IOException {
        File folder = tempFolder.newFolder("binSmaliClasses");
        assertTrue(new File(folder, "AndroidManifest.xml.bin").createNewFile());
        assertTrue(new File(folder, "smali_classes3").mkdirs());
        assertEquals(BuildOptions.TYPE_RAW,
                ApkBuildTypeDetector.detectDecompiledApkBuildType(folder));
    }

    @Test
    public void xmlCodeResDirs() throws IOException {
        File folder = tempFolder.newFolder("xmlCodeRes");
        assertTrue(new File(folder, "AndroidManifest.xml").createNewFile());
        assertTrue(new File(folder, "dex").mkdirs());
        assertTrue(new File(folder, "res").mkdirs());
        assertEquals(BuildOptions.TYPE_XML,
                ApkBuildTypeDetector.detectDecompiledApkBuildType(folder));
    }

    @Test
    public void xmlCodeArsc() throws IOException {
        File folder = tempFolder.newFolder("xmlCodeArsc");
        assertTrue(new File(folder, "AndroidManifest.xml").createNewFile());
        assertTrue(new File(folder, "classes.dex").createNewFile());
        assertTrue(new File(folder, "resources.arsc").createNewFile());
        assertEquals(BuildOptions.TYPE_RAW,
                ApkBuildTypeDetector.detectDecompiledApkBuildType(folder));
    }

    @Test
    public void notReadable() throws IOException {
        Assume.assumeTrue("setReadable(false) is a no-op for root",
                !"root".equals(System.getProperty("user.name")));
        File folder = tempFolder.newFolder("notReadable");
        assertTrue(new File(folder, "AndroidManifest.xml").createNewFile());
        assertTrue(folder.setReadable(false));
        assertNull(ApkBuildTypeDetector.detectDecompiledApkBuildType(folder));
    }
}