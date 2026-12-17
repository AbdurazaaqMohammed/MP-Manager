package io.github.abdurazaaqmohammed.feature.reader;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class MupdfProguardRuleTest {

    @Test
    public void proguardRulesKeepMupdfFitzJniClasses() throws Exception {
        ClassLoader cl = MupdfProguardRuleTest.class.getClassLoader();
        Class<?> contextClass = Class.forName("com.artifex.mupdf.fitz.Context", false, cl);
        Class<?> logClass = Class.forName("com.artifex.mupdf.fitz.Context$Log", false, cl);
        assertNotNull(logClass);
        assertNotNull(contextClass.getDeclaredField("log"));

        File proguard = new File("proguard-rules.pro");
        if (!proguard.isFile()) {
            proguard = new File("app/proguard-rules.pro");
        }
        assertTrue("proguard-rules.pro must exist", proguard.isFile());
        String rules = new String(Files.readAllBytes(proguard.toPath()), StandardCharsets.UTF_8);
        assertTrue("Missing MuPDF fitz keep rule",
                rules.contains("-keep class com.artifex.mupdf.fitz.** { *; }"));
    }
}
