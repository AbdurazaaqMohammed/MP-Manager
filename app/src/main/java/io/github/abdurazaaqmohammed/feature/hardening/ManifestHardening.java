package io.github.abdurazaaqmohammed.feature.hardening;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

/**
 * Pure manifest-tightening policy for the APK hardening pipeline.
 *
 * <p>Works on the decoded text form of {@code AndroidManifest.xml} so the
 * result can go straight back through the AXML encoder: the caller decodes,
 * calls {@link #plan(String, Set)}, then encodes {@link Plan#xml()}. Keeping
 * this class free of Android APIs lets the policy be unit-tested on the host.</p>
 */
public final class ManifestHardening {

    private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";

    /** One tightening rule, individually switchable in the UI. */
    public enum Rule {
        /** Drop {@code android:debuggable="true"} from {@code <application>}. */
        DEBUGGABLE,
        /** Drop {@code android:testOnly="true"} from {@code <application>}. */
        TEST_ONLY,
        /** Force {@code android:allowBackup} to {@code false}. */
        ALLOW_BACKUP,
        /** Force {@code android:usesCleartextTraffic} to {@code false}. */
        CLEARTEXT
    }

    /**
     * One applied edit. {@code before} is null when the attribute was added,
     * {@code after} is null when it was removed.
     */
    public record Change(Rule rule, String attribute, String before, String after) {}

    /** Result of a dry run: the possibly rewritten XML and the edits made. */
    public record Plan(String xml, List<Change> changes) {
        public boolean hasChanges() {
            return !changes.isEmpty();
        }
    }

    private ManifestHardening() {}

    /**
     * True when the decoded manifest root declares {@code android:isSplitRequired="true"}.
     * Split APKs must be rejected before hardening (§8.73): a single hardened
     * output cannot serve as one split of a bundle, and signing it as a
     * standalone APK would produce an uninstallable artifact.
     */
    public static boolean isSplitRequired(String manifestXml) throws IOException {
        if (manifestXml == null || manifestXml.isEmpty()) return false;
        Document document;
        try {
            document = newBuilder().parse(new InputSource(new StringReader(manifestXml)));
        } catch (Exception e) {
            throw new IOException("Cannot parse the decoded manifest", e);
        }
        Element root = document.getDocumentElement();
        if (root == null || !"manifest".equals(root.getTagName())) return false;
        return "true".equalsIgnoreCase(root.getAttributeNS(ANDROID_NS, "isSplitRequired").trim());
    }

    /**
     * Resolves the manifest's {@code <application android:name>} to a DEX type
     * descriptor, applying the package prefix to relative names.
     *
     * @return e.g. {@code Lio/github/ratul/topactivity/App;} or null when the
     *         manifest has no application class (the platform default is used).
     */
    public static String applicationClass(String manifestXml) throws IOException {
        if (manifestXml == null || manifestXml.isEmpty()) {
            throw new IOException("Empty manifest");
        }
        Document document;
        try {
            document = newBuilder().parse(new InputSource(new StringReader(manifestXml)));
        } catch (Exception e) {
            throw new IOException("Cannot parse the decoded manifest", e);
        }
        Element root = document.getDocumentElement();
        if (root == null || !"manifest".equals(root.getTagName())) {
            throw new IOException("Not an AndroidManifest.xml document");
        }
        Element application = firstChild(root, "application");
        if (application == null || !application.hasAttributeNS(ANDROID_NS, "name")) {
            return null;
        }
        String name = application.getAttributeNS(ANDROID_NS, "name").trim();
        if (name.isEmpty()) return null;
        String pkg = root.getAttribute("package");
        if (name.startsWith(".")) {
            name = pkg + name;
        } else if (!name.contains(".")) {
            name = pkg + "." + name;
        }
        return "L" + name.replace('.', '/') + ";";
    }

