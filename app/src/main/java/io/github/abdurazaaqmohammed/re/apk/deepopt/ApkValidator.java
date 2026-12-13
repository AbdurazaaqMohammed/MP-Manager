package io.github.abdurazaaqmohammed.re.apk.deepopt;

import io.github.abdurazaaqmohammed.re.apk.deepopt.DexIndex;
import io.github.abdurazaaqmohammed.re.apk.deepopt.ReferenceExtractor;
import io.github.abdurazaaqmohammed.re.apk.deepopt.ResourceTableIndex;

import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.reandroid.apk.ApkModule;
import com.reandroid.apk.DexFileInputSource;
import com.reandroid.archive.InputSource;
import com.reandroid.arsc.array.ResValueMapArray;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.chunk.xml.ResXmlDocument;
import com.reandroid.arsc.chunk.xml.ResXmlElement;
import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ResValueMap;
import com.reandroid.arsc.value.ValueType;

import io.github.abdurazaaqmohammed.util.io.TransferControl;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Post-build verification. Re-parses the OUTPUT apk and checks:
 * <ol>
 *   <li>the manifest is present, parseable, and every attribute/reference resolves</li>
 *   <li>every binary XML under res/ or r/ resolves its attribute names and references</li>
 *   <li>the resource table re-parses, kept entries/styles/parents resolve, and referenced res files exist</li>
 *   <li>every rebuilt dex re-parses cleanly into a fresh {@link DexIndex} with no dangling class/method/field refs</li>
 *   <li>every resource ID still present in rebuilt dex code/fields/annotations resolves to a live resource</li>
 * </ol>
 * Any failure aborts the deep run; the caller falls back to a repack-only output.
 */
public final class ApkValidator {

    private ApkValidator() {
    }

    public static void validate(File outFile, DexIndex index, Set<String> keptClasses,
                                Set<String> keptMethodKeys, Set<String> keptFieldKeys) throws Exception {
        validate(outFile, index, keptClasses, keptMethodKeys, keptFieldKeys, null, null);
    }

    public static void validate(File outFile, DexIndex index, Set<String> keptClasses,
                                Set<String> keptMethodKeys, Set<String> keptFieldKeys,
                                Set<Integer> originalResourceIds) throws Exception {
        validate(outFile, index, keptClasses, keptMethodKeys, keptFieldKeys, originalResourceIds, null);
    }

    public static void validate(File outFile, DexIndex index, Set<String> keptClasses,
                                Set<String> keptMethodKeys, Set<String> keptFieldKeys,
                                Set<Integer> originalResourceIds,
                                Set<String> originalResFilePaths) throws Exception {
        validate(outFile, index, keptClasses, keptMethodKeys, keptFieldKeys,
                originalResourceIds, originalResFilePaths, index != null, null);
    }

    public static void validate(File outFile, DexIndex index, Set<String> keptClasses,
                                Set<String> keptMethodKeys, Set<String> keptFieldKeys,
                                Set<Integer> originalResourceIds,
                                Set<String> originalResFilePaths,
                                boolean checkDanglingRefs,
                                TransferControl control) throws Exception {
        boolean hasTable = false;
        Set<Integer> liveResourceIds = Collections.emptySet();
        Set<Integer> tablePackageIds = Collections.emptySet();
        Set<Integer> knownResIds = Collections.emptySet();

        try (ApkModule module = ApkModule.loadApkFile(outFile)) {
            if (control != null) control.checkpoint();
            module.setLoadDefaultFramework(false);
            if (!module.hasAndroidManifest())
                throw new IOException("Output APK has no parseable AndroidManifest.xml");

            ResourceTableIndex tableIndex = null;
            if (module.hasTableBlock()) {
                try {
                    tableIndex = ResourceTableIndex.build(module.getTableBlock(), module.getPackageName());
                } catch (Exception e) {
                    throw new IOException("resources.arsc failed to re-parse: " + e, e);
                }
            }

            if (tableIndex != null) {
                hasTable = true;
                verifyManifestReferences(module, tableIndex);
                verifyXmlReferences(module, tableIndex, control);
                verifyResources(module, tableIndex, originalResFilePaths);

                liveResourceIds = new HashSet<>(tableIndex.byId.size());
                for (Integer id : tableIndex.byId.keySet()) {
                    ResourceEntry entry = tableIndex.byId.get(id);
                    if (entry == null) continue;
                    for (Entry config : entry) {
                        if (config != null && !config.isNull()) {
                            liveResourceIds.add(id);
                            break;
                        }
                    }
                }
                tablePackageIds = tableIndex.packageIds();
                knownResIds = originalResourceIds != null
                        ? originalResourceIds
                        : new HashSet<>(tableIndex.byId.keySet());
            }
        }

        validateDexStreaming(outFile, index, checkDanglingRefs, hasTable,
                liveResourceIds, tablePackageIds, knownResIds, control);
    }

