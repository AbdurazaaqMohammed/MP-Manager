package io.github.abdurazaaqmohammed.re.apk;

import com.reandroid.arsc.array.ResValueMapArray;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.coder.ValueCoder;
import com.reandroid.arsc.container.SpecTypePair;
import com.reandroid.arsc.item.TableString;
import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.pool.TableStringPool;
import com.reandroid.arsc.value.AttributeDataFormat;
import com.reandroid.arsc.value.AttributeType;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ResTableMapEntry;
import com.reandroid.arsc.value.ResValue;
import com.reandroid.arsc.value.ResValueMap;
import com.reandroid.arsc.value.ValueItem;
import com.reandroid.arsc.value.ValueType;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Loads two compiled Android resource tables ({@code .arsc} files or {@code resources.arsc}
 * inside APK/ZIP/JAR archives) and computes structured XML diffs per package, resource type,
 * and configuration qualifier (plus optional {@code type-info} and {@code string-pool} nodes).
 *
 * <p>Only leaf differences are emitted; full XML for a leaf is rendered on demand so large
 * resource tables do not exhaust heap memory.</p>
 */
public final class ArscCompareEngine {

    public enum Status {
        ADDED, REMOVED, CHANGED
    }

    public static final class ComparedEntry {
        public final String path;
        public final Status status;

        public ComparedEntry(String path, Status status) {
            this.path = path;
            this.status = status;
        }
    }

    public interface Progress {
        void onProgress(int done, int total);
    }

    /** Comparison options selected before comparing two resource tables. */
    public static final class Options {
        public boolean ignoreResourceIds;
        public boolean includeTypeInfo;
        public boolean includeStringPool;

        public Options() {
            this(true, true, false);
        }

        public Options(boolean ignoreResourceIds, boolean includeTypeInfo, boolean includeStringPool) {
            this.ignoreResourceIds = ignoreResourceIds;
            this.includeTypeInfo = includeTypeInfo;
            this.includeStringPool = includeStringPool;
        }
    }

    private enum LeafKind {
        TYPE_BLOCK,
        TYPE_INFO,
        STRING_POOL
    }

    private static final class LeafRef {
        final LeafKind kind;
        final TableBlock tableBlock;
        final SpecTypePair specTypePair;
        final TypeBlock typeBlock;
        final String typeName;

        LeafRef(LeafKind kind, TableBlock tableBlock, SpecTypePair specTypePair,
                TypeBlock typeBlock, String typeName) {
            this.kind = kind;
            this.tableBlock = tableBlock;
            this.specTypePair = specTypePair;
            this.typeBlock = typeBlock;
            this.typeName = typeName;
        }

        static LeafRef typeBlock(TypeBlock tb, String typeName) {
            return new LeafRef(LeafKind.TYPE_BLOCK, null, null, tb, typeName);
        }

        static LeafRef typeInfo(SpecTypePair spec, String typeName) {
            return new LeafRef(LeafKind.TYPE_INFO, null, spec, null, typeName);
        }

        static LeafRef stringPool(TableBlock table) {
            return new LeafRef(LeafKind.STRING_POOL, table, null, null, null);
        }
    }

    private static final String RESOURCES_ARSC = "resources.arsc";

    private Options options = new Options();
    private TableBlock leftTable;
    private TableBlock rightTable;
    private final Map<String, LeafRef> leftLeaves = new LinkedHashMap<>();
    private final Map<String, LeafRef> rightLeaves = new LinkedHashMap<>();

    public ArscCompareEngine() {
    }

    public ArscCompareEngine(Options options) {
        setOptions(options);
    }

    public void setOptions(Options options) {
        this.options = options != null ? options : new Options();
    }

    public void loadLeft(File file, Progress progress) throws IOException {
        if (progress != null) progress.onProgress(0, 1);
        TableBlock loaded = loadTable(file);
        synchronized (this) {
            leftTable = loaded;
            leftLeaves.clear();
            leftLeaves.putAll(indexTable(loaded, this.options));
        }
        if (progress != null) progress.onProgress(1, 1);
    }

