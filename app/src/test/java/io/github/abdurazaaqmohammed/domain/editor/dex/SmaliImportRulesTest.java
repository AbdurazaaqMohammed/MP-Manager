package io.github.abdurazaaqmohammed.domain.editor.dex;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Unit tests for {@link SmaliImportRules}. JUnit4 only. */
public class SmaliImportRulesTest {

    // --- isSmaliFile ---

    @Test
    public void isSmaliFile_acceptsPlainSuffix() {
        assertTrue(SmaliImportRules.defaultInstance.isSmaliFile("Hello.smali"));
        assertTrue(SmaliImportRules.defaultInstance.isSmaliFile("com/a/b/Hello.smali"));
    }

    @Test
    public void isSmaliFile_isCaseInsensitive() {
        assertTrue(SmaliImportRules.defaultInstance.isSmaliFile("HELLO.SMALI"));
        assertTrue(SmaliImportRules.defaultInstance.isSmaliFile("Hello.SmAlI"));
    }

    @Test
    public void isSmaliFile_rejectsWrongSuffix() {
        assertFalse(SmaliImportRules.defaultInstance.isSmaliFile("Hello.txt"));
        assertFalse(SmaliImportRules.defaultInstance.isSmaliFile("smali"));
        assertFalse(SmaliImportRules.defaultInstance.isSmaliFile("Hello.smali2"));
        assertFalse(SmaliImportRules.defaultInstance.isSmaliFile("Hello.smali.bak"));
    }

    @Test
    public void isSmaliFile_nullAndEmpty() {
        assertFalse(SmaliImportRules.defaultInstance.isSmaliFile(null));
        assertFalse(SmaliImportRules.defaultInstance.isSmaliFile(""));
    }

    // --- isArchiveFile ---

    @Test
    public void isArchiveFile_acceptsThreeSuffixes() {
        assertTrue(SmaliImportRules.defaultInstance.isArchiveFile("app.zip"));
        assertTrue(SmaliImportRules.defaultInstance.isArchiveFile("app.apk"));
        assertTrue(SmaliImportRules.defaultInstance.isArchiveFile("classes.jar"));
    }

    @Test
    public void isArchiveFile_isCaseInsensitive() {
        assertTrue(SmaliImportRules.defaultInstance.isArchiveFile("APP.ZIP"));
        assertTrue(SmaliImportRules.defaultInstance.isArchiveFile("app.Apk"));
    }

    @Test
    public void isArchiveFile_rejectsWrongNames() {
        assertFalse(SmaliImportRules.defaultInstance.isArchiveFile("a.smali"));
        assertFalse(SmaliImportRules.defaultInstance.isArchiveFile("a.txt"));
        assertFalse(SmaliImportRules.defaultInstance.isArchiveFile("a.zipx"));
        assertFalse(SmaliImportRules.defaultInstance.isArchiveFile("jar"));
    }

    @Test
    public void isArchiveFile_nullAndEmpty() {
        assertFalse(SmaliImportRules.defaultInstance.isArchiveFile(null));
        assertFalse(SmaliImportRules.defaultInstance.isArchiveFile(""));
    }

    // --- stripSmaliSuffix ---

    @Test
    public void stripSmaliSuffix_dropsSuffix() {
        assertEquals("Hello", SmaliImportRules.defaultInstance.stripSmaliSuffix("Hello.smali"));
        assertEquals("a/b/Hello", SmaliImportRules.defaultInstance.stripSmaliSuffix("a/b/Hello.smali"));
    }

    @Test
    public void stripSmaliSuffix_isCaseInsensitive() {
        assertEquals("Hello", SmaliImportRules.defaultInstance.stripSmaliSuffix("Hello.SMALI"));
        assertEquals("HELLO", SmaliImportRules.defaultInstance.stripSmaliSuffix("HELLO.sMaLi"));
    }

    @Test
    public void stripSmaliSuffix_keepsOtherNames() {
        assertEquals("Hello.txt", SmaliImportRules.defaultInstance.stripSmaliSuffix("Hello.txt"));
        assertEquals("smali", SmaliImportRules.defaultInstance.stripSmaliSuffix("smali"));
        assertEquals("", SmaliImportRules.defaultInstance.stripSmaliSuffix(""));
    }

    @Test
    public void stripSmaliSuffix_nullAndBoundary() {
        assertNull(SmaliImportRules.defaultInstance.stripSmaliSuffix(null));
        assertEquals("", SmaliImportRules.defaultInstance.stripSmaliSuffix(".smali"));
        assertEquals("a.smali", SmaliImportRules.defaultInstance.stripSmaliSuffix("a.smali.smali"));
    }

    // --- cleanPackage ---

