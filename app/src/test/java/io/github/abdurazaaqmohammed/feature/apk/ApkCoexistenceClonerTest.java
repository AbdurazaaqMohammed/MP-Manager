package io.github.abdurazaaqmohammed.feature.apk;
import io.github.abdu.domain.apk.ApkCoexistenceCloner;

import com.reandroid.apk.ApkModule;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.chunk.xml.ResXmlElement;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.ui.main.MainActivity;

public class ApkCoexistenceClonerTest {

    /**
     * Regression for the #152 review finding: the previous check used Java
     * identifier rules, so the non-ASCII, {@code $}, and leading-{@code _}
     * names below were accepted even though Android packaging rejects them.
     * Segments must be ASCII {@code [A-Za-z][A-Za-z0-9_]*}.
     */
    @Test
    public void rejectsJavaIdentifierSegmentsAndroidPackagingRejects() {
        String[] invalid = {
                // Non-ASCII letters/digits admitted by Character.isJavaIdentifier*.
                "com.ex\u00e4mple.app",
                "\u03b1com.example.app",
                "com.example.\u4e2d\u6587app",
                "com.example.clone\uFF11",
                // '$' is a Java identifier start/part, but not an Android package char.
                "$com.example.app",
                "com.$example.app",
                "com.example.$clone",
                "com.example.clone$1",
                // '_' may follow a letter, but may not start a segment.
                "_com.example.app",
                "com._example.app",
                "com.example._clone",
                // Structural/punctuation guards retained from the previous check.
                "invalid",
                "com..example",
                ".com.example",
                "com.example.",
                "com.1example.app",
                "com.example.my-app",
                "com.example.my app",
        };
        for (String pkg : invalid) {
            assertFalse("should reject package name: " + pkg,
                    ApkCoexistenceCloner.isValidPackageName(pkg));
        }
        assertFalse(ApkCoexistenceCloner.isValidPackageName(null));
        assertFalse(ApkCoexistenceCloner.isValidPackageName(""));
    }

    @Test
    public void acceptsAsciiPackageNamesPreviouslyConsideredValid() {
        String[] valid = {
                "com.example.clone1",
                "com.orig.app.clone",
                "com.Example.App1",
                "com.ex_ample.my_app2",
                "a.b",
                "com.example.a_b_c9",
        };
        for (String pkg : valid) {
            assertTrue("should accept package name: " + pkg,
                    ApkCoexistenceCloner.isValidPackageName(pkg));
        }
    }

    @Test
    public void renamesPackageAuthoritiesPermissionsAndRelativeComponents() {
        assertTrue(ApkCoexistenceCloner.isValidPackageName("com.example.clone1"));
        assertFalse(ApkCoexistenceCloner.isValidPackageName("invalid"));

        AndroidManifestBlock manifest = new AndroidManifestBlock();
        manifest.setPackageName("com.orig.app");

        ResXmlElement root = manifest.getManifestElement();
        ResXmlElement perm = root.newElement("permission");
        perm.getOrCreateAndroidAttribute("name", AndroidManifestBlock.ID_name)
                .setValueAsString("com.orig.app.permission.INTERNAL");

        ResXmlElement usesPerm23 = root.newElement("uses-permission-sdk-23");
        usesPerm23.getOrCreateAndroidAttribute("name", AndroidManifestBlock.ID_name)
                .setValueAsString("com.orig.app.permission.INTERNAL");

        ResXmlElement app = manifest.getOrCreateApplicationElement();
        ResXmlElement activity = app.newElement("activity");
        activity.getOrCreateAndroidAttribute("name", AndroidManifestBlock.ID_name)
                .setValueAsString(".MainActivity");

        ResXmlElement alias = app.newElement("activity-alias");
        alias.getOrCreateAndroidAttribute("name", AndroidManifestBlock.ID_name)
                .setValueAsString(".Alias");
        alias.getOrCreateAndroidAttribute("targetActivity", 0x01010202)
                .setValueAsString(".MainActivity");

        ResXmlElement provider = app.newElement("provider");
        provider.getOrCreateAndroidAttribute("name", AndroidManifestBlock.ID_name)
                .setValueAsString(".FileProvider");
        provider.getOrCreateAndroidAttribute("authorities", AndroidManifestBlock.ID_authorities)
                .setValueAsString("com.orig.app.fileprovider;other.authority");

        ApkModule module = new ApkModule();
        module.setManifest(manifest);

        ApkCoexistenceCloner.CloneReport report =
                ApkCoexistenceCloner.cloneManifestForCoexistence(module, "com.orig.app.clone");

        assertTrue(report.validStructure());
        assertEquals("com.orig.app.clone", manifest.getPackageName());
        assertEquals(1, report.updatedAuthorities());
        assertEquals(2, report.updatedPermissions());
        assertEquals("com.orig.app.clone.permission.INTERNAL",
                usesPerm23.searchAttributeByResourceId(AndroidManifestBlock.ID_name).getValueAsString());
        assertEquals(4, report.expandedComponents());

        ResXmlAttribute authAttr = provider.searchAttributeByResourceId(AndroidManifestBlock.ID_authorities);
        assertEquals("com.orig.app.clone.fileprovider;com.orig.app.clone.clone.other.authority",
                authAttr.getValueAsString());
        assertEquals("com.orig.app.MainActivity",
                activity.searchAttributeByResourceId(AndroidManifestBlock.ID_name).getValueAsString());
        assertEquals("com.orig.app.clone.permission.INTERNAL",
                perm.searchAttributeByResourceId(AndroidManifestBlock.ID_name).getValueAsString());
        assertEquals("com.orig.app.MainActivity",
                alias.searchAttributeByResourceId(0x01010202).getValueAsString());
    }

