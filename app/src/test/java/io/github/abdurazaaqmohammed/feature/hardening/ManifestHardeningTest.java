package io.github.abdurazaaqmohammed.feature.hardening;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.IOException;
import java.util.EnumSet;
import io.github.abdu.feature.hardening.ManifestHardening;

/**
 * Host tests for the pure tightening policy. Inputs are the text form the
 * AXML decoder produces, so the same strings the app sees are exercised here.
 */
public class ManifestHardeningTest {

    private static final String MANIFEST_HEAD =
            "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" "
                    + "package=\"io.bench.demo\">";

    private static final EnumSet<ManifestHardening.Rule> ALL =
            EnumSet.allOf(ManifestHardening.Rule.class);

    private static String manifest(String applicationAttrs) {
        return MANIFEST_HEAD + "<application " + applicationAttrs + " />"
                + "<uses-permission android:name=\"android.permission.INTERNET\" />"
                + "</manifest>";
    }

    @Test
    public void dropsTrueDebuggableAndTestOnly() throws Exception {
        ManifestHardening.Plan plan = ManifestHardening.plan(
                manifest("android:label=\"Bench\" android:debuggable=\"true\" android:testOnly=\"true\""),
                EnumSet.of(ManifestHardening.Rule.DEBUGGABLE, ManifestHardening.Rule.TEST_ONLY));

        assertTrue(plan.hasChanges());
        assertEquals(2, plan.changes().size());
        String out = plan.xml();
        assertFalse(out.contains("android:debuggable"));
        assertFalse(out.contains("android:testOnly"));
        assertTrue(out.contains("android:label=\"Bench\""));
        assertTrue(out.contains("<uses-permission"));
    }

    @Test
    public void keepsFalseDebuggableAndTestOnly() throws Exception {
        ManifestHardening.Plan plan = ManifestHardening.plan(
                manifest("android:debuggable=\"false\" android:testOnly=\"false\""), ALL);

        String out = plan.xml();
        assertTrue(out.contains("android:debuggable=\"false\""));
        assertTrue(out.contains("android:testOnly=\"false\""));
        // allowBackup/usesCleartextTraffic still get added by their own rules.
        assertEquals(2, plan.changes().size());
    }

    @Test
    public void forcesBackupAndCleartextFalse() throws Exception {
        ManifestHardening.Plan plan = ManifestHardening.plan(
                manifest("android:allowBackup=\"true\" android:usesCleartextTraffic=\"true\""),
                EnumSet.of(ManifestHardening.Rule.ALLOW_BACKUP, ManifestHardening.Rule.CLEARTEXT));

        String out = plan.xml();
        assertTrue(out.contains("android:allowBackup=\"false\""));
        assertTrue(out.contains("android:usesCleartextTraffic=\"false\""));
        assertEquals("true", plan.changes().get(0).before());
        assertEquals("false", plan.changes().get(0).after());
    }

    @Test
    public void addsMissingAttributes() throws Exception {
        ManifestHardening.Plan plan = ManifestHardening.plan(
                manifest("android:label=\"Bench\""),
                EnumSet.of(ManifestHardening.Rule.ALLOW_BACKUP, ManifestHardening.Rule.CLEARTEXT));

        String out = plan.xml();
        assertTrue(out.contains("android:allowBackup=\"false\""));
        assertTrue(out.contains("android:usesCleartextTraffic=\"false\""));
        for (ManifestHardening.Change change : plan.changes()) {
            assertNull(change.before());
        }
    }

    @Test
    public void secondPassIsIdempotent() throws Exception {
        ManifestHardening.Plan first = ManifestHardening.plan(
                manifest("android:debuggable=\"true\" android:allowBackup=\"true\""), ALL);
        ManifestHardening.Plan second = ManifestHardening.plan(first.xml(), ALL);

        assertFalse(second.hasChanges());
        assertEquals(first.xml(), second.xml());
    }

