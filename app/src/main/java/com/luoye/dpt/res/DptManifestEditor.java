package com.luoye.dpt.res;

import android.content.Context;

import com.apk.axml.ResourceTableParser;
import com.apk.axml.aXMLDecoder;
import com.apk.axml.aXMLEncoder;
import com.apk.axml.aXMLUtils.StringPoolChunk;
import com.apk.axml.serializableItems.ResEntry;

import com.luoye.dpt.config.ShellConfig;
import com.luoye.dpt.util.LogUtils;
import com.luoye.dpt.util.StringUtils;

import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;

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
 * Binary manifest reader and writer for the ported dpt-shell processor.
 * Uses the app's own aXML decoder/encoder instead of the desktop ManifestEditor jar.
 */
public final class DptManifestEditor {

    private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";

    private DptManifestEditor() {
    }

    private static final class ManifestDoc {
        Document document;
        List<ResEntry> resources;
        StringPoolChunk.Encoding encoding;
    }

    public static String getPackageName(File manifestFile, File resourcesFile) {
        return getRootAttribute(manifestFile, resourcesFile, "package", false);
    }

    public static String getApplicationName(File manifestFile, File resourcesFile) {
        return getApplicationAttribute(manifestFile, resourcesFile, "name");
    }

    public static String getAppComponentFactory(File manifestFile, File resourcesFile) {
        return getApplicationAttribute(manifestFile, resourcesFile, "appComponentFactory");
    }

    private static String getRootAttribute(File manifestFile, File resourcesFile, String name, boolean androidNs) {
        try {
            ManifestDoc doc = read(manifestFile, resourcesFile);
            Element root = doc.document.getDocumentElement();
            if (root == null) {
                return null;
            }
            if (androidNs) {
                return root.getAttributeNS(ANDROID_NS, name);
            }
            String value = root.getAttribute(name);
            return value == null || value.isEmpty() ? null : value;
        } catch (Exception e) {
            return null;
        }
    }

    private static String getApplicationAttribute(File manifestFile, File resourcesFile, String attr) {
        try {
            ManifestDoc doc = read(manifestFile, resourcesFile);
            Element application = firstApplication(doc.document);
            if (application == null) {
                return null;
            }
            String value = application.getAttributeNS(ANDROID_NS, attr);
            if (value == null || value.isEmpty()) {
                value = application.getAttribute("android:" + attr);
            }
            if (value == null || value.isEmpty()) {
                value = application.getAttribute(attr);
            }
            return value == null || value.isEmpty() ? null : value;
        } catch (Exception e) {
            return null;
        }
    }

    public static void writeApplicationName(File manifestFile, File resourcesFile, Context context, String newName)
            throws IOException {
        setApplicationAttribute(manifestFile, resourcesFile, context, "name", newName);
    }

    public static void writeAppComponentFactory(File manifestFile, File resourcesFile, Context context, String newName)
            throws IOException {
        setApplicationAttribute(manifestFile, resourcesFile, context, "appComponentFactory", newName);
    }

    public static void setExtractNativeLibs(File manifestFile, File resourcesFile, Context context)
            throws IOException {
        setApplicationAttribute(manifestFile, resourcesFile, context, "extractNativeLibs", "true");
    }

    public static void setDebuggable(File manifestFile, File resourcesFile, Context context, boolean debuggable)
            throws IOException {
        setApplicationAttribute(manifestFile, resourcesFile, context, "debuggable", debuggable ? "true" : "false");
    }

    /**
     * Applies all shell manifest edits in one decode/encode pass.
     * Returns {packageName, originalApplicationName, originalAppComponentFactory}.
     */
    public static String[] editForShell(File manifestFile, File resourcesFile, Context context,
                                        boolean debuggable, boolean useAcf) throws IOException {
        ManifestDoc doc = read(manifestFile, resourcesFile);
        Element root = doc.document.getDocumentElement();
        String packageName = root == null ? null : root.getAttribute("package");
        Element application = firstApplication(doc.document);
        if (application == null) {
            throw new IOException("AndroidManifest.xml has no <application> element");
        }
        String originalAppName = getApplicationAttribute(application, "name");
        String originalAcfName = getApplicationAttribute(application, "appComponentFactory");

        String shellPackage;
        if (packageName == null || packageName.trim().isEmpty()) {
            shellPackage = StringUtils.generateIdentifier(10);
        } else {
            shellPackage = packageName + ".shell";
        }
        ShellConfig.getInstance().setShellPackageName(shellPackage);
        LogUtils.info("Shell package name: %s", shellPackage);

        application.setAttributeNS(ANDROID_NS, "android:name", shellPackage + ".ProxyApplication");
        if (useAcf) {
            application.setAttributeNS(ANDROID_NS, "android:appComponentFactory",
                    shellPackage + ".ProxyComponentFactory");
        }
        if (debuggable) {
            application.setAttributeNS(ANDROID_NS, "android:debuggable", "true");
        }
        application.setAttributeNS(ANDROID_NS, "android:extractNativeLibs", "true");
        writeEncoded(manifestFile, doc, context);
        return new String[]{packageName, originalAppName, originalAcfName};
    }