    @Test
    public void rejectsNewPackageEqualToOriginal() {
        AndroidManifestBlock manifest = new AndroidManifestBlock();
        manifest.setPackageName("com.orig.app");

        ResXmlElement root = manifest.getManifestElement();
        ResXmlElement perm = root.newElement("permission");
        perm.getOrCreateAndroidAttribute("name", AndroidManifestBlock.ID_name)
                .setValueAsString("com.orig.app.permission.INTERNAL");

        ApkModule module = new ApkModule();
        module.setManifest(manifest);

        try {
            ApkCoexistenceCloner.cloneManifestForCoexistence(module, "com.orig.app");
            fail("expected IllegalArgumentException for new package equal to original");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("com.orig.app"));
        }
        // Rejected before any rewrite, so the manifest is untouched.
        assertEquals("com.orig.app", manifest.getPackageName());
        assertEquals("com.orig.app.permission.INTERNAL",
                perm.searchAttributeByResourceId(AndroidManifestBlock.ID_name).getValueAsString());
    }

    @Test
    public void rewritesBareOriginalPackagePermissionName() {
        AndroidManifestBlock manifest = new AndroidManifestBlock();
        manifest.setPackageName("com.orig.app");

        ResXmlElement root = manifest.getManifestElement();
        ResXmlElement perm = root.newElement("permission");
        perm.getOrCreateAndroidAttribute("name", AndroidManifestBlock.ID_name)
                .setValueAsString("com.orig.app");

        ResXmlElement usesPerm = root.newElement("uses-permission");
        usesPerm.getOrCreateAndroidAttribute("name", AndroidManifestBlock.ID_name)
                .setValueAsString("com.orig.app");

        ResXmlElement app = manifest.getOrCreateApplicationElement();
        ResXmlElement activity = app.newElement("activity");
        activity.getOrCreateAndroidAttribute("name", AndroidManifestBlock.ID_name)
                .setValueAsString(".MainActivity");
        activity.getOrCreateAndroidAttribute("permission", 0x01010006)
                .setValueAsString("com.orig.app");

        ApkModule module = new ApkModule();
        module.setManifest(manifest);

        ApkCoexistenceCloner.CloneReport report =
                ApkCoexistenceCloner.cloneManifestForCoexistence(module, "com.orig.app.clone");

        assertTrue(report.validStructure());
        assertEquals(3, report.updatedPermissions());
        assertEquals("com.orig.app.clone",
                perm.searchAttributeByResourceId(AndroidManifestBlock.ID_name).getValueAsString());
        assertEquals("com.orig.app.clone",
                usesPerm.searchAttributeByResourceId(AndroidManifestBlock.ID_name).getValueAsString());
        assertEquals("com.orig.app.clone",
                activity.searchAttributeByName("permission").getValueAsString());
    }

    @Test
    public void rewritesSelfTargetingOverlayAndInstrumentationTargetPackage() {
        AndroidManifestBlock manifest = new AndroidManifestBlock();
        manifest.setPackageName("com.google.android.contactkeys");

        ResXmlElement root = manifest.getManifestElement();
        ResXmlElement overlay = root.newElement("overlay");
        overlay.getOrCreateAndroidAttribute("targetPackage", 0x01010021)
                .setValueAsString("com.google.android.contactkeys");

        ResXmlElement instrumentation = root.newElement("instrumentation");
        instrumentation.getOrCreateAndroidAttribute("targetPackage", 0x01010021)
                .setValueAsString("com.google.android.contactkeys");

        ApkModule module = new ApkModule();
        module.setManifest(manifest);

        ApkCoexistenceCloner.CloneReport report =
                ApkCoexistenceCloner.cloneManifestForCoexistence(
                        module, "com.google.android.verifier");

        assertTrue(report.validStructure());
        assertEquals("com.google.android.verifier", manifest.getPackageName());
        assertEquals("com.google.android.verifier",
                overlay.searchAttributeByResourceId(0x01010021).getValueAsString());
        assertEquals("com.google.android.verifier",
                instrumentation.searchAttributeByResourceId(0x01010021).getValueAsString());
    }

    @Test
    public void preservesExternalOverlayTargetPackage() {
        AndroidManifestBlock manifest = new AndroidManifestBlock();
        manifest.setPackageName("com.example.theme");

        ResXmlElement root = manifest.getManifestElement();
        ResXmlElement overlay = root.newElement("overlay");
        overlay.getOrCreateAndroidAttribute("targetPackage", 0x01010021)
                .setValueAsString("com.other.app");

        ApkModule module = new ApkModule();
        module.setManifest(manifest);

        ApkCoexistenceCloner.CloneReport report =
                ApkCoexistenceCloner.cloneManifestForCoexistence(module, "com.example.theme.clone");

        assertTrue(report.validStructure());
        assertEquals("com.example.theme.clone", manifest.getPackageName());
        assertEquals("com.other.app",
                overlay.searchAttributeByResourceId(0x01010021).getValueAsString());
    }
}
