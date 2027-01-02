package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.apk.LogFilterRules;

public class LogFilterRulesTest {

    private static final String DEFAULT_PATH =
            "[SDCARD]/Download/MP_Logs/[PACKAGE]_[TIME].log";

    @Test
    public void logLevelAcceptsValidLetters() {
        assertEquals("d", LogFilterRules.defaultInstance.logLevel(null));
        assertEquals("v", LogFilterRules.defaultInstance.logLevel("v"));
        assertEquals("d", LogFilterRules.defaultInstance.logLevel("d"));
        assertEquals("i", LogFilterRules.defaultInstance.logLevel("i"));
        assertEquals("w", LogFilterRules.defaultInstance.logLevel("w"));
        assertEquals("e", LogFilterRules.defaultInstance.logLevel("e"));
    }

    @Test
    public void logLevelFallsBackToDebug() {
        assertEquals("d", LogFilterRules.defaultInstance.logLevel("x"));
        assertEquals("d", LogFilterRules.defaultInstance.logLevel("V"));
        assertEquals("d", LogFilterRules.defaultInstance.logLevel(""));
        assertEquals("d", LogFilterRules.defaultInstance.logLevel("vd"));
        assertEquals("d", LogFilterRules.defaultInstance.logLevel("vv"));
    }

    @Test
    public void normalizeOutputModeKeepsKnownModes() {
        assertEquals("file", LogFilterRules.defaultInstance.normalizeOutputMode("file"));
        assertEquals("logcat", LogFilterRules.defaultInstance.normalizeOutputMode("logcat"));
        assertEquals("both", LogFilterRules.defaultInstance.normalizeOutputMode("both"));
        assertEquals("both", LogFilterRules.defaultInstance.normalizeOutputMode(null));
    }

    @Test
    public void normalizeOutputModeFallsBackForUnknown() {
        assertEquals("both", LogFilterRules.defaultInstance.normalizeOutputMode(""));
        assertEquals("both", LogFilterRules.defaultInstance.normalizeOutputMode("FILE"));
        assertEquals("both", LogFilterRules.defaultInstance.normalizeOutputMode(" file"));
        assertEquals("both", LogFilterRules.defaultInstance.normalizeOutputMode("log"));
    }

    @Test
    public void normalizeLogPathUsesDefaultWhenBlank() {
        assertEquals(DEFAULT_PATH, LogFilterRules.defaultInstance.normalizeLogPath(null));
        assertEquals(DEFAULT_PATH, LogFilterRules.defaultInstance.normalizeLogPath(""));
        assertEquals(DEFAULT_PATH, LogFilterRules.defaultInstance.normalizeLogPath("   "));
        assertEquals("/sdcard/x.log",
                LogFilterRules.defaultInstance.normalizeLogPath("  /sdcard/x.log  "));
    }

    @Test
    public void normalizeLogPathTrimsOnly() {
        assertEquals("/a.log", LogFilterRules.defaultInstance.normalizeLogPath("/a.log"));
        assertEquals("x", LogFilterRules.defaultInstance.normalizeLogPath("x"));
        assertEquals("/y", LogFilterRules.defaultInstance.normalizeLogPath("\t/y\t"));
        assertEquals("a  b", LogFilterRules.defaultInstance.normalizeLogPath("  a  b  "));
    }

    @Test
    public void sanitizePackageNameHandlesNullAndEmpty() {
        assertEquals("app", LogFilterRules.defaultInstance.sanitizePackageName(null));
        assertEquals("app", LogFilterRules.defaultInstance.sanitizePackageName(""));
        assertEquals("app", LogFilterRules.defaultInstance.sanitizePackageName("   "));
        assertEquals("app", LogFilterRules.defaultInstance.sanitizePackageName("..."));
    }

    @Test
    public void sanitizePackageNameReplacesBadChars() {
        assertEquals("com.example_app_",
                LogFilterRules.defaultInstance.sanitizePackageName("com.example app!"));
        assertEquals("hidden", LogFilterRules.defaultInstance.sanitizePackageName(".hidden"));
        assertEquals("x..", LogFilterRules.defaultInstance.sanitizePackageName("..x.."));
        assertEquals("a_b", LogFilterRules.defaultInstance.sanitizePackageName("a/b"));
    }

