package io.github.abdurazaaqmohammed.re.diff;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import io.github.abdu.re.diff.AxmlDiffEngine;
import io.github.abdu.ui.main.MainActivity;

public class AxmlDiffEngineTest {

    private static final String BASE = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
            + "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"\n"
            + "    package=\"com.example.app\" android:versionCode=\"1\" android:versionName=\"1.0\">\n"
            + "    <uses-permission android:name=\"android.permission.INTERNET\" />\n"
            + "    <application android:label=\"Demo\" android:debuggable=\"false\">\n"
            + "        <activity android:name=\".MainActivity\" android:exported=\"true\" />\n"
            + "    </application>\n"
            + "</manifest>";

    @Test
    public void identicalDocumentsHaveNoChanges() throws Exception {
        AxmlDiffEngine.Result result = AxmlDiffEngine.diff(BASE, BASE);
        assertFalse(result.hasChanges());
        assertEquals(0, result.changes.size());
    }

    @Test
    public void detectsAddedElement() throws Exception {
        String changed = BASE.replace("</manifest>",
                "    <uses-permission android:name=\"android.permission.CAMERA\" />\n</manifest>");
        AxmlDiffEngine.Result result = AxmlDiffEngine.diff(BASE, changed);
        assertEquals(1, result.added);
        assertEquals(0, result.removed);
        assertEquals(0, result.modified);
        assertEquals(AxmlDiffEngine.Kind.ADDED, result.changes.get(0).kind);
        assertTrue(result.changes.get(0).path.contains("uses-permission[android.permission.CAMERA]"));
    }

    @Test
    public void detectsRemovedElement() throws Exception {
        String changed = BASE.replace("    <uses-permission android:name=\"android.permission.INTERNET\" />\n", "");
        AxmlDiffEngine.Result result = AxmlDiffEngine.diff(BASE, changed);
        assertEquals(1, result.removed);
        assertEquals(0, result.added);
        assertTrue(result.changes.get(0).path.endsWith("uses-permission[android.permission.INTERNET]"));
    }

    @Test
    public void detectsModifiedAttribute() throws Exception {
        String changed = BASE.replace("android:versionCode=\"1\"", "android:versionCode=\"2\"");
        AxmlDiffEngine.Result result = AxmlDiffEngine.diff(BASE, changed);
        assertEquals(1, result.modified);
        AxmlDiffEngine.Change change = result.changes.get(0);
        assertTrue(change.detail.contains("android:versionCode: \"1\" → \"2\""));
        assertTrue(change.path.startsWith("manifest[1]"));
    }

    @Test
    public void detectsAttributeAddedAndRemoved() throws Exception {
        String changed = BASE.replace("android:debuggable=\"false\"", "android:allowBackup=\"true\"");
        AxmlDiffEngine.Result result = AxmlDiffEngine.diff(BASE, changed);
        assertEquals(1, result.modified);
        String detail = result.changes.get(0).detail;
        assertTrue(detail.contains("− android:debuggable=\"false\""));
        assertTrue(detail.contains("+ android:allowBackup=\"true\""));
    }

    @Test
    public void reportsRemovedSubtreeOnce() throws Exception {
        String changed = BASE.replace(
                "    <application android:label=\"Demo\" android:debuggable=\"false\">\n"
                        + "        <activity android:name=\".MainActivity\" android:exported=\"true\" />\n"
                        + "    </application>\n", "");
        AxmlDiffEngine.Result result = AxmlDiffEngine.diff(BASE, changed);
        assertEquals(1, result.removed);
        assertTrue(result.changes.get(0).path.contains("application[1]"));
    }

    @Test
    public void indexesDuplicateTagsPerParent() throws Exception {
        String left = "<root><item>a</item><item>b</item></root>";
        String right = "<root><item>a</item><item>c</item></root>";
        AxmlDiffEngine.Result result = AxmlDiffEngine.diff(left, right);
        assertEquals(1, result.modified);
        assertTrue(result.changes.get(0).path.contains("root[1]/item[2]"));
        assertTrue(result.changes.get(0).detail.contains("\"b\" → \"c\""));
    }

    @Test
    public void namedElementsSurviveInsertionAboveThem() throws Exception {
        String left = "<root><activity android:name=\"A\"/><activity android:name=\"B\"/></root>";
        String right = "<root><activity android:name=\"C\"/><activity android:name=\"A\"/>"
                + "<activity android:name=\"B\"/></root>";
        AxmlDiffEngine.Result result = AxmlDiffEngine.diff(left, right);
        assertEquals(1, result.added);
        assertEquals(0, result.removed);
        assertEquals(0, result.modified);
    }

    @Test
    public void indexesDuplicateNamedTagsByOccurrence() throws Exception {
        String left = "<root><item android:name=\"a\"/><item android:name=\"b\"/></root>";
        String right = "<root><item android:name=\"a\"/><item android:name=\"c\"/></root>";
        AxmlDiffEngine.Result result = AxmlDiffEngine.diff(left, right);
        assertEquals(1, result.added);
        assertEquals(1, result.removed);
    }

    @Test
    public void detectsTextChanges() throws Exception {
        String left = "<root><value>old</value></root>";
        String right = "<root><value>new</value></root>";
        AxmlDiffEngine.Result result = AxmlDiffEngine.diff(left, right);
        assertEquals(1, result.modified);
        assertTrue(result.changes.get(0).detail.contains("text: \"old\" → \"new\""));
    }

    @Test
    public void duplicateIdentitiesStayDistinct() throws Exception {
        String left = "<root><x android:name=\"same\"/><x android:name=\"same\"/></root>";
        String right = "<root><x android:name=\"same\"/><x android:name=\"same\"/>"
                + "<x android:name=\"same\"/></root>";
        AxmlDiffEngine.Result result = AxmlDiffEngine.diff(left, right);
        assertEquals(1, result.added);
        assertEquals(0, result.removed);
        assertEquals(0, result.modified);
    }

    @Test
    public void reportListsEveryChange() throws Exception {
        String changed = BASE.replace("android:versionCode=\"1\"", "android:versionCode=\"2\"");
        AxmlDiffEngine.Result result = AxmlDiffEngine.diff(BASE, changed);
        String report = AxmlDiffEngine.report(result, "a.apk", "b.apk");
        assertTrue(report.contains("Added: 0  Removed: 0  Modified: 1"));
        assertTrue(report.contains("[~] manifest[1]"));
        assertTrue(report.contains("a.apk -> b.apk"));
    }

    @Test
    public void unchangedReportStatesNoDifferences() throws Exception {
        AxmlDiffEngine.Result result = AxmlDiffEngine.diff(BASE, BASE);
        String report = AxmlDiffEngine.report(result, "a.apk", "b.apk");
        assertTrue(report.contains("No differences found."));
    }
}