    @Test
    public void preservesUnrelatedAttributesAndChildren() throws Exception {
        String xml = MANIFEST_HEAD
                + "<application android:icon=\"@mipmap/ic_launcher\" android:theme=\"@style/App\">"
                + "<activity android:name=\".Main\" android:exported=\"true\">"
                + "<intent-filter><action android:name=\"android.intent.action.MAIN\" />"
                + "</intent-filter></activity></application></manifest>";

        ManifestHardening.Plan plan = ManifestHardening.plan(xml, ALL);
        String out = plan.xml();
        assertTrue(out.contains("android:icon=\"@mipmap/ic_launcher\""));
        assertTrue(out.contains("android:theme=\"@style/App\""));
        assertTrue(out.contains("android:exported=\"true\""));
        assertTrue(out.contains("android.intent.action.MAIN"));
        assertTrue(out.contains("android:allowBackup=\"false\""));
    }

    @Test
    public void reportsRuleAndAttributePerChange() throws Exception {
        ManifestHardening.Plan plan = ManifestHardening.plan(
                manifest("android:debuggable=\"true\""),
                EnumSet.of(ManifestHardening.Rule.DEBUGGABLE));

        assertEquals(1, plan.changes().size());
        ManifestHardening.Change change = plan.changes().get(0);
        assertEquals(ManifestHardening.Rule.DEBUGGABLE, change.rule());
        assertEquals("debuggable", change.attribute());
        assertEquals("true", change.before());
        assertNull(change.after());
    }

    @Test
    public void emptyRuleSetLeavesXmlUntouched() throws Exception {
        String xml = manifest("android:debuggable=\"true\" android:allowBackup=\"true\"");
        ManifestHardening.Plan plan = ManifestHardening.plan(
                xml, EnumSet.noneOf(ManifestHardening.Rule.class));

        assertFalse(plan.hasChanges());
        assertEquals(xml, plan.xml());
    }

    @Test
    public void rejectsNonManifestRoot() {
        try {
            ManifestHardening.plan("<resources><string name=\"a\">b</string></resources>", ALL);
            fail("expected rejection");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("AndroidManifest"));
        }
    }

    @Test
    public void rejectsMalformedXml() {
        try {
            ManifestHardening.plan("<manifest><application></manifest>", ALL);
            fail("expected rejection");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("decoded manifest"));
        }
    }

    @Test
    public void detectsSplitRequiredManifest() throws Exception {
        String split = "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" "
                + "package=\"io.bench.demo\" android:isSplitRequired=\"true\">"
                + "<application android:label=\"Bench\" /></manifest>";
        assertTrue(ManifestHardening.isSplitRequired(split));

        String notSplit = "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" "
                + "package=\"io.bench.demo\" android:isSplitRequired=\"false\">"
                + "<application android:label=\"Bench\" /></manifest>";
        assertFalse(ManifestHardening.isSplitRequired(notSplit));
    }

    @Test
    public void splitRequiredAbsentOrEmptyIsFalse() throws Exception {
        assertFalse(ManifestHardening.isSplitRequired(manifest("android:label=\"Bench\"")));
        assertFalse(ManifestHardening.isSplitRequired(""));
        assertFalse(ManifestHardening.isSplitRequired(null));
    }

    @Test
    public void rejectsEmptyInput() {
        try {
            ManifestHardening.plan("", ALL);
            fail("expected rejection");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Empty"));
        }
    }

    @Test
    public void resolvesRelativeApplicationClass() throws Exception {
        assertEquals("Lio/bench/demo/App;",
                ManifestHardening.applicationClass(manifest("android:name=\".App\"")));
        assertEquals("Lio/bench/demo/App;",
                ManifestHardening.applicationClass(manifest("android:name=\"App\"")));
        assertEquals("Lcom/other/Top;",
                ManifestHardening.applicationClass(manifest("android:name=\"com.other.Top\"")));
    }

    @Test
    public void missingApplicationNameMeansPlatformDefault() throws Exception {
        assertNull(ManifestHardening.applicationClass(manifest("android:label=\"Bench\"")));
        assertNull(ManifestHardening.applicationClass(manifest("")));
    }
}
