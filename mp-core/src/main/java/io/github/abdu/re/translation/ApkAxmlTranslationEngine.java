package io.github.abdu.re.translation;

import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.chunk.xml.ResXmlDocument;
import com.reandroid.arsc.chunk.xml.ResXmlElement;
import com.reandroid.arsc.chunk.xml.ResXmlNode;
import com.reandroid.arsc.chunk.xml.ResXmlTextNode;
import com.reandroid.arsc.value.ValueType;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdu.domain.files.FileSorting;
import io.github.abdu.re.api.ApkXmlTranslationDoc;
import io.github.abdu.util.io.TransferControl;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/**
 * Scans binary Android XML entries inside an APK ({@code AndroidManifest.xml}
 * and {@code res/*.xml}) via ARSCLib to collect raw hardcoded string values
 * (ignoring {@code @string/} references, typed primitives, and technical
 * attribute names) and rewrites only modified entries into a rebuilt APK using
 * {@link ApkZipAlignUtil#rebuildApk}.
 *
 * <p>Documents are never held in memory during editing: only the string list,
 * first-appearance section map, and string-to-entry index are retained, and
 * modified entries are re-parsed on save.</p>
 */
public final class ApkAxmlTranslationEngine {

    private static final int MAX_XML_ENTRY_BYTES = 8 * 1024 * 1024;
    private static final String MANIFEST_ENTRY = "AndroidManifest.xml";

    private static final Set<String> SKIPPED_ATTRS = new HashSet<>(Arrays.asList(
            "package", "name", "theme", "style", "class", "parent", "layout", "id", "tag",
            "permission", "readpermission", "writepermission", "authorities", "process",
            "taskaffinity", "shareduserid", "targetpackage", "targetactivity", "targetclass",
            "backupagent", "appcomponentfactory", "managespaceactivity", "scheme", "host",
            "port", "path", "pathprefix", "pathpattern", "mimetype", "ssp", "sspprefix",
            "ssppattern", "action", "category", "data", "resource", "key", "dependency",
            "fontfamily", "typeface", "transitionname", "interpolator", "propertyname",
            "valuetype", "valuefrom", "valueto", "pathdata", "scaletype", "gravity",
            "orientation", "visibility", "ellipsize", "inputtype", "imeoptions", "autolink",
            "textstyle", "background", "src", "tint", "tintmode", "tilemode",
            "importantforaccessibility", "constraint_referenced_ids", "xmlns",
            "schemalocation", "versionname", "compilesdkversioncodename",
            "platformbuildversionname", "buildid", "coreapp", "configchanges",
            "launchmode", "screenorientation", "windowsoftinputmode", "installlocation",
            "networksecurityconfig", "dataextractionrules", "fullbackupcontent",
            "localeconfig", "shareduserlabel", "zygotepreloadname"
    ));

    /** Immutable scan index for one APK. */
    public static final class Document implements ApkXmlTranslationDoc {
        private final File apkFile;
        private final List<String> uniqueStrings;
        private final Map<String, String> sectionByString;
        private final Map<String, Set<String>> entriesByString;

        Document(File apkFile,
                 List<String> uniqueStrings,
                 Map<String, String> sectionByString,
                 Map<String, Set<String>> entriesByString) {
            this.apkFile = apkFile;
            this.uniqueStrings = Collections.unmodifiableList(uniqueStrings);
            this.sectionByString = Collections.unmodifiableMap(sectionByString);
            this.entriesByString = entriesByString;
        }

        public File getApkFile() {
            return apkFile;
        }

        @Override
        public List<String> getUniqueStrings() {
            return uniqueStrings;
        }

        /** Maps each unique string to the first XML entry path where it appeared. */
        @Override
        public Map<String, String> getSectionByString() {
            return sectionByString;
        }

