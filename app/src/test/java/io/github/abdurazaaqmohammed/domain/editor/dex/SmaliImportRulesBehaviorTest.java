package io.github.abdurazaaqmohammed.domain.editor.dex;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Behavior tests for {@link SmaliImportRules}. These tests validate
 * the pure domain rules in isolation from any UI or business code.
 */
public class SmaliImportRulesBehaviorTest {

    // --- Smali suffix detection behavior ---

    @Test
    public void isSmaliFile_accepts_lower_and_upper_suffixes() {
        assertTrue(SmaliImportRules.defaultInstance.isSmaliFile("Main.smali"));
        assertTrue(SmaliImportRules.defaultInstance.isSmaliFile("Main.SMALI"));
        assertTrue(SmaliImportRules.defaultInstance.isSmaliFile("Main.SmAlI"));
        assertTrue(SmaliImportRules.defaultInstance.isSmaliFile("com/example/Main.smali"));
        assertFalse(SmaliImportRules.defaultInstance.isSmaliFile("Main.txt"));
        assertFalse(SmaliImportRules.defaultInstance.isSmaliFile("Main.smali.bak"));
        assertFalse(SmaliImportRules.defaultInstance.isSmaliFile(null));
        assertFalse(SmaliImportRules.defaultInstance.isSmaliFile(""));
    }

    // --- Archive suffix detection behavior ---

    @Test
    public void isArchiveFile_accepts_zip_apk_and_jar_suffixes() {
        assertTrue(SmaliImportRules.defaultInstance.isArchiveFile("app.zip"));
        assertTrue(SmaliImportRules.defaultInstance.isArchiveFile("app.ZIP"));
        assertTrue(SmaliImportRules.defaultInstance.isArchiveFile("classes.apk"));
        assertTrue(SmaliImportRules.defaultInstance.isArchiveFile("classes.APK"));
        assertTrue(SmaliImportRules.defaultInstance.isArchiveFile("classes.jar"));
        assertTrue(SmaliImportRules.defaultInstance.isArchiveFile("classes.JAR"));
        assertFalse(SmaliImportRules.defaultInstance.isArchiveFile("app.smali"));
        assertFalse(SmaliImportRules.defaultInstance.isArchiveFile("app.zipx"));
        assertFalse(SmaliImportRules.defaultInstance.isArchiveFile(null));
        assertFalse(SmaliImportRules.defaultInstance.isArchiveFile(""));
    }

    // --- Package name cleanup behavior ---

    @Test
    public void cleanPackage_null_becomes_empty_and_strips_slashes_and_whitespace() {
        assertEquals("", SmaliImportRules.defaultInstance.cleanPackage(null));
        assertEquals("", SmaliImportRules.defaultInstance.cleanPackage(""));
        assertEquals("com.example", SmaliImportRules.defaultInstance.cleanPackage("/com.example/"));
        assertEquals("com.example", SmaliImportRules.defaultInstance.cleanPackage("  com.example  "));
        assertEquals("com.example", SmaliImportRules.defaultInstance.cleanPackage("//  com.example  //"));
        assertEquals("a", SmaliImportRules.defaultInstance.cleanPackage("///a///"));
        assertEquals("", SmaliImportRules.defaultInstance.cleanPackage("///"));
    }

    // --- Target path construction behavior ---

    @Test
    public void buildTargetPath_converts_dot_package_to_slash_path() {
        assertEquals("com/example/Main",
                SmaliImportRules.defaultInstance.buildTargetPath("com.example", "Main"));
        assertEquals("a/b/sub/Main",
                SmaliImportRules.defaultInstance.buildTargetPath("a.b", "sub/Main"));
        assertEquals("Main",
                SmaliImportRules.defaultInstance.buildTargetPath("", "Main"));
        assertEquals("Main",
                SmaliImportRules.defaultInstance.buildTargetPath(null, "Main"));
        assertNull(
                SmaliImportRules.defaultInstance.buildTargetPath("com.example", null));
        assertNull(
                SmaliImportRules.defaultInstance.buildTargetPath("", null));
    }

    // --- Descriptor shell boundary behavior ---

    @Test
    public void buildTypeDescriptor_wraps_path_and_isDexTypeDescriptor_validates_shell() {
        assertEquals("Lcom/example/Main;",
                SmaliImportRules.defaultInstance.buildTypeDescriptor("com/example/Main"));
        assertEquals("La0;",
                SmaliImportRules.defaultInstance.buildTypeDescriptor("a0"));
        assertEquals("L;",
                SmaliImportRules.defaultInstance.buildTypeDescriptor(""));
        assertNull(
                SmaliImportRules.defaultInstance.buildTypeDescriptor(null));

        assertTrue(
                SmaliImportRules.defaultInstance.isDexTypeDescriptor("Lcom/example/Main;"));
        assertTrue(
                SmaliImportRules.defaultInstance.isDexTypeDescriptor("L;"));
        assertFalse(
                SmaliImportRules.defaultInstance.isDexTypeDescriptor("com/example/Main;"));
        assertFalse(
                SmaliImportRules.defaultInstance.isDexTypeDescriptor("Lcom/example/Main"));
        assertFalse(
                SmaliImportRules.defaultInstance.isDexTypeDescriptor(""));
        assertFalse(
                SmaliImportRules.defaultInstance.isDexTypeDescriptor(null));
    }
}