    private static void validateDexStreaming(File outFile, DexIndex originalIndex,
                                             boolean checkDanglingRefs, boolean hasTable,
                                             Set<Integer> liveResourceIds, Set<Integer> tablePackageIds,
                                             Set<Integer> knownResIds, TransferControl control)
            throws IOException {
        IntPredicate resFilter = hasTable
                ? id -> (id >>> 24) >= 0x02
                && tablePackageIds.contains(id >>> 24)
                && knownResIds.contains(id)
                : null;

        try (ZipFile zip = new ZipFile(outFile)) {
            List<ZipEntry> dexEntries = new ArrayList<>();
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name != null && name.matches("classes\\d*\\.dex")) {
                    dexEntries.add(entry);
                }
            }

            Set<Integer> dexIds = new HashSet<>();
            if (checkDanglingRefs && originalIndex != null) {
                DexIndex rebuiltIndex = new DexIndex();
                for (ZipEntry dexEntry : dexEntries) {
                    if (control != null) control.checkpoint();
                    DexBackedDexFile dex = readDex(zip, dexEntry);
                    rebuiltIndex.indexForValidation(dex);
                }
                Set<String> violations = new HashSet<>();
                for (ZipEntry dexEntry : dexEntries) {
                    if (control != null) control.checkpoint();
                    DexBackedDexFile dex = readDex(zip, dexEntry);
                    int checked = 0;
                    for (ClassDef classDef : dex.getClasses()) {
                        if (control != null && (++checked & 0x7F) == 0) control.checkpoint();
                        verifyClassRefs(classDef, originalIndex, rebuiltIndex, violations);
                        if (resFilter != null) {
                            ResourceRootScanner.scanClassForResIds(classDef, resFilter, dexIds);
                        }
                    }
                }
                if (!violations.isEmpty()) {
                    throw new IOException("Dangling references in output: " + violations);
                }
            } else {
                for (ZipEntry dexEntry : dexEntries) {
                    if (control != null) control.checkpoint();
                    DexBackedDexFile dex = readDex(zip, dexEntry);
                    int checked = 0;
                    for (ClassDef classDef : dex.getClasses()) {
                        if (control != null && (++checked & 0x7F) == 0) control.checkpoint();
                        if (resFilter != null) {
                            ResourceRootScanner.scanClassForResIds(classDef, resFilter, dexIds);
                        }
                    }
                }
            }

