package io.github.abdu.re.translation;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.re.translation.ApkAxmlTranslationEngine;

public class ApkAxmlTranslationEngineTest {

    @Test
    public void selectsOnlyManifestAndResXmlEntries() {
        assertTrue(ApkAxmlTranslationEngine.shouldScanEntry("AndroidManifest.xml"));
        assertTrue(ApkAxmlTranslationEngine.shouldScanEntry("res/1i.xml"));
        assertTrue(ApkAxmlTranslationEngine.shouldScanEntry("res/layout/main.XML"));
        assertFalse(ApkAxmlTranslationEngine.shouldScanEntry("res/drawable/icon.png"));
        assertFalse(ApkAxmlTranslationEngine.shouldScanEntry("assets/config.xml"));
        assertFalse(ApkAxmlTranslationEngine.shouldScanEntry("classes.dex"));
        assertFalse(ApkAxmlTranslationEngine.shouldScanEntry(null));
    }

    @Test
    public void detectsBinaryXmlHeaderAndSignatures() {
        byte[] axml = new byte[]{0x03, 0x00, 0x08, 0x00, 0x20, 0x00, 0x00, 0x00};
        byte[] plain = "<?xml ".getBytes();
        assertTrue(ApkAxmlTranslationEngine.isBinaryXml(axml));
        assertFalse(ApkAxmlTranslationEngine.isBinaryXml(plain));
        assertFalse(ApkAxmlTranslationEngine.isBinaryXml(new byte[]{0x03, 0x00}));

        assertTrue(ApkAxmlTranslationEngine.isSignatureEntry("META-INF/MANIFEST.MF"));
        assertTrue(ApkAxmlTranslationEngine.isSignatureEntry("META-INF/CERT.RSA"));
        assertTrue(ApkAxmlTranslationEngine.isSignatureEntry("META-INF/CERT.SF"));
        assertFalse(ApkAxmlTranslationEngine.isSignatureEntry("META-INF/services/Foo"));
    }

    @Test
    public void skipsTechnicalAttributesAndMetaDataValues() {
        assertTrue(ApkAxmlTranslationEngine.isSkippedAttribute("manifest", "package"));
        assertTrue(ApkAxmlTranslationEngine.isSkippedAttribute("activity", "android:name"));
        assertTrue(ApkAxmlTranslationEngine.isSkippedAttribute("TextView", "android:layout_width"));
        assertTrue(ApkAxmlTranslationEngine.isSkippedAttribute("meta-data", "android:value"));
        assertTrue(ApkAxmlTranslationEngine.isSkippedAttribute("intent-filter", "android:scheme"));

        assertFalse(ApkAxmlTranslationEngine.isSkippedAttribute("application", "android:label"));
        assertFalse(ApkAxmlTranslationEngine.isSkippedAttribute("TextView", "android:text"));
        assertFalse(ApkAxmlTranslationEngine.isSkippedAttribute("EditText", "android:hint"));
        assertFalse(ApkAxmlTranslationEngine.isSkippedAttribute("ImageView", "android:contentDescription"));
        assertFalse(ApkAxmlTranslationEngine.isSkippedAttribute("Preference", "android:summary"));
    }
}