    @Test
    public void sanitizePackageNameKeepsValidChars() {
        assertEquals("com.example",
                LogFilterRules.defaultInstance.sanitizePackageName("com.example"));
        assertEquals("a-b_c.d",
                LogFilterRules.defaultInstance.sanitizePackageName("a-b_c.d"));
        assertEquals("Pkg1", LogFilterRules.defaultInstance.sanitizePackageName("Pkg1"));
        assertEquals("My-App_v2.0",
                LogFilterRules.defaultInstance.sanitizePackageName("My-App_v2.0"));
    }

    @Test
    public void previewLogPathUsesDefaults() {
        String expected = "/sdcard/Download/MP_Logs/app_<timestamp>.log";
        assertEquals(expected, LogFilterRules.defaultInstance.previewLogPath(null, null));
        assertEquals(expected, LogFilterRules.defaultInstance.previewLogPath("", ""));
        assertEquals(expected, LogFilterRules.defaultInstance.previewLogPath("  ", "  "));
        assertEquals(expected,
                LogFilterRules.defaultInstance.previewLogPath(DEFAULT_PATH, "app"));
    }

    @Test
    public void previewLogPathReplacesPlaceholders() {
        assertEquals("/x/pkg_<timestamp>.log",
                LogFilterRules.defaultInstance.previewLogPath("/x/[PACKAGE]_[TIME].log", "pkg"));
        assertEquals("/sdcard", LogFilterRules.defaultInstance.previewLogPath("[SDCARD]", "q"));
        assertEquals("app", LogFilterRules.defaultInstance.previewLogPath("[PACKAGE]", null));
        assertEquals("<timestamp>",
                LogFilterRules.defaultInstance.previewLogPath("[TIME]", "z"));
    }

    @Test
    public void previewLogPathNormalizesSeparators() {
        assertEquals("/a/b/com.x.log",
                LogFilterRules.defaultInstance.previewLogPath("/a\\b/[PACKAGE].log", "com.x"));
        assertEquals("a/p", LogFilterRules.defaultInstance.previewLogPath("a//[PACKAGE]", "p"));
        assertEquals("/x/y", LogFilterRules.defaultInstance.previewLogPath("/x\\y", "p"));
        assertEquals("C:/logs/app.log",
                LogFilterRules.defaultInstance.previewLogPath("C:\\logs\\app.log", "p"));
    }

    @Test
    public void copyableLogPathHandlesTimestamp() {
        assertEquals("", LogFilterRules.defaultInstance.copyableLogPath(null));
        assertEquals("/a/b",
                LogFilterRules.defaultInstance.copyableLogPath("/a/b/<timestamp>.log"));
        assertEquals("/<timestamp>.log",
                LogFilterRules.defaultInstance.copyableLogPath("/<timestamp>.log"));
        assertEquals("/plain.log", LogFilterRules.defaultInstance.copyableLogPath("/plain.log"));
    }

    @Test
    public void copyableLogPathEdgeCases() {
        assertEquals("", LogFilterRules.defaultInstance.copyableLogPath(""));
        assertEquals("/a", LogFilterRules.defaultInstance.copyableLogPath("/a/<timestamp>"));
        assertEquals("/a/b/c",
                LogFilterRules.defaultInstance.copyableLogPath("/a/b/c/<timestamp>.log"));
        assertEquals("x<y>.log", LogFilterRules.defaultInstance.copyableLogPath("x<y>.log"));
    }

    @Test
    public void logTagUsesSimpleClassName() {
        assertEquals("MP/MyClass", LogFilterRules.defaultInstance.logTag("Lcom/example/MyClass;"));
        assertEquals("MP/x", LogFilterRules.defaultInstance.logTag("Lcom/x;"));
        assertEquals("MP/I", LogFilterRules.defaultInstance.logTag("I"));
        assertEquals("MP/", LogFilterRules.defaultInstance.logTag(""));
    }

    @Test
    public void logTagTruncatesAt23Chars() {
        assertEquals("MP/ABCDEFGHIJKLMNOPQRST",
                LogFilterRules.defaultInstance.logTag("Lcom/x/ABCDEFGHIJKLMNOPQRST;"));
        assertEquals("MP/ABCDEFGHIJKLMNOPQRST",
                LogFilterRules.defaultInstance.logTag("Lcom/x/ABCDEFGHIJKLMNOPQRSTU;"));
        assertEquals("MP/ABCDEFGHIJKLMNOPQRST",
                LogFilterRules.defaultInstance.logTag("Lcom/x/ABCDEFGHIJKLMNOPQRSTUVW;"));
        assertEquals("MP/AVeryLongClassNameHe",
                LogFilterRules.defaultInstance.logTag("Lcom/example/AVeryLongClassNameHereIndeed;"));
    }
}
