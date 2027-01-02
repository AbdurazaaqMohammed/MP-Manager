package io.github.abdurazaaqmohammed.domain.viewer.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import io.github.abdu.domain.viewer.web.DetectionStatus;
import io.github.abdu.domain.viewer.web.HtmlProjectAnalyzer;
import io.github.abdu.domain.viewer.web.ProjectStructureReport;

public class HtmlProjectAnalyzerTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void detectsIndividualHtmlFileWithSiblingAssets() throws Exception {
        File dir = temp.newFolder("single");
        File html = new File(dir, "demo.htm");
        File js = new File(dir, "app.js");
        writeFile(js, "console.log(1);");
        writeFile(html, "<script src=\"app.js\"></script>");

        ProjectStructureReport report = HtmlProjectAnalyzer.analyzeHtmlFile(html);
        assertEquals(DetectionStatus.SUPPORTED, report.status);
        assertEquals("demo.htm", report.selectedEntry);
        assertEquals(dir.getAbsolutePath(), report.rootPath);
        assertTrue(report.missingDependencies.isEmpty());
    }

    private static void writeFile(File f, String content) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }
}