    public void loadRight(File file, Progress progress) throws IOException {
        if (progress != null) progress.onProgress(0, 1);
        TableBlock loaded = loadTable(file);
        synchronized (this) {
            rightTable = loaded;
            rightLeaves.clear();
            rightLeaves.putAll(indexTable(loaded, this.options));
        }
        if (progress != null) progress.onProgress(1, 1);
    }

    synchronized void loadLeftTable(TableBlock table) {
        leftTable = table;
        leftLeaves.clear();
        if (table != null) leftLeaves.putAll(indexTable(table, options));
    }

    synchronized void loadRightTable(TableBlock table) {
        rightTable = table;
        rightLeaves.clear();
        if (table != null) rightLeaves.putAll(indexTable(table, options));
    }

    public List<ComparedEntry> computeDifferences(Progress progress) throws Exception {
        final Map<String, LeafRef> leftSnapshot;
        final Map<String, LeafRef> rightSnapshot;
        final Options opts;
        synchronized (this) {
            opts = new Options(options.ignoreResourceIds, options.includeTypeInfo, options.includeStringPool);
            if (leftTable != null && leftLeaves.isEmpty()) {
                leftLeaves.putAll(indexTable(leftTable, opts));
            }
            if (rightTable != null && rightLeaves.isEmpty()) {
                rightLeaves.putAll(indexTable(rightTable, opts));
            }
            leftSnapshot = new LinkedHashMap<>(leftLeaves);
            rightSnapshot = new LinkedHashMap<>(rightLeaves);
        }

        Set<String> union = new LinkedHashSet<>(leftSnapshot.keySet());
        union.addAll(rightSnapshot.keySet());
        List<String> allPaths = new ArrayList<>(union);
        int total = allPaths.size();
        if (total == 0) {
            if (progress != null) progress.onProgress(1, 1);
            return new ArrayList<>();
        }

        List<ComparedEntry> out = new ArrayList<>();
        List<String> bothPaths = new ArrayList<>();
        AtomicInteger done = new AtomicInteger();

        for (String path : allPaths) {
            boolean inLeft = leftSnapshot.containsKey(path);
            boolean inRight = rightSnapshot.containsKey(path);
            if (inLeft && inRight) {
                bothPaths.add(path);
            } else {
                out.add(new ComparedEntry(path, inLeft ? Status.REMOVED : Status.ADDED));
                int current = done.incrementAndGet();
                if (progress != null && (current == total || (current & 7) == 0)) {
                    progress.onProgress(current, total);
                }
            }
        }

        if (!bothPaths.isEmpty()) {
            int threads = Math.min(4, Math.max(2, Runtime.getRuntime().availableProcessors()));
            ExecutorService pool = AppExecutors.cpu();
            List<Future<ComparedEntry>> futures = new ArrayList<>(bothPaths.size());
            try {
                for (String path : bothPaths) {
                    LeafRef leftRef = leftSnapshot.get(path);
                    LeafRef rightRef = rightSnapshot.get(path);
                    futures.add(pool.submit(() -> {
                        if (Thread.currentThread().isInterrupted()) return null;
                        String leftText = renderLeaf(leftRef, opts);
                        String rightText = renderLeaf(rightRef, opts);
                        int current = done.incrementAndGet();
                        if (progress != null && (current == total || (current & 7) == 0)) {
                            progress.onProgress(current, total);
                        }
                        if (!leftText.equals(rightText)) {
                            return new ComparedEntry(path, Status.CHANGED);
                        }
                        return null;
                    }));
                }
                for (Future<ComparedEntry> future : futures) {
                    ComparedEntry changed = future.get();
                    if (changed != null) {
                        out.add(changed);
                    }
                }
            } finally {
                for (Future<ComparedEntry> future : futures) future.cancel(true);
            }
        }

        if (progress != null) progress.onProgress(total, total);
        return out;
    }

    public String textLeft(String path) {
        LeafRef ref;
        Options opts;
        synchronized (this) {
            ref = leftLeaves.get(path);
            opts = new Options(options.ignoreResourceIds, options.includeTypeInfo, options.includeStringPool);
        }
        return renderLeaf(ref, opts);
    }

    public String textRight(String path) {
        LeafRef ref;
        Options opts;
        synchronized (this) {
            ref = rightLeaves.get(path);
            opts = new Options(options.ignoreResourceIds, options.includeTypeInfo, options.includeStringPool);
        }
        return renderLeaf(ref, opts);
    }