    private static String getApplicationAttribute(Element application, String attr) {
        String value = application.getAttributeNS(ANDROID_NS, attr);
        if (value == null || value.isEmpty()) {
            value = application.getAttribute("android:" + attr);
        }
        if (value == null || value.isEmpty()) {
            value = application.getAttribute(attr);
        }
        return value == null || value.isEmpty() ? null : value;
    }

    private static void writeEncoded(File manifestFile, ManifestDoc doc, Context context) throws IOException {
        sortAttributes(doc.document);
        String xml = serialize(doc.document);
        byte[] encoded;
        try {
            encoded = new aXMLEncoder().encodeString(xml, context, doc.resources, doc.encoding);
        } catch (Exception e) {
            throw new IOException("Cannot encode AndroidManifest.xml: " + e.getMessage(), e);
        }
        try (FileOutputStream out = new FileOutputStream(manifestFile)) {
            out.write(encoded);
        }
    }

    private static void setApplicationAttribute(File manifestFile, File resourcesFile, Context context,
                                                String attr, String value) throws IOException {
        ManifestDoc doc = read(manifestFile, resourcesFile);
        Element application = firstApplication(doc.document);
        if (application == null) {
            throw new IOException("AndroidManifest.xml has no <application> element");
        }
        application.setAttributeNS(ANDROID_NS, "android:" + attr, value);
        writeEncoded(manifestFile, doc, context);
    }

    private static ManifestDoc read(File manifestFile, File resourcesFile) throws IOException {
        byte[] manifest = readAll(manifestFile);
        List<ResEntry> resources = null;
        if (resourcesFile != null && resourcesFile.isFile()) {
            try (InputStream in = new FileInputStream(resourcesFile)) {
                resources = new ResourceTableParser(in).parse();
            } catch (Exception ignored) {
                // Symbolic references then decode as raw @refs; literal strings still work.
            }
        }
        String decoded;
        try {
            decoded = new aXMLDecoder(new ByteArrayInputStream(manifest), resources).decodeAsString();
        } catch (Exception e) {
            throw new IOException("Cannot decode AndroidManifest.xml", e);
        }
        ManifestDoc doc = new ManifestDoc();
        doc.resources = resources;
        doc.encoding = poolEncoding(manifest);
        try {
            doc.document = newBuilder().parse(new InputSource(new StringReader(decoded)));
        } catch (Exception e) {
            throw new IOException("Cannot parse decoded AndroidManifest.xml", e);
        }
        return doc;
    }

    /**
     * Sorts attributes by android resource id like aapt2 does. Newer Android
     * parsers can miss out-of-order attributes such as application name.
     */
    private static void sortAttributes(Document document) {
        NodeList elements = document.getElementsByTagName("*");
        for (int i = 0; i < elements.getLength(); i++) {
            Node node = elements.item(i);
            if (!(node instanceof Element)) {
                continue;
            }
            Element element = (Element) node;
            NamedNodeMap attrs = element.getAttributes();
            if (attrs == null || attrs.getLength() < 2) {
                continue;
            }
            java.util.List<Attr> list = new java.util.ArrayList<>();
            for (int j = 0; j < attrs.getLength(); j++) {
                Node attr = attrs.item(j);
                if (attr instanceof Attr) {
                    list.add((Attr) attr);
                }
            }
            java.util.Collections.sort(list, (a, b) -> {
                int cmp = Integer.compare(attributeResourceId(a), attributeResourceId(b));
                if (cmp != 0) {
                    return cmp;
                }
                String an = a.getNodeName();
                String bn = b.getNodeName();
                return an.compareTo(bn);
            });
            for (Attr attr : list) {
                element.removeAttributeNode(attr);
            }
            for (Attr attr : list) {
                element.setAttributeNode(attr);
            }
        }
    }

    private static int attributeResourceId(Attr attr) {
        String ns = attr.getNamespaceURI();
        if (ns == null || ns.isEmpty()) {
            return 0;
        }
        if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(ns)) {
            return -1;
        }
        if (!ANDROID_NS.equals(ns)) {
            return Integer.MAX_VALUE - 1;
        }
        String name = attr.getLocalName() != null ? attr.getLocalName() : attr.getNodeName();
        try {
            java.lang.reflect.Field field = android.R.attr.class.getField(name);
            return field.getInt(null);
        } catch (Throwable ignored) {
            return Integer.MAX_VALUE;
        }
    }

    private static Element firstApplication(Document document) {
        Element root = document.getDocumentElement();
        if (root == null) {
            return null;
        }
        NodeList nodes = root.getElementsByTagName("application");
        if (nodes.getLength() == 0) {
            return null;
        }
        return (Element) nodes.item(0);
    }

    private static StringPoolChunk.Encoding poolEncoding(byte[] manifest) {
        if (manifest.length < 28) {
            return null;
        }
        int flags = (manifest[24] & 0xFF)
                | ((manifest[25] & 0xFF) << 8)
                | ((manifest[26] & 0xFF) << 16)
                | ((manifest[27] & 0xFF) << 24);
        return (flags & 0x100) != 0 ? StringPoolChunk.Encoding.UTF8 : StringPoolChunk.Encoding.UNICODE;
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
            throw new IOException("Cannot serialize AndroidManifest.xml", e);
        }
    }

    private static byte[] readAll(File file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        }
        return out.toByteArray();
    }
}