    @Test
    public void cleanPackage_nullAndEmpty() {
        assertEquals("", SmaliImportRules.defaultInstance.cleanPackage(null));
        assertEquals("", SmaliImportRules.defaultInstance.cleanPackage(""));
    }

    @Test
    public void cleanPackage_stripsSlashes() {
        assertEquals("com.example", SmaliImportRules.defaultInstance.cleanPackage("/com.example/"));
        assertEquals("x", SmaliImportRules.defaultInstance.cleanPackage("///x///"));
    }

    @Test
    public void cleanPackage_trimsWhitespace() {
        assertEquals("com.example", SmaliImportRules.defaultInstance.cleanPackage("  com.example  "));
        assertEquals("a", SmaliImportRules.defaultInstance.cleanPackage("  / a  "));
    }

    @Test
    public void cleanPackage_mixedSlashesAndSpaces() {
        assertEquals("com.example",
                SmaliImportRules.defaultInstance.cleanPackage("//  com.example  //"));
        assertEquals("", SmaliImportRules.defaultInstance.cleanPackage("///"));
    }

    // --- buildTargetPath ---

    @Test
    public void buildTargetPath_convertsDotsToSlashes() {
        assertEquals("com/example/Hello",
                SmaliImportRules.defaultInstance.buildTargetPath("com.example", "Hello"));
        assertEquals("a/b/sub/Hello",
                SmaliImportRules.defaultInstance.buildTargetPath("a.b", "sub/Hello"));
    }

    @Test
    public void buildTargetPath_emptyOrNullPackage() {
        assertEquals("Hello", SmaliImportRules.defaultInstance.buildTargetPath("", "Hello"));
        assertEquals("Hello", SmaliImportRules.defaultInstance.buildTargetPath(null, "Hello"));
    }

    @Test
    public void buildTargetPath_keepsExistingSlashes() {
        assertEquals("com/example/Hello",
                SmaliImportRules.defaultInstance.buildTargetPath("com/example", "Hello"));
        assertEquals("com/example/Hello",
                SmaliImportRules.defaultInstance.buildTargetPath("com/example", "Hello"));
    }

    @Test
    public void buildTargetPath_nullRelPath() {
        assertNull(SmaliImportRules.defaultInstance.buildTargetPath("com.example", null));
        assertNull(SmaliImportRules.defaultInstance.buildTargetPath("", null));
        assertNull(SmaliImportRules.defaultInstance.buildTargetPath(null, null));
    }

    // --- isDexTypeDescriptor ---

    @Test
    public void isDexTypeDescriptor_acceptsValid() {
        assertTrue(SmaliImportRules.defaultInstance.isDexTypeDescriptor("La0;"));
        assertTrue(SmaliImportRules.defaultInstance.isDexTypeDescriptor("Lcom/example/Foo;"));
    }

    @Test
    public void isDexTypeDescriptor_rejectsPlain() {
        assertFalse(SmaliImportRules.defaultInstance.isDexTypeDescriptor("a0;"));
        assertFalse(SmaliImportRules.defaultInstance.isDexTypeDescriptor("La0"));
        assertFalse(SmaliImportRules.defaultInstance.isDexTypeDescriptor("la0;"));
        assertFalse(SmaliImportRules.defaultInstance.isDexTypeDescriptor(""));
    }

    @Test
    public void isDexTypeDescriptor_null() {
        assertFalse(SmaliImportRules.defaultInstance.isDexTypeDescriptor(null));
    }

    @Test
    public void isDexTypeDescriptor_boundary() {
        assertTrue(SmaliImportRules.defaultInstance.isDexTypeDescriptor("L;"));
        assertFalse(SmaliImportRules.defaultInstance.isDexTypeDescriptor("L"));
        assertFalse(SmaliImportRules.defaultInstance.isDexTypeDescriptor(";"));
    }

    // --- buildTypeDescriptor ---

    @Test
    public void buildTypeDescriptor_wrapsPath() {
        assertEquals("Lcom/example/Foo;",
                SmaliImportRules.defaultInstance.buildTypeDescriptor("com/example/Foo"));
        assertEquals("La0;", SmaliImportRules.defaultInstance.buildTypeDescriptor("a0"));
    }

    @Test
    public void buildTypeDescriptor_null() {
        assertNull(SmaliImportRules.defaultInstance.buildTypeDescriptor(null));
    }

    @Test
    public void buildTypeDescriptor_emptyPath() {
        assertEquals("L;", SmaliImportRules.defaultInstance.buildTypeDescriptor(""));
    }

    @Test
    public void buildTypeDescriptor_keepsDotsAndSlashes() {
        assertEquals("La.b;", SmaliImportRules.defaultInstance.buildTypeDescriptor("a.b"));
        assertEquals("Lsub/Hello;", SmaliImportRules.defaultInstance.buildTypeDescriptor("sub/Hello"));
    }
}