            if (hasTable) {
                for (int id : dexIds) {
                    if (!liveResourceIds.contains(id)) {
                        throw new IOException("DEX resource reference resource 0x"
                                + Integer.toHexString(id) + " was removed but is still referenced");
                    }
                }
            }
        }
    }

    private static DexBackedDexFile readDex(ZipFile zip, ZipEntry entry) throws IOException {
        byte[] bytes;
        try (InputStream is = zip.getInputStream(entry); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = is.read(buf)) != -1) bos.write(buf, 0, len);
            bytes = bos.toByteArray();
        }
        return new DexBackedDexFile(DexIndex.opcodesForDex(bytes), bytes);
    }

    /** Every icon/label/theme and element/attribute reference in AndroidManifest.xml must resolve to a live entry. */
    private static void verifyManifestReferences(ApkModule module, ResourceTableIndex tableIndex) throws IOException {
        AndroidManifestBlock manifest = module.getAndroidManifest();
        checkLive(tableIndex, manifest.getIconResourceId(), "manifest icon");
        checkLive(tableIndex, manifest.getRoundIconResourceId(), "manifest round icon");
        Integer label = manifest.getApplicationLabelReference();
        if (label != null) checkLive(tableIndex, label, "manifest label");
        if (manifest.getManifestElement() != null) {
            verifyXmlElement(tableIndex, manifest.getManifestElement(), "AndroidManifest.xml");
        }
    }

    private static void verifyXmlReferences(ApkModule module, ResourceTableIndex tableIndex,
                                            TransferControl control) throws IOException {
        Set<String> resFilePaths = DeepOptimizer.collectResFilePaths(module);
        int checked = 0;
        for (InputSource source : module.getInputSources()) {
            if (control != null && (++checked & 0x3F) == 0) control.checkpoint();
            String name = source.getName();
            if (name == null) continue;
            if (!name.startsWith("res/") && !name.startsWith("r/") && !resFilePaths.contains(name)) continue;
            if (DeepOptimizer.isKnownBinaryResAsset(name)) continue;
            if (!DeepOptimizer.hasBinaryXmlMagic(source)) continue;
            byte[] bytes;
            try (InputStream is = source.openStream(); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int len;
                while ((len = is.read(buf)) != -1) bos.write(buf, 0, len);
                bytes = bos.toByteArray();
            }
            if (!DeepOptimizer.isBinaryXml(bytes)) continue;
            try {
                ResXmlDocument doc = AndroidManifestBlock.load(new ByteArrayInputStream(bytes));
                for (Iterator<ResXmlElement> it = doc.getElements(); it.hasNext(); ) {
                    verifyXmlElement(tableIndex, it.next(), name);
                }
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException("Unparseable XML " + name + " in output APK: " + e, e);
            }
        }
    }

    private static void verifyXmlElement(ResourceTableIndex tableIndex, ResXmlElement element, String sourceName)
            throws IOException {
        for (int i = 0; i < element.getAttributeCount(); i++) {
            ResXmlAttribute attr = element.getAttributeAt(i);
            int nameId = attr.getNameId();
            if (nameId != 0 && (nameId >>> 24) >= 0x02 && tableIndex.packageFor(nameId) != null) {
                checkLive(tableIndex, nameId, sourceName + " attribute name");
            }
            ValueType vt = attr.getValueType();
            if (vt != null && vt.isReference()) {
                int data = attr.getData();
                if (data != 0 && (data >>> 24) >= 0x02 && tableIndex.packageFor(data) != null) {
                    checkLive(tableIndex, data, sourceName + " attribute value");
                }
            }
        }
        for (Iterator<ResXmlElement> it = element.getElements(); it.hasNext(); ) {
            verifyXmlElement(tableIndex, it.next(), sourceName);
        }
    }

    private static void checkLive(ResourceTableIndex tableIndex, int resId, String what) throws IOException {
        if (resId == 0 || (resId >>> 24) < 0x02) return;
        if (tableIndex.packageFor(resId) == null) return; // framework or unrelated package
        ResourceEntry entry = tableIndex.byId(resId);
        if (entry != null) {
            for (Entry config : entry) {
                if (config != null && !config.isNull()) return; // live
            }
        }
        throw new IOException(what + " resource 0x" + Integer.toHexString(resId)
                + " was removed but is still referenced");
    }

    private static void verifyResources(ApkModule module, ResourceTableIndex tableIndex,
                                        Set<String> originalResFilePaths) throws IOException {
        for (Integer id : tableIndex.byId.keySet()) {
            ResourceEntry resEntry = tableIndex.byId.get(id);
            for (Entry config : resEntry) {
                if (config == null || config.isNull()) continue;
                try {
                    if (config.isComplex()) {
                        if (config.getResTableMapEntry() != null) {
                            int parentId = config.getResTableMapEntry().getParentId();
                            if (parentId != 0) {
                                checkLive(tableIndex, parentId, "Kept style 0x"
                                        + Integer.toHexString(id) + " parent");
                            }
                        }
                        ResValueMapArray maps = config.getResValueMapArray();
                        if (maps == null) continue;
                        for (int i = 0; i < maps.size(); i++) {
                            ResValueMap item = maps.get(i);
                            int nameId = item.getNameId();
                            if (nameId != 0 && (nameId >>> 24) >= 0x02 && tableIndex.packageFor(nameId) != null) {
                                checkLive(tableIndex, nameId, "Kept bag 0x"
                                        + Integer.toHexString(id) + " item name");
                            }
                            // ValueType.valueOf returns null for unknown type
                            // bytes: that is a parser-lag case, not corruption
                            // introduced by this run — skip it (fail-loud below
                            // still covers structural parse failures).
                            ValueType itemType = item.getValueType();
                            if (itemType != null && itemType.isReference())
                                checkLive(tableIndex, item.getData(), "Kept resource 0x"
                                        + Integer.toHexString(id) + " reference");
                        }
                    } else if (config.getValueType() != null && config.getValueType().isReference()) {
                        checkLive(tableIndex, config.getResValue().getData(), "Kept resource 0x"
                                + Integer.toHexString(id) + " reference");
                    } else if (config.getValueType() == ValueType.STRING) {
                        String val = config.getValueAsString();
                        boolean looksLikeResFile = originalResFilePaths != null
                                ? (val != null && originalResFilePaths.contains(val))
                                : (val != null && !"string".equals(resEntry.getType())
                                && (val.startsWith("res/") || val.startsWith("r/")) && !hasWhitespace(val));
                        if (looksLikeResFile && module.getInputSource(val) == null) {
                            throw new IOException("Kept resource 0x" + Integer.toHexString(id)
                                    + " points to missing archive entry: " + val);
                        }
                    }
                } catch (IOException ex) {
                    throw ex;
                } catch (RuntimeException ex) {
                    throw new IOException("Failed to verify resource 0x"
                            + Integer.toHexString(id) + ": " + ex, ex);
                }
            }
        }
    }

    private static boolean hasWhitespace(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) return true;
        }
        return false;
    }

    static void verifyNoDanglingRefs(DexIndex originalIndex, DexIndex rebuiltIndex) throws IOException {
        if (originalIndex == null) return;
        Set<String> violations = new HashSet<>();
        for (ClassDef classDef : rebuiltIndex.classByType.values()) {
            verifyClassRefs(classDef, originalIndex, rebuiltIndex, violations);
        }
        if (!violations.isEmpty())
            throw new IOException("Dangling references in output: " + violations);
    }

    private static void verifyClassRefs(ClassDef classDef, DexIndex originalIndex,
                                        DexIndex rebuiltIndex, Set<String> violations) {
        String sup = classDef.getSuperclass();
        if (sup != null && originalIndex.hasOriginalClass(sup)
                && !rebuiltIndex.hasOriginalClass(sup)) {
            violations.add("type " + sup);
        }
        for (String iface : classDef.getInterfaces()) {
            if (iface != null && originalIndex.hasOriginalClass(iface)
                    && !rebuiltIndex.hasOriginalClass(iface)) {
                violations.add("type " + iface);
            }
        }
        checkBatch(ReferenceExtractor.extractClass(classDef), originalIndex, rebuiltIndex, violations);
        for (Method method : classDef.getMethods()) {
            checkBatch(ReferenceExtractor.extractMethod(method), originalIndex, rebuiltIndex, violations);
        }
    }

    private static void checkBatch(ReferenceExtractor.ReferenceBatch batch, DexIndex originalIndex,
                                   DexIndex rebuiltIndex, Set<String> violations) {
        for (ReferenceExtractor.MethodCall call : batch.calls) {
            String origResolved = originalIndex.resolveMethodKey(call.reference);
            if (origResolved != null && rebuiltIndex.resolveMethodKey(call.reference) == null)
                violations.add("method " + origResolved);
        }
        for (FieldReference ref : batch.fields) {
            String origResolved = originalIndex.resolveFieldKey(ref);
            if (origResolved != null && rebuiltIndex.resolveFieldKey(ref) == null)
                violations.add("field " + origResolved);
        }
        for (String refType : batch.types) {
            String elemType = stripArrayPrefix(refType);
            if (originalIndex.hasOriginalClass(elemType) && !rebuiltIndex.hasOriginalClass(elemType))
                violations.add("type " + elemType);
        }
    }

    private static String stripArrayPrefix(String type) {
        if (type == null) return "";
        int i = 0;
        while (i < type.length() && type.charAt(i) == '[') i++;
        return i > 0 ? type.substring(i) : type;
    }
}