    public synchronized void release() {
        leftLeaves.clear();
        rightLeaves.clear();
        leftTable = null;
        rightTable = null;
    }

    private static TableBlock loadTable(File file) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IOException("ARSC file does not exist: " + (file == null ? "null" : file.getAbsolutePath()));
        }
        if (hasZipSignature(file)) {
            try (ZipFile zf = new ZipFile(file)) {
                ZipEntry entry = findResourcesArscEntry(zf);
                if (entry == null) {
                    throw new IOException("No resources.arsc found in " + file.getName());
                }
                try (InputStream is = new BufferedInputStream(zf.getInputStream(entry))) {
                    return TableBlock.load(is);
                }
            }
        }
        return TableBlock.load(file);
    }

    private static ZipEntry findResourcesArscEntry(ZipFile zf) {
        ZipEntry exact = zf.getEntry(RESOURCES_ARSC);
        if (exact != null) return exact;
        Enumeration<? extends ZipEntry> entries = zf.entries();
        while (entries.hasMoreElements()) {
            ZipEntry candidate = entries.nextElement();
            if (!candidate.isDirectory() && RESOURCES_ARSC.equalsIgnoreCase(candidate.getName())) {
                return candidate;
            }
        }
        return null;
    }

    private static boolean hasZipSignature(File file) throws IOException {
        if (file.length() < 4) return false;
        byte[] header = new byte[4];
        try (FileInputStream fis = new FileInputStream(file)) {
            int read = fis.read(header);
            if (read < 4) return false;
        }
        return header[0] == 0x50 && header[1] == 0x4B
                && ((header[2] == 0x03 && header[3] == 0x04)
                || (header[2] == 0x05 && header[3] == 0x06)
                || (header[2] == 0x01 && header[3] == 0x02));
    }

    private static Map<String, LeafRef> indexTable(TableBlock table, Options opts) {
        Map<String, LeafRef> leaves = new LinkedHashMap<>();
        if (table == null) return leaves;

        if (opts.includeStringPool && table.getTableStringPool() != null) {
            leaves.put("string-pool", LeafRef.stringPool(table));
        }

        List<PackageBlock> packages = new ArrayList<>();
        Map<String, Integer> packageNameCounts = new HashMap<>();
        for (PackageBlock pkg : table.listPackages()) {
            if (pkg == null) continue;
            packages.add(pkg);
            String baseName = packageBaseLabel(pkg);
            Integer count = packageNameCounts.get(baseName);
            packageNameCounts.put(baseName, count == null ? 1 : count + 1);
        }

        for (PackageBlock pkg : packages) {
            String baseName = packageBaseLabel(pkg);
            Integer count = packageNameCounts.get(baseName);
            String pkgLabel = (count != null && count > 1)
                    ? baseName + String.format(Locale.US, " (0x%02x)", pkg.getId() & 0xFF)
                    : baseName;

            for (SpecTypePair spec : pkg.listSpecTypePairs()) {
                if (spec == null) continue;
                String rawTypeName = spec.getTypeName();
                String typeName = sanitizePathSegment(
                        rawTypeName != null && !rawTypeName.isEmpty()
                                ? rawTypeName
                                : String.format(Locale.US, "type_0x%02x", spec.getId() & 0xFF));

                boolean anyConfigAdded = false;
                Map<String, Integer> seenConfigs = new HashMap<>();
                try {
                    Iterator<TypeBlock> tbIt = spec.getTypeBlocks();
                    while (tbIt.hasNext()) {
                        TypeBlock tb = tbIt.next();
                        if (tb == null || !hasAnyEntry(tb)) continue;
                        String baseLeaf = sanitizePathSegment(configLeafLabel(tb, typeName));
                        Integer dupCount = seenConfigs.get(baseLeaf);
                        String leafName;
                        if (dupCount == null) {
                            seenConfigs.put(baseLeaf, 1);
                            leafName = baseLeaf;
                        } else {
                            int nextIndex = dupCount + 1;
                            seenConfigs.put(baseLeaf, nextIndex);
                            leafName = baseLeaf + "#" + nextIndex;
                        }
                        leaves.put(pkgLabel + "/" + typeName + "/" + leafName,
                                LeafRef.typeBlock(tb, typeName));
                        anyConfigAdded = true;
                    }
                } catch (Exception ignored) {
                }

                if (opts.includeTypeInfo && (anyConfigAdded || hasAnyDeclaredResource(spec))) {
                    leaves.put(pkgLabel + "/" + typeName + "/type-info",
                            LeafRef.typeInfo(spec, typeName));
                }
            }
        }
        return leaves;
    }

    private static String packageBaseLabel(PackageBlock pkg) {
        String name = null;
        try {
            name = pkg.getName();
        } catch (Exception ignored) {
        }
        if (name == null || name.isEmpty()) {
            return String.format(Locale.US, "package_0x%02x", pkg.getId() & 0xFF);
        }
        return sanitizePathSegment(name);
    }

    private static boolean hasAnyEntry(TypeBlock tb) {
        try {
            List<Entry> entries = tb.listEntries(true);
            for (Entry e : entries) {
                if (e != null && !e.isNull()) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static boolean hasAnyDeclaredResource(SpecTypePair spec) {
        try {
            Iterator<ResourceEntry> it = spec.getResources();
            while (it.hasNext()) {
                if (it.next() != null) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static String configLeafLabel(TypeBlock tb, String fallbackType) {
        try {
            String dir = tb.buildUniqueDirectoryName();
            if (dir != null && !dir.isEmpty()) return dir;
        } catch (Exception ignored) {
        }
        try {
            String type = tb.getTypeName();
            if (type == null || type.isEmpty()) type = fallbackType;
            String q = tb.getQualifiers();
            if (q == null || q.isEmpty()) return type;
            return q.startsWith("-") ? type + q : type + "-" + q;
        } catch (Exception ignored) {
        }
        return fallbackType;
    }

    private static String sanitizePathSegment(String segment) {
        if (segment == null || segment.isEmpty()) return "unknown";
        return segment.replace('/', '_').replace('\\', '_');
    }

    private static String renderLeaf(LeafRef ref, Options opts) {
        if (ref == null) return "";
        return switch (ref.kind) {
            case TYPE_BLOCK -> renderTypeBlock(ref.typeBlock, ref.typeName, opts.ignoreResourceIds);
            case TYPE_INFO -> renderTypeInfo(ref.specTypePair, ref.typeName, opts.ignoreResourceIds);
            case STRING_POOL -> renderStringPool(ref.tableBlock, opts.ignoreResourceIds);
        };
    }

    static String renderTypeBlock(TypeBlock tb, String fallbackTypeName, boolean ignoreResourceIds) {
        if (tb == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
        sb.append("<resources>\n");

        List<Entry> entries = new ArrayList<>();
        try {
            for (Entry e : tb.listEntries(true)) {
                if (e != null && !e.isNull()) {
                    entries.add(e);
                }
            }
        } catch (Exception ignored) {
        }

        if (ignoreResourceIds) {
            entries.sort((a, b) -> {
                int cmp = safeEntryName(a).compareTo(safeEntryName(b));
                if (cmp != 0) return cmp;
                return Integer.compareUnsigned(safeResourceId(a), safeResourceId(b));
            });
        } else {
            entries.sort((a, b) -> Integer.compareUnsigned(safeResourceId(a), safeResourceId(b)));
        }

        String defaultTypeName = safeTypeName(tb, fallbackTypeName);
        for (Entry entry : entries) {
            appendEntryXml(sb, entry, defaultTypeName, ignoreResourceIds);
        }
        sb.append("</resources>\n");
        return sb.toString();
    }

    private static void appendEntryXml(StringBuilder sb, Entry entry,
                                       String defaultTypeName, boolean ignoreResourceIds) {
        String name = safeEntryName(entry);
        String idAttr = ignoreResourceIds
                ? ""
                : String.format(Locale.US, " id=\"0x%08x\"", safeResourceId(entry));

        boolean complex = false;
        try {
            complex = entry.isComplex();
        } catch (Exception ignored) {
        }

        String rawType = safeEntryTypeName(entry, defaultTypeName);
        if (!complex) {
            ResValue resValue = null;
            try {
                resValue = entry.getResValue();
            } catch (Exception ignored) {
            }
            String value = decodeValueItem(resValue, ignoreResourceIds);
            if (isValidXmlTagName(rawType)) {
                sb.append("  <").append(rawType)
                        .append(" name=\"").append(escapeAttr(name)).append('"')
                        .append(idAttr).append('>')
                        .append(escapeText(value))
                        .append("</").append(rawType).append(">\n");
            } else {
                sb.append("  <item type=\"").append(escapeAttr(rawType))
                        .append("\" name=\"").append(escapeAttr(name)).append('"')
                        .append(idAttr).append('>')
                        .append(escapeText(value))
                        .append("</item>\n");
            }
            return;
        }

        ResTableMapEntry mapEntry = null;
        ResValueMapArray maps = null;
        try {
            mapEntry = entry.getResTableMapEntry();
            maps = entry.getResValueMapArray();
        } catch (Exception ignored) {
        }

        if (isAttrEntry(mapEntry, rawType)) {
            appendAttrXml(sb, name, idAttr, maps, ignoreResourceIds);
        } else if (isPluralEntry(mapEntry, rawType)) {
            appendPluralsXml(sb, name, idAttr, maps, ignoreResourceIds);
        } else if (isArrayEntry(mapEntry, rawType)) {
            String arrayTag = isValidXmlTagName(rawType) ? rawType : "array";
            appendArrayXml(sb, arrayTag, name, idAttr, maps, ignoreResourceIds);
        } else if (isStyleEntry(mapEntry, rawType)) {
            String styleTag = isValidXmlTagName(rawType) ? rawType : "style";
            appendStyleXml(sb, styleTag, name, idAttr, mapEntry, maps, ignoreResourceIds);
        } else {
            appendStyleXml(sb, isValidXmlTagName(rawType) ? rawType : "bag",
                    name, idAttr, mapEntry, maps, ignoreResourceIds);
        }
    }

    private static boolean isAttrEntry(ResTableMapEntry mapEntry, String typeName) {
        if ("attr".equals(typeName) || "^attr-private".equals(typeName)) return true;
        try {
            return mapEntry != null && mapEntry.isAttr();
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean isPluralEntry(ResTableMapEntry mapEntry, String typeName) {
        if ("plurals".equals(typeName)) return true;
        try {
            return mapEntry != null && mapEntry.isPlural();
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean isArrayEntry(ResTableMapEntry mapEntry, String typeName) {
        if ("array".equals(typeName) || "string-array".equals(typeName) || "integer-array".equals(typeName)) {
            return true;
        }
        try {
            return mapEntry != null && mapEntry.isArray();
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean isStyleEntry(ResTableMapEntry mapEntry, String typeName) {
        if ("style".equals(typeName)) return true;
        try {
            return mapEntry != null && mapEntry.isStyle();
        } catch (Exception ignored) {
            return false;
        }
    }

    private static void appendAttrXml(StringBuilder sb, String name, String idAttr,
                                      ResValueMapArray maps, boolean ignoreResourceIds) {
        String formatStr = null;
        boolean isFlagAttr = false;
        List<String> childLines = new ArrayList<>();

        if (maps != null) {
            for (int i = 0; i < maps.size(); i++) {
                ResValueMap item = maps.get(i);
                if (item == null) continue;
                try {
                    if (item.getAttributeType() == AttributeType.FORMATS) {
                        int data = item.getData();
                        isFlagAttr = (data & AttributeDataFormat.FLAG.getMask()) != 0;
                        formatStr = AttributeDataFormat.toStringValueTypes(data);
                        break;
                    }
                } catch (Exception ignored) {
                }
            }
            for (int i = 0; i < maps.size(); i++) {
                ResValueMap item = maps.get(i);
                if (item == null) continue;
                AttributeType attrType = null;
                try {
                    attrType = item.getAttributeType();
                } catch (Exception ignored) {
                }
                if (attrType == AttributeType.FORMATS) {
                    continue;
                } else if (attrType != null) {
                    String val = decodeValueItem(item, ignoreResourceIds);
                    childLines.add("    <meta name=\"" + escapeAttr(attrType.getName())
                            + "\" value=\"" + escapeAttr(val) + "\" />\n");
                } else {
                    String itemName = decodeMapItemName(item, ignoreResourceIds);
                    String val = decodeValueItem(item, ignoreResourceIds);
                    String childTag = isFlagAttr ? "flag" : "enum";
                    childLines.add("    <" + childTag + " name=\"" + escapeAttr(itemName)
                            + "\" value=\"" + escapeAttr(val) + "\" />\n");
                }
            }
        }

        if (ignoreResourceIds && childLines.size() > 1) {
            Collections.sort(childLines);
        }

        sb.append("  <attr name=\"").append(escapeAttr(name)).append('"').append(idAttr);
        if (formatStr != null && !formatStr.isEmpty()) {
            sb.append(" format=\"").append(escapeAttr(formatStr)).append('"');
        }
        if (childLines.isEmpty()) {
            sb.append(" />\n");
            return;
        }
        sb.append(">\n");
        for (String line : childLines) sb.append(line);
        sb.append("  </attr>\n");
    }

    private static void appendPluralsXml(StringBuilder sb, String name, String idAttr,
                                         ResValueMapArray maps, boolean ignoreResourceIds) {
        List<ResValueMap> items = new ArrayList<>();
        if (maps != null) {
            for (int i = 0; i < maps.size(); i++) {
                ResValueMap item = maps.get(i);
                if (item != null) items.add(item);
            }
        }
        items.sort((a, b) -> {
            int oa = pluralSortOrder(a);
            int ob = pluralSortOrder(b);
            if (oa != ob) return Integer.compare(oa, ob);
            return Integer.compareUnsigned(a.getNameId(), b.getNameId());
        });

        sb.append("  <plurals name=\"").append(escapeAttr(name)).append('"').append(idAttr).append(">\n");
        for (ResValueMap item : items) {
            String quantity = pluralQuantityLabel(item);
            String val = decodeValueItem(item, ignoreResourceIds);
            sb.append("    <item quantity=\"").append(escapeAttr(quantity)).append("\">")
                    .append(escapeText(val)).append("</item>\n");
        }
        sb.append("  </plurals>\n");
    }

    private static int pluralSortOrder(ResValueMap item) {
        AttributeType at = null;
        try {
            at = item.getAttributeType();
        } catch (Exception ignored) {
        }
        if (at == null) return 99;
        return switch (at) {
            case ZERO -> 0;
            case ONE -> 1;
            case TWO -> 2;
            case FEW -> 3;
            case MANY -> 4;
            case OTHER -> 5;
            default -> 99;
        };
    }

    private static String pluralQuantityLabel(ResValueMap item) {
        try {
            AttributeType at = item.getAttributeType();
            if (at != null && at.isPlural()) return at.getName();
        } catch (Exception ignored) {
        }
        return String.format(Locale.US, "0x%08x", item.getNameId());
    }

    private static void appendArrayXml(StringBuilder sb, String tag, String name, String idAttr,
                                       ResValueMapArray maps, boolean ignoreResourceIds) {
        // Array order is semantic; preserve ResValueMapArray order verbatim.
        sb.append("  <").append(tag).append(" name=\"").append(escapeAttr(name)).append('"')
                .append(idAttr).append(">\n");
        if (maps != null) {
            for (int i = 0; i < maps.size(); i++) {
                ResValueMap item = maps.get(i);
                if (item == null) continue;
                String val = decodeValueItem(item, ignoreResourceIds);
                sb.append("    <item>").append(escapeText(val)).append("</item>\n");
            }
        }
        sb.append("  </").append(tag).append(">\n");
    }

    private static void appendStyleXml(StringBuilder sb, String tag, String name, String idAttr,
                                       ResTableMapEntry mapEntry, ResValueMapArray maps,
                                       boolean ignoreResourceIds) {
        String parentAttr = "";
        if (mapEntry != null) {
            int parentId = 0;
            try {
                parentId = mapEntry.getParentId();
            } catch (Exception ignored) {
            }
            if (parentId != 0) {
                String parentStr = null;
                try {
                    parentStr = mapEntry.decodeParentId();
                } catch (Exception ignored) {
                }
                if (parentStr == null || parentStr.isEmpty()) {
                    parentStr = String.format(Locale.US, "@0x%08x", parentId);
                } else if (!ignoreResourceIds) {
                    parentStr = appendHexIdIfMissing(parentStr, parentId);
                }
                parentAttr = " parent=\"" + escapeAttr(parentStr) + "\"";
            }
        }

        List<String[]> rows = new ArrayList<>();
        if (maps != null) {
            for (int i = 0; i < maps.size(); i++) {
                ResValueMap item = maps.get(i);
                if (item == null) continue;
                String itemName = decodeMapItemName(item, ignoreResourceIds);
                String itemValue = decodeValueItem(item, ignoreResourceIds);
                rows.add(new String[]{itemName, itemValue});
            }
        }

        if (ignoreResourceIds && rows.size() > 1) {
            rows.sort((a, b) -> {
                int cmp = a[0].compareTo(b[0]);
                return cmp != 0 ? cmp : a[1].compareTo(b[1]);
            });
        }

        if (rows.isEmpty()) {
            sb.append("  <").append(tag).append(" name=\"").append(escapeAttr(name)).append('"')
                    .append(idAttr).append(parentAttr).append(" />\n");
            return;
        }
        sb.append("  <").append(tag).append(" name=\"").append(escapeAttr(name)).append('"')
                .append(idAttr).append(parentAttr).append(">\n");
        for (String[] row : rows) {
            sb.append("    <item name=\"").append(escapeAttr(row[0])).append("\">")
                    .append(escapeText(row[1])).append("</item>\n");
        }
        sb.append("  </").append(tag).append(">\n");
    }

    private static String decodeMapItemName(ResValueMap item, boolean ignoreResourceIds) {
        String decoded = null;
        try {
            decoded = item.decodeName(true);
        } catch (Exception ignored) {
        }
        int nameId = 0;
        try {
            nameId = item.getNameId();
        } catch (Exception ignored) {
        }
        if (decoded == null || decoded.isEmpty()) {
            decoded = ValueCoder.decodeUnknownNameId(nameId);
        } else if (!ignoreResourceIds && nameId != 0) {
            decoded = appendHexIdIfMissing(decoded, nameId);
        }
        return decoded == null ? "?" : decoded;
    }

    private static String decodeValueItem(ValueItem item, boolean ignoreResourceIds) {
        if (item == null) return "";
        ValueType vt = null;
        try {
            vt = item.getValueType();
        } catch (Exception ignored) {
        }
        if (vt == ValueType.STRING) {
            try {
                String s = item.getValueAsString();
                return s == null ? "" : s;
            } catch (Exception ignored) {
                return "?";
            }
        }
        int data = 0;
        try {
            data = item.getData();
        } catch (Exception ignored) {
        }
        if (vt != null && vt.isReference()) {
            String decoded = null;
            try {
                decoded = item.decodeValue(false);
            } catch (Exception ignored) {
            }
            if (decoded == null || decoded.isEmpty()) {
                decoded = ValueCoder.decodeUnknownResourceId(vt == ValueType.REFERENCE, data);
            }
            if (!ignoreResourceIds && data != 0) {
                decoded = appendHexIdIfMissing(decoded, data);
            }
            return decoded == null ? "?" : decoded;
        }
        try {
            String decoded = item.decodeValue(false);
            if (decoded != null) return decoded;
        } catch (Exception ignored) {
        }
        if (vt != null) {
            try {
                String decoded = ValueCoder.decode(vt, data);
                if (decoded != null) return decoded;
            } catch (Exception ignored) {
            }
        }
        return String.format(Locale.US, "0x%08x", data);
    }

    private static String appendHexIdIfMissing(String text, int id) {
        String hexLower = String.format(Locale.US, "%08x", id);
        if (text.toLowerCase(Locale.US).contains(hexLower)) {
            return text;
        }
        return text + " (0x" + hexLower + ")";
    }

    static String renderTypeInfo(SpecTypePair spec, String fallbackTypeName, boolean ignoreResourceIds) {
        if (spec == null) return "";
        String typeName = spec.getTypeName();
        if (typeName == null || typeName.isEmpty()) typeName = fallbackTypeName;

        List<ResourceEntry> entries = new ArrayList<>();
        try {
            Iterator<ResourceEntry> it = spec.getResources();
            while (it.hasNext()) {
                ResourceEntry re = it.next();
                if (re != null) entries.add(re);
            }
        } catch (Exception ignored) {
        }
        if (ignoreResourceIds) {
            entries.sort((a, b) -> {
                String na = a.getName() == null ? "" : a.getName();
                String nb = b.getName() == null ? "" : b.getName();
                int cmp = na.compareTo(nb);
                if (cmp != 0) return cmp;
                return Integer.compareUnsigned(a.getResourceId(), b.getResourceId());
            });
        } else {
            entries.sort((a, b) -> Integer.compareUnsigned(a.getResourceId(), b.getResourceId()));
        }

        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
        if (ignoreResourceIds) {
            sb.append(String.format(Locale.US, "<type name=\"%s\">\n", escapeAttr(typeName)));
            for (ResourceEntry entry : entries) {
                String name = entry.getName();
                if (name == null) name = "";
                sb.append(String.format(Locale.US, "  <entry name=\"%s\" />\n", escapeAttr(name)));
            }
        } else {
            sb.append(String.format(Locale.US, "<type id=\"0x%02x\" name=\"%s\">\n",
                    spec.getId() & 0xFF, escapeAttr(typeName)));
            for (ResourceEntry entry : entries) {
                String name = entry.getName();
                if (name == null) name = "";
                sb.append(String.format(Locale.US, "  <entry id=\"0x%08x\" name=\"%s\" />\n",
                        entry.getResourceId(), escapeAttr(name)));
            }
        }
        sb.append("</type>\n");
        return sb.toString();
    }

    static String renderStringPool(TableBlock table, boolean ignoreIndices) {
        if (table == null) return "";
        TableStringPool pool = table.getTableStringPool();
        if (pool == null) return "";

        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
        sb.append("<string-pool>\n");

        int size = pool.size();
        if (ignoreIndices) {
            List<String> values = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                TableString ts = pool.get(i);
                String raw = ts == null ? null : ts.get();
                values.add(raw == null ? "" : raw);
            }
            Collections.sort(values);
            for (String s : values) {
                sb.append("  <string>").append(escapeText(s)).append("</string>\n");
            }
        } else {
            for (int i = 0; i < size; i++) {
                TableString ts = pool.get(i);
                String raw = ts == null ? null : ts.get();
                sb.append("  <string index=\"").append(i).append("\">")
                        .append(escapeText(raw == null ? "" : raw))
                        .append("</string>\n");
            }
        }
        sb.append("</string-pool>\n");
        return sb.toString();
    }

    private static String safeEntryName(Entry entry) {
        try {
            String n = entry.getName();
            if (n != null && !n.isEmpty()) return n;
        } catch (Exception ignored) {
        }
        return String.format(Locale.US, "0x%08x", safeResourceId(entry));
    }

    private static int safeResourceId(Entry entry) {
        try {
            return entry.getResourceId();
        } catch (Exception ignored) {
            return 0;
        }
    }

    private static String safeTypeName(TypeBlock tb, String fallback) {
        try {
            String t = tb.getTypeName();
            if (t != null && !t.isEmpty()) return t;
        } catch (Exception ignored) {
        }
        return fallback == null || fallback.isEmpty() ? "item" : fallback;
    }

    private static String safeEntryTypeName(Entry entry, String fallback) {
        try {
            String t = entry.getTypeName();
            if (t != null && !t.isEmpty()) return t;
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private static boolean isValidXmlTagName(String name) {
        if (name == null || name.isEmpty()) return false;
        char first = name.charAt(0);
        if (!(Character.isLetter(first) || first == '_')) return false;
        for (int i = 1; i < name.length(); i++) {
            char c = name.charAt(i);
            if (!(Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == '.')) {
                return false;
            }
        }
        return true;
    }

    private static String escapeText(String s) {
        if (s == null || s.isEmpty()) return "";
        StringBuilder out = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '\r' -> out.append("&#13;");
                case '\n' -> out.append("&#10;");
                case '\t' -> out.append("&#9;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    private static String escapeAttr(String s) {
        if (s == null || s.isEmpty()) return "";
        StringBuilder out = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\r' -> out.append("&#13;");
                case '\n' -> out.append("&#10;");
                case '\t' -> out.append("&#9;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}