        /**
         * Rewrites only XML entries containing modified strings and emits a
         * rebuilt APK at {@code outputApk} with old signature files stripped.
         */
        @Override
        public ApkXmlTranslationDoc.SaveResult applyToApk(File outputApk,
                                     Map<String, String> changes,
                                     TransferControl control,
                                     ApkXmlTranslationDoc.ProgressCallback progress) throws IOException {
            ApkZipAlignUtil.ProgressCallback adapted = progress == null
                    ? null : progress::onProgress;
            SaveResult r = applyToApk(outputApk, changes, control, adapted);
            return new ApkXmlTranslationDoc.SaveResult(r.modifiedEntries, r.replacedOccurrences);
        }

        public SaveResult applyToApk(File outputApk,
                                     Map<String, String> changes,
                                     TransferControl control,
                                     ApkZipAlignUtil.ProgressCallback progress) throws IOException {
            if (outputApk == null) throw new IOException("Output APK path is null");
            if (changes == null || changes.isEmpty()) {
                return new SaveResult(0, 0);
            }
            Map<String, String> effectiveChanges = new LinkedHashMap<>();
            Set<String> touchedEntries = new LinkedHashSet<>();
            for (Map.Entry<String, String> e : changes.entrySet()) {
                String orig = e.getKey();
                String next = e.getValue();
                if (orig == null || next == null || next.equals(orig)) continue;
                Set<String> refs = entriesByString.get(orig);
                if (refs == null || refs.isEmpty()) continue;
                effectiveChanges.put(orig, next);
                touchedEntries.addAll(refs);
            }
            if (touchedEntries.isEmpty()) {
                return new SaveResult(0, 0);
            }

            File parent = outputApk.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new IOException("Cannot create output directory: " + parent);
            }
            File workDir = new File(parent != null ? parent : new File("."),
                    ".axml-trans-" + UUID.randomUUID());
            if (!workDir.mkdir()) {
                throw new IOException("Cannot create temp workspace: " + workDir);
            }