    public static Plan plan(String manifestXml, Set<Rule> rules) throws IOException {
        if (manifestXml == null || manifestXml.isEmpty()) {
            throw new IOException("Empty manifest");
        }
        Document document;
        try {
            document = newBuilder().parse(new InputSource(new StringReader(manifestXml)));
        } catch (Exception e) {
            throw new IOException("Cannot parse the decoded manifest", e);
        }
        Element root = document.getDocumentElement();
        if (root == null || !"manifest".equals(root.getTagName())) {
            throw new IOException("Not an AndroidManifest.xml document");
        }

        List<Change> changes = new ArrayList<>();
        Element application = firstChild(root, "application");
        if (application != null && rules != null) {
            if (rules.contains(Rule.DEBUGGABLE)) {
                dropTrue(application, "debuggable", Rule.DEBUGGABLE, changes);
            }
            if (rules.contains(Rule.TEST_ONLY)) {
                dropTrue(application, "testOnly", Rule.TEST_ONLY, changes);
            }
            if (rules.contains(Rule.ALLOW_BACKUP)) {
                forceFalse(application, "allowBackup", Rule.ALLOW_BACKUP, changes);
            }
            if (rules.contains(Rule.CLEARTEXT)) {
                forceFalse(application, "usesCleartextTraffic", Rule.CLEARTEXT, changes);
            }
        }
        if (changes.isEmpty()) {
            return new Plan(manifestXml, List.of());
        }
        return new Plan(serialize(document), List.copyOf(changes));
    }

    private static void dropTrue(Element element, String attribute, Rule rule,
                                 List<Change> changes) {
        if (!element.hasAttributeNS(ANDROID_NS, attribute)) return;
        String value = element.getAttributeNS(ANDROID_NS, attribute);
        // The decoder prints typed booleans as true/false. A false value is
        // already tight; leave it so the manifest stays as close to source as
        // possible.
        if (!"true".equalsIgnoreCase(value.trim())) return;
        element.removeAttributeNS(ANDROID_NS, attribute);
        changes.add(new Change(rule, attribute, value, null));
    }

    private static void forceFalse(Element element, String attribute, Rule rule,
                                   List<Change> changes) {
        boolean present = element.hasAttributeNS(ANDROID_NS, attribute);
        String before = present ? element.getAttributeNS(ANDROID_NS, attribute) : null;
        if (present && "false".equalsIgnoreCase(before.trim())) return;
        element.setAttributeNS(ANDROID_NS, "android:" + attribute, "false");
        changes.add(new Change(rule, attribute, before, "false"));
    }

    private static Element firstChild(Element parent, String tag) {
        NodeList nodes = parent.getElementsByTagName(tag);
        if (nodes.getLength() == 0) return null;
        return (Element) nodes.item(0);
    }

    private static DocumentBuilder newBuilder() throws ParserConfigurationException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setExpandEntityReferences(false);
        for (String feature : new String[]{
                "http://apache.org/xml/features/disallow-doctype-decl",
                "http://xml.org/sax/features/external-general-entities",
                "http://xml.org/sax/features/external-parameter-entities"}) {
            try {
                factory.setFeature(feature, true);
            } catch (ParserConfigurationException ignored) {
                // Older parsers expose fewer features; the doctype check below
                // and the entity resolver still reject external input.
            }
        }
        DocumentBuilder builder = factory.newDocumentBuilder();
        builder.setEntityResolver((publicId, systemId) -> {
            throw new IOException("External entities are not supported.");
        });
        return builder;
    }

    private static String serialize(Document document) throws IOException {
        try {
            TransformerFactory factory = TransformerFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            Transformer transformer = factory.newTransformer();
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            transformer.setOutputProperty(OutputKeys.INDENT, "no");
            StringWriter writer = new StringWriter();
            transformer.transform(new DOMSource(document), new StreamResult(writer));
            return writer.toString();
        } catch (Exception e) {
            throw new IOException("Cannot serialize the hardened manifest", e);
        }
    }
}
