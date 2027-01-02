package io.github.abdurazaaqmohammed.domain.viewer.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import io.github.abdu.domain.viewer.web.WebProjectFileFacts;

public class WebProjectFileFactsTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void rejectsCssAndJsFiles() throws Exception {
        File css = temp.newFile("styles.css");
        writeFile(css, "body { margin: 0; }");
        File js = temp.newFile("bundle.js");
        writeFile(js, "console.log('hi');");

        assertFalse(WebProjectFileFacts.isQuickCandidate(css));
        assertFalse(WebProjectFileFacts.isQuickCandidate(js));
    }

    @Test
    public void acceptsHtmlFile() throws Exception {
        File dir = temp.newFolder("single");
        File html = new File(dir, "demo.htm");
        writeFile(html, "<h1>Demo</h1>");

        assertTrue(WebProjectFileFacts.isQuickCandidate(html));
    }

    @Test
    public void rejectsSystemBucketFolder() throws Exception {
        File downloadBucket = new File(temp.getRoot(), "Download");
        assertTrue(downloadBucket.mkdirs());
        writeFile(new File(downloadBucket, "saved_page.html"), "<h1>Saved</h1>");

        assertFalse(WebProjectFileFacts.isQuickCandidate(downloadBucket));
    }

    @Test
    public void flagsNulByteAndUnreadableAsBinary() throws Exception {
        File binary = temp.newFile("binary.bin");
        try (FileOutputStream fos = new FileOutputStream(binary)) {
            fos.write(new byte[] { (byte) 0x00 });
        }
        File text = temp.newFile("text.txt");
        writeFile(text, "hello");
        File missing = new File(temp.getRoot(), "missing.bin");

        assertTrue(WebProjectFileFacts.looksLikeBinary(binary));
        assertFalse(WebProjectFileFacts.looksLikeBinary(text));
        assertTrue(WebProjectFileFacts.looksLikeBinary(null));
        assertTrue(WebProjectFileFacts.looksLikeBinary(missing));
    }

    @Test
    public void scansBoundedSkipsVendoredAndHidden() throws Exception {
        File root = temp.getRoot();
        File dirA = new File(root, "a");
        assertTrue(dirA.mkdirs());
        File dirB = new File(dirA, "b");
        assertTrue(dirB.mkdirs());
        File dirNodeModules = new File(root, "node_modules");
        assertTrue(dirNodeModules.mkdirs());
        File dirGit = new File(root, ".git");
        assertTrue(dirGit.mkdirs());
        File deepDir = root;
        for (int i = 0; i < 7; i++) {
            deepDir = new File(deepDir, "d" + i);
        }
        assertTrue(deepDir.mkdirs());

        writeFile(new File(dirA, "index.html"), "<h1>A</h1>");
        writeFile(new File(dirB, "app.js"), "console.log(1);");
        writeFile(new File(dirNodeModules, "x.js"), "console.log(2);");
        writeFile(new File(dirGit, "y"), "x");
        writeFile(new File(root, ".hidden"), "x");
        writeFile(new File(deepDir, "deep.html"), "<h1>Deep</h1>");

        List<String> files = WebProjectFileFacts.scanLocalFilesBounded(root, 6, 1500);
        assertTrue(files.contains("a/index.html"));
        assertTrue(files.contains("a/b/app.js"));
        assertFalse(files.contains("node_modules/x.js"));
        assertFalse(files.contains(".git/y"));
        assertFalse(files.contains(".hidden"));
        assertFalse(files.contains("d0/d1/d2/d3/d4/d5/d6/deep.html"));

        List<String> shallow = WebProjectFileFacts.scanLocalFilesBounded(root, 3, 600);
        assertTrue(shallow.contains("a/index.html"));
        assertTrue(shallow.contains("a/b/app.js"));

        List<String> capped = WebProjectFileFacts.scanLocalFilesBounded(root, 6, 1);
        assertTrue(capped.size() <= 1);
    }

    @Test
    public void mirrorsParentMtimeSemantics() throws Exception {
        File dir = temp.newFolder("site");
        File html = new File(dir, "index.html");
        writeFile(html, "<h1>Hi</h1>");

        assertEquals(dir.lastModified(), WebProjectFileFacts.resolveParentMtime(html));

        File nested = new File(dir, "sub");
        assertTrue(nested.mkdirs());
        assertEquals(0L, WebProjectFileFacts.resolveParentMtime(nested));
        assertEquals(0L, WebProjectFileFacts.resolveParentMtime(null));
    }

    @Test
    public void fastFailRootHtmlDetection() throws Exception {
        File withRootHtml = temp.newFolder("withRootHtml");
        writeFile(new File(withRootHtml, "index.html"), "<h1>Root</h1>");
        File onlyNested = temp.newFolder("onlyNested");
        File sub = new File(onlyNested, "sub");
        assertTrue(sub.mkdirs());
        writeFile(new File(sub, "index.html"), "<h1>Nested</h1>");

        assertTrue(WebProjectFileFacts.hasDirectRootHtmlFile(withRootHtml));
        assertFalse(WebProjectFileFacts.hasDirectRootHtmlFile(onlyNested));
    }

    private static void writeFile(File f, String content) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }
}