            boolean ok = false;
            try {
                Map<String, File> replacements = new HashMap<>();
                int replacedOccurrences = 0;
                int modifiedEntries = 0;

                try (ZipFile zip = new ZipFile(apkFile)) {
                    for (String entryName : touchedEntries) {
                        if (control != null) control.checkpoint();
                        ZipEntry entry = zip.getEntry(entryName);
                        if (entry == null || entry.isDirectory()) continue;
                        byte[] raw = readEntryBounded(zip, entry);
                        if (raw == null || !isBinaryXml(raw)) continue;

                        ResXmlDocument xml = loadBinaryXml(entryName, raw);
                        int count = replaceStrings(xml.getDocumentElement(), effectiveChanges);
                        if (count <= 0) continue;
                        xml.refresh();
                        byte[] outBytes = xml.getBytes();
                        File tmpEntry = File.createTempFile("axml_", ".xml", workDir);
                        try (FileOutputStream fos = new FileOutputStream(tmpEntry)) {
                            fos.write(outBytes);
                        }
                        replacements.put(entryName, tmpEntry);
                        modifiedEntries++;
                        replacedOccurrences += count;
                    }

                    if (replacements.isEmpty()) {
                        return new SaveResult(0, 0);
                    }

                    Set<String> skip = collectSignatureEntries(zip);
                    if (control != null) control.checkpoint();
                    ApkZipAlignUtil.rebuildApk(apkFile, outputApk, replacements,
                            null, null, skip, progress);
                }
                ok = true;
                return new SaveResult(modifiedEntries, replacedOccurrences);
            } finally {
                if (!ok && outputApk.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    outputApk.delete();
                }
                deleteDirQuietly(workDir);
            }
        }
    }

    /** Summary returned after rebuilding an APK with translated binary XML entries. */
    public static final class SaveResult {
        public final int modifiedEntries;
        public final int replacedOccurrences;

        SaveResult(int modifiedEntries, int replacedOccurrences) {
            this.modifiedEntries = modifiedEntries;
            this.replacedOccurrences = replacedOccurrences;
        }
    }

    private ApkAxmlTranslationEngine() {}

    /** Scans {@code apkFile} and indexes hardcoded binary XML strings grouped by file path. */
    public static Document scan(File apkFile, TransferControl control) throws IOException {
        if (apkFile == null || !apkFile.isFile()) {
            throw new IOException("APK file not found: " + apkFile);
        }
        List<String> candidateNames = new ArrayList<>();
        try (ZipFile zip = new ZipFile(apkFile)) {
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                if (control != null) control.checkpoint();
                ZipEntry entry = en.nextElement();
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                if (shouldScanEntry(name)) {
                    candidateNames.add(name);
                }
            }
            candidateNames.sort((a, b) -> {
                boolean ma = MANIFEST_ENTRY.equals(a);
                boolean mb = MANIFEST_ENTRY.equals(b);
                if (ma != mb) return ma ? -1 : 1;
                return FileSorting.compareNaturalIgnoreCase(a, b);
            });

            LinkedHashSet<String> orderedUnique = new LinkedHashSet<>();
            Map<String, String> sectionByString = new LinkedHashMap<>();
            Map<String, Set<String>> entriesByString = new LinkedHashMap<>();

            for (String entryName : candidateNames) {
                if (control != null) control.checkpoint();
                ZipEntry entry = zip.getEntry(entryName);
                if (entry == null) continue;
                byte[] raw = readEntryBounded(zip, entry);
                if (raw == null || !isBinaryXml(raw)) continue;
                try {
                    ResXmlDocument xml = loadBinaryXml(entryName, raw);
                    List<String> found = new ArrayList<>();
                    collectStrings(xml.getDocumentElement(), found);
                    for (String s : found) {
                        if (orderedUnique.add(s)) {
                            sectionByString.put(s, entryName);
                        }
                        entriesByString.computeIfAbsent(s, k -> new LinkedHashSet<>()).add(entryName);
                    }
                } catch (Exception ignored) {
                    // Skip malformed or unsupported XML entries without failing the whole APK scan.
                }
            }
            return new Document(apkFile, new ArrayList<>(orderedUnique), sectionByString, entriesByString);
        }
    }

    /** True for {@code AndroidManifest.xml} and {@code res/*.xml} entries. */
    public static boolean shouldScanEntry(String entryName) {
        if (entryName == null || entryName.isEmpty()) return false;
        if (MANIFEST_ENTRY.equals(entryName)) return true;
        return entryName.startsWith("res/") && entryName.toLowerCase(Locale.ROOT).endsWith(".xml");
    }

    /** Checks the Android binary XML (AXML) little-endian chunk header. */
    public static boolean isBinaryXml(byte[] data) {
        return data != null && data.length >= 8
                && (data[0] & 0xFF) == 0x03 && (data[1] & 0xFF) == 0x00
                && (data[2] & 0xFF) >= 0x08 && (data[3] & 0xFF) == 0x00;
    }

    static boolean isSkippedAttribute(String elementName, String attrName) {
        if (attrName == null || attrName.isEmpty()) return true;
        int colon = attrName.indexOf(':');
        String local = colon >= 0 ? attrName.substring(colon + 1) : attrName;
        String lower = local.toLowerCase(Locale.ROOT);
        if (lower.startsWith("layout_")) return true;
        if (SKIPPED_ATTRS.contains(lower)) return true;
        return "value".equals(lower) && "meta-data".equalsIgnoreCase(elementName);
    }

    static boolean isSignatureEntry(String name) {
        if (name == null || !name.startsWith("META-INF/")) return false;
        String entry = name.substring("META-INF/".length());
        String upper = entry.toUpperCase(Locale.ROOT);
        return upper.endsWith(".SF") || upper.endsWith(".RSA") || upper.endsWith(".DSA")
                || upper.endsWith(".EC") || upper.equals("MANIFEST.MF");
    }

    private static ResXmlDocument loadBinaryXml(String entryName, byte[] raw) throws IOException {
        if (MANIFEST_ENTRY.equals(entryName)) {
            return AndroidManifestBlock.load(new ByteArrayInputStream(raw));
        }
        ResXmlDocument doc = new ResXmlDocument();
        doc.readBytes(new ByteArrayInputStream(raw));
        return doc;
    }

    private static void collectStrings(ResXmlElement element, List<String> out) {
        if (element == null) return;
        String elemName = element.getName();
        Iterator<ResXmlAttribute> attrs = element.getAttributes();
        while (attrs != null && attrs.hasNext()) {
            ResXmlAttribute attr = attrs.next();
            if (attr == null || attr.getValueType() != ValueType.STRING) continue;
            if (isSkippedAttribute(elemName, attr.getName())) continue;
            String val = attr.getValueAsString();
            if (val != null && !val.trim().isEmpty()) {
                out.add(val);
            }
        }
        Iterator<ResXmlNode> children = element.iterator();
        while (children != null && children.hasNext()) {
            ResXmlNode child = children.next();
            if (child instanceof ResXmlTextNode textNode) {
                if (textNode.isText()) {
                    String text = textNode.getText();
                    if (text != null && !text.trim().isEmpty()) {
                        out.add(text);
                    }
                }
            } else if (child instanceof ResXmlElement childElem) {
                collectStrings(childElem, out);
            }
        }
    }

    private static int replaceStrings(ResXmlElement element, Map<String, String> changes) {
        if (element == null) return 0;
        int replaced = 0;
        String elemName = element.getName();
        Iterator<ResXmlAttribute> attrs = element.getAttributes();
        while (attrs != null && attrs.hasNext()) {
            ResXmlAttribute attr = attrs.next();
            if (attr == null || attr.getValueType() != ValueType.STRING) continue;
            if (isSkippedAttribute(elemName, attr.getName())) continue;
            String oldVal = attr.getValueAsString();
            String newVal = oldVal != null ? changes.get(oldVal) : null;
            if (newVal != null && !newVal.equals(oldVal)) {
                attr.setValueAsString(newVal);
                replaced++;
            }
        }
        Iterator<ResXmlNode> children = element.iterator();
        while (children != null && children.hasNext()) {
            ResXmlNode child = children.next();
            if (child instanceof ResXmlTextNode textNode) {
                if (textNode.isText()) {
                    String oldVal = textNode.getText();
                    String newVal = oldVal != null ? changes.get(oldVal) : null;
                    if (newVal != null && !newVal.equals(oldVal)) {
                        textNode.setText(newVal);
                        replaced++;
                    }
                }
            } else if (child instanceof ResXmlElement childElem) {
                replaced += replaceStrings(childElem, changes);
            }
        }
        return replaced;
    }

    private static Set<String> collectSignatureEntries(ZipFile zip) {
        Set<String> skip = new HashSet<>();
        Enumeration<? extends ZipEntry> en = zip.entries();
        while (en.hasMoreElements()) {
            String name = en.nextElement().getName();
            if (isSignatureEntry(name)) skip.add(name);
        }
        return skip;
    }

    private static byte[] readEntryBounded(ZipFile zip, ZipEntry entry) throws IOException {
        long declared = entry.getSize();
        if (declared > MAX_XML_ENTRY_BYTES) return null;
        try (InputStream in = zip.getInputStream(entry);
             ByteArrayOutputStream out = new ByteArrayOutputStream(
                     declared > 0 ? (int) Math.min(declared, 65536) : 4096)) {
            byte[] buf = new byte[8192];
            int total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_XML_ENTRY_BYTES) return null;
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    private static void deleteDirQuietly(File dir) {
        if (dir == null || !dir.exists()) return;
        File[] children = dir.listFiles();
        if (children != null) {
            for (File child : children) {
                if (child.isDirectory()) deleteDirQuietly(child);
                else //noinspection ResultOfMethodCallIgnored
                    child.delete();
            }
        }
        //noinspection ResultOfMethodCallIgnored
        dir.delete();
    }
}
