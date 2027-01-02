package io.github.abdurazaaqmohammed.re.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import io.github.abdu.re.api.ManifestPermissionCommenter;

public class ManifestPermissionCommenterTest {

    @Test
    public void insertsCommentWithExactIndentationForSingleAndMultiLineTags() {
        String xml = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">\n"
                + "    <uses-permission android:name=\"android.permission.INTERNET\" />\n"
                + "\t<uses-permission\n"
                + "\t    android:name=\"android.permission.CAMERA\"\n"
                + "\t    android:maxSdkVersion=\"34\" />\n"
                + "    <uses-permission android:name=\"com.example.CUSTOM_PERM\" />\n"
                + "</manifest>\n";

        Map<String, String> map = new HashMap<>();
        map.put("android.permission.INTERNET", "Have full network access");
        map.put("android.permission.CAMERA", "Take pictures and videos");

        String out = ManifestPermissionCommenter.annotate(xml, "AndroidManifest.xml", map::get);
        String expected = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">\n"
                + "    <!-- Have full network access -->\n"
                + "    <uses-permission android:name=\"android.permission.INTERNET\" />\n"
                + "\t<!-- Take pictures and videos -->\n"
                + "\t<uses-permission\n"
                + "\t    android:name=\"android.permission.CAMERA\"\n"
                + "\t    android:maxSdkVersion=\"34\" />\n"
                + "    <uses-permission android:name=\"com.example.CUSTOM_PERM\" />\n"
                + "</manifest>\n";
        assertEquals(expected, out);
    }

    @Test
    public void sanitizesCommentsAndIsIdempotent() {
        String xml = "<manifest>\n"
                + "  <uses-permission android:name=\"android.permission.VIBRATE\" />\n"
                + "</manifest>";

        String annotated = ManifestPermissionCommenter.annotate(
                xml,
                "path/to/AndroidManifest.xml",
                perm -> "Control\n\tvibrator -- hardware---");

        assertTrue(annotated.contains("  <!-- Control vibrator - - hardware -->\n  <uses-permission"));
        assertFalse(annotated.contains("----"));

        // Running annotate a second time must not insert a duplicate comment.
        String secondPass = ManifestPermissionCommenter.annotate(
                annotated,
                "AndroidManifest.xml",
                perm -> "Control vibrator");
        assertEquals(annotated, secondPass);
    }

    @Test
    public void leavesNonManifestXmlUntouched() {
        String layout = "<LinearLayout>\n"
                + "    <TextView android:id=\"@+id/title\" />\n"
                + "</LinearLayout>";
        String out = ManifestPermissionCommenter.annotate(layout, "res/layout/activity_main.xml", p -> "Should not apply");
        assertEquals(layout, out);
    }
}
