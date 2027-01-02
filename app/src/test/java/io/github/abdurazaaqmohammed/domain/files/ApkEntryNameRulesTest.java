package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.files.ApkEntryNameRules;

/** SD.md cases 15-18 for ApkEntryNameRules (card AXML-1b-2). */
public class ApkEntryNameRulesTest {

    @Test
    public void manifestEntryDropped() {
        assertTrue(ApkEntryNameRules.isApkSignatureEntry("META-INF/MANIFEST.MF"));
    }

    @Test
    public void nestedMetaInfKept() {
        assertFalse(ApkEntryNameRules.isApkSignatureEntry("META-INF/sub/CERT.SF"));
    }

    @Test
    public void nonMetaInfKept() {
        assertFalse(ApkEntryNameRules.isApkSignatureEntry("res/values.xml"));
    }

    @Test
    public void apkNameTrue() {
        assertTrue(ApkEntryNameRules.hasApkExtension("app.apk"));
    }
}