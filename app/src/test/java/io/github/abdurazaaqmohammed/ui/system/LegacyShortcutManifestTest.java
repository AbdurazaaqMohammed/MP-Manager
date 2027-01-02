package io.github.abdurazaaqmohammed.ui.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import javax.xml.parsers.DocumentBuilderFactory;
import io.github.abdu.ui.system.LogcatActivity;
import io.github.abdu.ui.system.ToolShortcutActivity;
import io.github.abdu.ui.system.WifiManagerActivity;

public class LegacyShortcutManifestTest {
    private static final String ANDROID = "http://schemas.android.com/apk/res/android";
    private static final String PREFIX = "io.github.abdurazaaqmohammed.";

    @Test
    public void toolShortcutKeepsLegacyComponent() throws Exception {
        assertAlias("ToolShortcutActivity", true);
    }

    @Test
    public void dnsShortcutKeepsLegacyComponent() throws Exception {
        Element target = assertAlias("WifiManagerActivity", true);
        NodeList filters = target.getElementsByTagName("intent-filter");
        int dnsFilters = 0;
        for (int i = 0; i < filters.getLength(); i++) {
            Element filter = (Element) filters.item(i);
            NodeList actions = filter.getElementsByTagName("action");
            for (int j = 0; j < actions.getLength(); j++) {
                Element action = (Element) actions.item(j);
                if ((PREFIX + "MPManager.APPLY_DNS_PROFILE")
                        .equals(action.getAttributeNS(ANDROID, "name"))) {
                    dnsFilters++;
                    NodeList categories = filter.getElementsByTagName("category");
                    boolean hasDefault = false;
                    for (int k = 0; k < categories.getLength(); k++) {
                        Element category = (Element) categories.item(k);
                        hasDefault |= "android.intent.category.DEFAULT"
                                .equals(category.getAttributeNS(ANDROID, "name"));
                    }
                    assertTrue("Keep the DNS default category", hasDefault);
                }
            }
        }
        assertEquals("Keep one DNS action on the moved target", 1, dnsFilters);
    }

    @Test
    public void logcatShortcutKeepsLegacyComponent() throws Exception {
        assertAlias("LogcatActivity", false);
    }

    private static Element assertAlias(String activity, boolean exported) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Document manifest = factory.newDocumentBuilder().parse(manifestPath().toFile());
        String targetName = "io.github.abdu.ui.system." + activity;
        Element target = findComponent(manifest, "activity", targetName);
        Element alias = findComponent(manifest, "activity-alias", PREFIX + "feature.system." + activity);
        assertEquals(targetName, alias.getAttributeNS(ANDROID, "targetActivity"));
        assertEquals(Boolean.toString(exported), alias.getAttributeNS(ANDROID, "exported"));
        assertEquals(Boolean.toString(exported), target.getAttributeNS(ANDROID, "exported"));
        assertEquals(target.getParentNode(), alias.getParentNode());
        assertTrue("Declare the target before its alias",
                (target.compareDocumentPosition(alias) & Node.DOCUMENT_POSITION_FOLLOWING) != 0);
        assertEquals("Keep only name, targetActivity, and exported overrides", 3,
                alias.getAttributes().getLength());
        assertEquals("Do not duplicate intent filters or add metadata", 0,
                alias.getElementsByTagName("*").getLength());
        return target;
    }

    private static Element findComponent(Document manifest, String tag, String name) {
        NodeList components = manifest.getElementsByTagName("*");
        Element found = null;
        for (int i = 0; i < components.getLength(); i++) {
            Element component = (Element) components.item(i);
            if (!"activity".equals(component.getTagName())
                    && !"activity-alias".equals(component.getTagName())) continue;
            if (name.equals(component.getAttributeNS(ANDROID, "name"))) {
                assertNull("Duplicate component: " + name, found);
                found = component;
            }
        }
        assertNotNull("Missing component: " + name, found);
        assertEquals("Keep the component type: " + name, tag, found.getTagName());
        return found;
    }

    private static Path manifestPath() {
        Path start = Paths.get(System.getProperty("user.dir")).toAbsolutePath();
        for (Path dir = start; dir != null; dir = dir.getParent()) {
            Path manifest = dir.resolve("app/src/main/AndroidManifest.xml");
            if (Files.isRegularFile(manifest)) return manifest;
        }
        throw new IllegalStateException("Repository root not found from " + start);
    }
}
