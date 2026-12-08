package io.github.abdurazaaqmohammed.feature.apk;

import com.reandroid.apk.ApkModule;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.chunk.xml.ResXmlElement;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ApkCoexistenceClonerTest {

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

        assertTrue(report.validStructure);
        assertEquals("com.orig.app.clone", manifest.getPackageName());
        assertEquals(1, report.updatedAuthorities);
        assertEquals(2, report.updatedPermissions);
        assertEquals("com.orig.app.clone.permission.INTERNAL",
                usesPerm23.searchAttributeByResourceId(AndroidManifestBlock.ID_name).getValueAsString());
        assertEquals(4, report.expandedComponents);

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
}
