package com.reandroid.apk;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public class ApkModuleXmlDecoderTest {

    @Test
    public void keepsDistinctPaths() {
        Set<String> used = new HashSet<>();
        assertEquals("res/drawable/a.xml",
                ApkModuleXmlDecoder.makeUniquePath("res/drawable/a.xml", used, true));
        assertEquals("res/drawable/b.xml",
                ApkModuleXmlDecoder.makeUniquePath("res/drawable/b.xml", used, true));
    }

    @Test
    public void renamesCaseInsensitiveCollision() {
        Set<String> used = new HashSet<>();
        assertEquals("res/drawable/EN.xml",
                ApkModuleXmlDecoder.makeUniquePath("res/drawable/EN.xml", used, true));
        assertEquals("res/drawable/En_1.xml",
                ApkModuleXmlDecoder.makeUniquePath("res/drawable/En.xml", used, true));
        assertEquals("res/drawable/en_2.xml",
                ApkModuleXmlDecoder.makeUniquePath("res/drawable/en.xml", used, true));
    }

    @Test
    public void keepsCaseOnlyDifferenceOnCaseSensitiveFileSystem() {
        Set<String> used = new HashSet<>();
        assertEquals("res/drawable/EN.xml",
                ApkModuleXmlDecoder.makeUniquePath("res/drawable/EN.xml", used, false));
        assertEquals("res/drawable/En.xml",
                ApkModuleXmlDecoder.makeUniquePath("res/drawable/En.xml", used, false));
    }

    @Test
    public void keepsNinePatchExtension() {
        Set<String> used = new HashSet<>();
        assertEquals("res/drawable/icon.9.png",
                ApkModuleXmlDecoder.makeUniquePath("res/drawable/icon.9.png", used, true));
        assertEquals("res/drawable/ICON_1.9.png",
                ApkModuleXmlDecoder.makeUniquePath("res/drawable/ICON.9.png", used, true));
    }

    @Test
    public void appendsSuffixWithoutExtension() {
        Set<String> used = new HashSet<>();
        assertEquals("assets/data",
                ApkModuleXmlDecoder.makeUniquePath("assets/data", used, true));
        assertEquals("assets/DATA_1",
                ApkModuleXmlDecoder.makeUniquePath("assets/DATA", used, true));
    }
}
