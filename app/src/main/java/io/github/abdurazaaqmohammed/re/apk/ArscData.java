package io.github.abdurazaaqmohammed.re.apk;

import com.reandroid.arsc.array.TypeBlockArray;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.container.SpecTypePair;
import com.reandroid.arsc.item.TableString;
import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.pool.TableStringPool;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ResConfig;
import com.reandroid.arsc.value.ResValue;
import com.reandroid.arsc.value.ValueType;
import com.reandroid.graphics.AndroidColor;
import com.reandroid.json.JSONObject;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.ParserConfigurationException;

import io.github.abdurazaaqmohammed.domain.apk.ArscHeapGuard;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscConfigOpResult;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscConfigOpStatus;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataLoader;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataPort;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscResourceText;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

public class ArscData implements ArscDataPort {

    public TableBlock table;
    public File arscFile;
    public File apkFile;
    public String zipEntryPath = "resources.arsc";
    public final List<HistoryEntry> history = new ArrayList<>();

    public static ArscData load(File arsc, File apk, String entryPath) throws IOException {
        ArscData data = new ArscData();
        data.arscFile = arsc;
        data.apkFile = apk;
        if (entryPath != null) data.zipEntryPath = entryPath;
        ArscHeapGuard.ensureLoadable(arsc);
        data.table = TableBlock.load(arsc);
        return data;
    }

    @Override
    public List<Node> buildTree() {
        List<Node> roots = new ArrayList<>();
        for (PackageBlock pkg : table.listPackages()) {
            Node pkgNode = new Node();
            pkgNode.label = pkg.getName() + " [" + hex(pkg.getId()) + "]";
            pkgNode.key = pkg.getName();
            pkgNode.depth = 0;
            pkgNode.dir = true;
            pkgNode.tag = pkg;
            for (SpecTypePair spec : pkg.listSpecTypePairs()) {
                Node typeNode = new Node();
                typeNode.label = spec.getTypeName() + " [" + hex(spec.getId()) + "]";
                typeNode.key = pkg.getName() + "/" + spec.getTypeName();
                typeNode.depth = 1;
                typeNode.dir = true;
                typeNode.tag = spec;
                typeNode.parent = pkgNode;

                Node typeInfoNode = new Node();
                typeInfoNode.label = "type-info";
                typeInfoNode.key = pkg.getName() + "/" + spec.getTypeName() + "/type-info";
                typeInfoNode.depth = 2;
                typeInfoNode.dir = false;
                typeInfoNode.tag = "type-info:" + spec.getTypeName();
                typeInfoNode.parent = typeNode;
                typeNode.children.add(typeInfoNode);

                try {
                    Iterator<TypeBlock> blocks = spec.getTypeBlocks();
                    while (blocks.hasNext()) {
                        TypeBlock tb;
                        try {
                            tb = blocks.next();
                        } catch (Exception ignored) {
                            continue;
                        }
                        if (tb == null) continue;
                        Node cfgNode = new Node();
                        int count = 0;
                        try { count = tb.realSize(); } catch (Exception ignored) { }
                        cfgNode.label = configLabel(tb) + "  (" + count + ")";
                        cfgNode.key = pkg.getName() + "/" + spec.getTypeName();
                        cfgNode.depth = 2;
                        cfgNode.dir = true;
                        cfgNode.tag = tb;
                        cfgNode.parent = typeNode;
                        typeNode.children.add(cfgNode);
                    }
                } catch (Exception ignored) {
                }
                pkgNode.children.add(typeNode);
            }
            roots.add(pkgNode);
        }
        return roots;
    }

    public static List<ResourceEntry> resourcesOf(SpecTypePair spec) {
        List<ResourceEntry> out = new ArrayList<>();
        try {
            Iterator<ResourceEntry> it = spec.getResources();
            while (it.hasNext()) {
                try {
                    ResourceEntry re = it.next();
                    if (re != null) out.add(re);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static List<ResourceEntry> resourcesOf(TypeBlock tb) {
        List<ResourceEntry> out = new ArrayList<>();
        HashSet<Integer> seen = new HashSet<>();
        try {
            for (Entry e : tb.listEntries(true)) {
                if (e == null || e.isNull()) continue;
                try {
                    ResourceEntry re = e.getResourceEntry();
                    if (re == null || !seen.add(re.getResourceId())) continue;
                    out.add(re);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public enum ConfigOpStatus {
        OK,
        INVALID_INPUT,
        SAME_CONFIG,
        EXISTS,
        FAILED
    }

    public static final class ConfigOpResult implements ArscConfigOpResult {
        public final ConfigOpStatus status;
        public final String targetLabel;
        public final String errorDetail;
        public final int entryCount;
        public final TypeBlock affectedBlock;

        public ConfigOpResult(ConfigOpStatus status, String targetLabel, String errorDetail,
                              int entryCount, TypeBlock affectedBlock) {
            this.status = status;
            this.targetLabel = targetLabel;
            this.errorDetail = errorDetail;
            this.entryCount = entryCount;
            this.affectedBlock = affectedBlock;
        }

        @Override
        public ArscConfigOpStatus status() {
            return ArscConfigOpStatus.valueOf(this.status.name());
        }

        @Override
        public String targetLabel() {
            return targetLabel;
        }

        @Override
        public String errorDetail() {
            return errorDetail;
        }

        @Override
        public int entryCount() {
            return entryCount;
        }

        public static ConfigOpResult ok(String targetLabel, int entryCount, TypeBlock block) {
            return new ConfigOpResult(ConfigOpStatus.OK, targetLabel, null, entryCount, block);
        }

        public static ConfigOpResult of(ConfigOpStatus status, String targetLabel, String errorDetail) {
            return new ConfigOpResult(status, targetLabel, errorDetail, 0, null);
        }
    }

    public static String normalizeConfigQualifiers(String typeName, String rawInput) {
        return ArscConfigNames.normalizeQualifiers(typeName, rawInput);
    }

    /**
     * Parses and validates ARSC qualifiers against {@link ResConfig}.
     * Unknown tokens are appended to {@code errorsOut} when provided.
     */
    public static ResConfig parseConfigQualifiers(String typeName, String rawInput, List<String> errorsOut) {
        String normalized = ArscConfigNames.normalizeQualifiers(typeName, rawInput);
        if (normalized == null) {
            if (errorsOut != null) errorsOut.add(rawInput == null ? "" : rawInput.trim());
            return null;
        }
        if (normalized.isEmpty()) {
            return new ResConfig();
        }
        String arg = normalized.substring(1);
        ResConfig cfg = new ResConfig();
        String[] errors = cfg.parseQualifiers(arg);
        if (errors != null && errors.length > 0) {
            if (errorsOut != null) {
                for (String err : errors) {
                    if (err != null && !err.isEmpty()) errorsOut.add(err);
                }
            }
            return null;
        }
        if (cfg.isDefault()) {
            if (errorsOut != null) errorsOut.add(arg);
            return null;
        }
        return cfg;
    }

    private static int countNonNullEntries(TypeBlock tb) {
        if (tb == null) return 0;
        int count = 0;
        try {
            for (Entry e : tb.listEntries(true)) {
                if (e != null && !e.isNull()) count++;
            }
        } catch (Exception ignored) {
        }
        return count;
    }

    private static String formatConfigLabel(String typeName, ResConfig cfg) {
        String q = cfg == null ? "" : cfg.getQualifiers();
        return ArscConfigNames.formatDisplayLabel(typeName, q);
    }

    private static String joinErrors(List<String> errors) {
        return ArscConfigNames.joinErrors(errors);
    }

    /** Copies a configuration block's entries to {@code rawTarget} within the same resource type. */
    @Override
    public ConfigOpResult copyTypeBlock(TypeBlock src, String rawTarget, boolean allowMerge) {
        if (src == null) return ConfigOpResult.of(ConfigOpStatus.FAILED, "", null);
        SpecTypePair spec = src.getParentSpecTypePair();
        if (spec == null) return ConfigOpResult.of(ConfigOpStatus.FAILED, "", null);

        List<String> errors = new ArrayList<>();
        ResConfig targetConfig = parseConfigQualifiers(src.getTypeName(), rawTarget, errors);
        if (targetConfig == null) {
            return ConfigOpResult.of(ConfigOpStatus.INVALID_INPUT, "", joinErrors(errors));
        }
        if (targetConfig.equals(src.getResConfig())) {
            return ConfigOpResult.of(ConfigOpStatus.SAME_CONFIG, configLabel(src), null);
        }

        String targetLabel = formatConfigLabel(src.getTypeName(), targetConfig);
        TypeBlock existing = spec.getTypeBlock(targetConfig);
        boolean existedNonEmpty = existing != null && !existing.isEmpty();
        if (existedNonEmpty && !allowMerge) {
            return ConfigOpResult.of(ConfigOpStatus.EXISTS, targetLabel, null);
        }

        JSONObject prevExistingJson = existedNonEmpty ? existing.toJson() : null;
        boolean hadEmptyExisting = existing != null && existing.isEmpty();
        int copied = countNonNullEntries(src);
        try {
            TypeBlock dst = spec.getOrCreateTypeBlock(targetConfig);
            if (dst == null) return ConfigOpResult.of(ConfigOpStatus.FAILED, targetLabel, null);
            if (src.getTypeName() != null) dst.setTypeName(src.getTypeName());
            if (dst.isEmpty()) {
                dst.getHeaderBlock().setOffsetType(src.getHeaderBlock().getOffsetType());
            }
            dst.merge(src);
            if (src.getEntryArray().size() > dst.getEntryArray().size()) {
                dst.ensureEntriesCount(src.getEntryArray().size());
            }
            spec.sortTypes();

            String srcLabel = configLabel(src);
            String finalLabel = configLabel(dst);
            pushHistory("Copy config " + srcLabel + " -> " + finalLabel, () -> {
                try {
                    if (prevExistingJson != null) {
                        dst.fromJson(prevExistingJson);
                    } else if (!hadEmptyExisting && spec.getTypeBlockArray() != null) {
                        spec.getTypeBlockArray().remove(dst);
                    }
                    spec.sortTypes();
                } catch (Exception ignored) {
                }
            });
            return ConfigOpResult.ok(finalLabel, copied, dst);
        } catch (Exception e) {
            return ConfigOpResult.of(ConfigOpStatus.FAILED, targetLabel, e.getMessage());
        }
    }

    /** Renames a configuration block's qualifiers, optionally merging if the target already exists. */
    @Override
    public ConfigOpResult renameTypeBlock(TypeBlock tb, String rawTarget, boolean allowMerge) {
        if (tb == null) return ConfigOpResult.of(ConfigOpStatus.FAILED, "", null);
        SpecTypePair spec = tb.getParentSpecTypePair();
        TypeBlockArray tba = spec != null ? spec.getTypeBlockArray() : null;
        if (spec == null || tba == null) return ConfigOpResult.of(ConfigOpStatus.FAILED, "", null);

        List<String> errors = new ArrayList<>();
        ResConfig targetConfig = parseConfigQualifiers(tb.getTypeName(), rawTarget, errors);
        if (targetConfig == null) {
            return ConfigOpResult.of(ConfigOpStatus.INVALID_INPUT, "", joinErrors(errors));
        }

        ResConfig oldConfig = new ResConfig();
        oldConfig.copyFrom(tb.getResConfig());
        if (targetConfig.equals(oldConfig)) {
            return ConfigOpResult.of(ConfigOpStatus.SAME_CONFIG, configLabel(tb), null);
        }

        String oldLabel = configLabel(tb);
        String targetLabel = formatConfigLabel(tb.getTypeName(), targetConfig);
        TypeBlock existing = spec.getTypeBlock(targetConfig);
        int entryCount = countNonNullEntries(tb);

        if (existing != null && existing != tb) {
            if (!existing.isEmpty() && !allowMerge) {
                return ConfigOpResult.of(ConfigOpStatus.EXISTS, targetLabel, null);
            }
            try {
                if (!existing.isEmpty()) {
                    JSONObject prevExistingJson = existing.toJson();
                    existing.merge(tb);
                    tba.remove(tb);
                    tba.onChanged();
                    spec.sortTypes();
                    String finalLabel = configLabel(existing);
                    pushHistory("Merge config " + oldLabel + " -> " + finalLabel, () -> {
                        try {
                            existing.fromJson(prevExistingJson);
                            if (!tba.contains(tb)) tba.add(tb);
                            tba.onChanged();
                            spec.sortTypes();
                        } catch (Exception ignored) {
                        }
                    });
                    return ConfigOpResult.ok(finalLabel, entryCount, existing);
                }
                tba.remove(existing);
            } catch (Exception e) {
                return ConfigOpResult.of(ConfigOpStatus.FAILED, targetLabel, e.getMessage());
            }
        }

        try {
            tb.getResConfig().copyFrom(targetConfig);
            tba.onChanged();
            spec.sortTypes();
            String finalLabel = configLabel(tb);
            pushHistory("Rename config " + oldLabel + " -> " + finalLabel, () -> {
                try {
                    tb.getResConfig().copyFrom(oldConfig);
                    tba.onChanged();
                    spec.sortTypes();
                } catch (Exception ignored) {
                }
            });
            return ConfigOpResult.ok(finalLabel, entryCount, tb);
        } catch (Exception e) {
            tb.getResConfig().copyFrom(oldConfig);
            tba.onChanged();
            return ConfigOpResult.of(ConfigOpStatus.FAILED, targetLabel, e.getMessage());
        }
    }

    /** Removes a configuration block from its type container with undo support. */
    @Override
    public ConfigOpResult removeTypeBlock(TypeBlock tb) {
        if (tb == null) return ConfigOpResult.of(ConfigOpStatus.FAILED, "", null);
        SpecTypePair spec = tb.getParentSpecTypePair();
        TypeBlockArray tba = spec != null ? spec.getTypeBlockArray() : null;
        int count = countNonNullEntries(tb);
        String label = configLabel(tb);
        if (spec != null && tba != null && tba.remove(tb)) {
            tba.onChanged();
            spec.sortTypes();
            pushHistory("Delete config " + label + " (" + count + ")", () -> {
                try {
                    if (!tba.contains(tb)) {
                        tba.add(tb);
                        tba.onChanged();
                        spec.sortTypes();
                    }
                } catch (Exception ignored) {
                }
            });
            return ConfigOpResult.ok(label, count, tb);
        }

        List<Entry> removed = new ArrayList<>();
        List<ValueType> types = new ArrayList<>();
        List<Integer> datas = new ArrayList<>();
        int nulled = 0;
        try {
            for (Entry e : tb.listEntries(true)) {
                if (e == null || e.isNull()) continue;
                ValueType t = null;
                int d = 0;
                try {
                    t = e.getValueType();
                    ResValue rv = e.getResValue();
                    if (rv != null) d = rv.getData();
                } catch (Exception ignored) {
                }
                removed.add(e);
                types.add(t);
                datas.add(d);
                try {
                    e.setNull(true);
                    nulled++;
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        if (nulled > 0) {
            final List<Entry> fRemoved = new ArrayList<>(removed);
            final List<ValueType> fTypes = new ArrayList<>(types);
            final List<Integer> fDatas = new ArrayList<>(datas);
            pushHistory("Delete config " + label + " (" + nulled + ")", () -> {
                for (int i = 0; i < fRemoved.size(); i++) {
                    try {
                        if (fTypes.get(i) != null) {
                            fRemoved.get(i).setValueAsRaw(fTypes.get(i), fDatas.get(i));
                        }
                    } catch (Exception ignored) {
                    }
                }
            });
            return ConfigOpResult.ok(label, nulled, tb);
        }
        return ConfigOpResult.of(ConfigOpStatus.FAILED, label, null);
    }

    public int deleteTypeBlock(TypeBlock tb) {
        ConfigOpResult res = removeTypeBlock(tb);
        return res.status == ConfigOpStatus.OK ? res.entryCount : 0;
    }

    public static String hex(int id) {
        return String.format(Locale.US, "%02X", id & 0xFF);
    }

    @Override
    public String entryDisplay(ResourceEntry re) {
        StringBuilder sb = new StringBuilder();
        try {
            Iterator<Entry> it = re.iterator();
            boolean first = true;
            while (it.hasNext()) {
                Entry e = it.next();
                if (e == null || e.isNull()) continue;
                if (!first) sb.append('\n');
                first = false;
                String value = null;
                try {
                    value = e.getValueAsString();
                } catch (Exception ignored) {
                }
                if (value == null) {
                    try {
                        value = e.getResValue().decodeValue();
                    } catch (Exception ex) {
                        value = "?";
                    }
                }
                sb.append(value == null ? "?" : value);
            }
        } catch (Exception e) {
            sb.append("?");
        }
        return sb.toString();
    }

    @Override
    public String entryXml(ResourceEntry re) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n");
        try {
            for (Entry e : re) {
                if (e == null || e.isNull()) continue;
                String tag = "item";
                try {
                    tag = e.getXmlTag();
                } catch (Exception ignored) {
                }
                String value = "?";
                try {
                    value = e.getValueAsString();
                    if (value == null) value = e.getResValue().decodeValue();
                    if (value == null) value = "?";
                } catch (Exception ignored) {
                }
                sb.append("    <").append(tag).append(" name=\"").append(escapeXml(re.getName())).append("\">")
                        .append(escapeXml(value)).append("</").append(tag).append(">\n");
            }
        } catch (Exception ignored) {
        }
        sb.append("</resources>\n");
        return sb.toString();
    }

    public static String escapeXml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    @Override
    public Entry defaultEntry(ResourceEntry re) {
        try {
            Entry e = re.get();
            if (e != null && !e.isNull()) return e;
        } catch (Exception ignored) {
        }
        try {
            for (Entry e : re) {
                if (e != null && !e.isNull()) return e;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    @Override
    public List<ConfigValue> configValues(ResourceEntry re) {
        List<ConfigValue> out = new ArrayList<>();
        try {
            PackageBlock pkg = null;
            for (PackageBlock p : table.listPackages()) {
                if (p.getName().equals(re.getPackageName())) {
                    pkg = p;
                    break;
                }
            }
            if (pkg == null) return out;
            SpecTypePair spec = pkg.getSpecTypePair(re.getType());
            if (spec == null) return out;
            Iterator<TypeBlock> blocks = spec.getTypeBlocks();
            while (blocks.hasNext()) {
                TypeBlock tb = blocks.next();
                String q;
                try {
                    q = tb.getQualifiers();
                } catch (Exception e) {
                    q = "";
                }
                Entry e = null;
                try {
                    e = tb.getEntry(re.getName());
                } catch (Exception ignored) {
                }
                if (e == null || e.isNull()) continue;
                String value = null;
                try {
                    value = e.getValueAsString();
                } catch (Exception ignored) {
                }
                if (value == null) {
                    try {
                        value = e.getResValue().decodeValue();
                    } catch (Exception ignored) {
                    }
                }
                out.add(new ConfigValue(q == null ? "" : q, e, value == null ? "?" : value));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    @Override
    public boolean setEntryValue(Entry e, String newText) {
        if (e == null) return false;
        try {
            if (e.isComplex()) return false;
        } catch (Exception ignored) {
        }
        ValueType type = null;
        try {
            type = e.getValueType();
        } catch (Exception ignored) {
        }
        if (type == null) return false;
        try {
            if (type == ValueType.STRING) {
                e.setValueAsString(newText);
                return true;
            }
            if (type == ValueType.BOOLEAN) {
                e.setValueAsBoolean(newText.trim().equalsIgnoreCase("true"));
                return true;
            }
            if (type.isColor()) {
                try {
                    AndroidColor color = AndroidColor.decode(newText.trim());
                    if (color != null) {
                        e.setValueAsColor(color);
                        return true;
                    }
                } catch (Exception ignored) {
                }
                e.setValueAsRaw(ValueType.COLOR_ARGB8, parseNumber(newText.trim()));
                return true;
            }
            if (type.isReference()) {
                e.setValueAsReference(parseReference(e, newText.trim()));
                return true;
            }
            if (type == ValueType.FLOAT) {
                e.setValueAsRaw(type, Float.floatToRawIntBits(Float.parseFloat(newText.trim())));
                return true;
            }
            e.setValueAsRaw(type, parseNumber(newText.trim()));
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    public static int parseNumber(String text) {
        String t = text.trim().replace("_", "").replace(" ", "");
        boolean negative = t.startsWith("-");
        if (negative) t = t.substring(1);
        long value;
        if (t.startsWith("0x") || t.startsWith("0X")) {
            value = Long.parseLong(t.substring(2), 16);
        } else if (t.startsWith("0b") || t.startsWith("0B")) {
            value = Long.parseLong(t.substring(2), 2);
        } else if (t.length() > 1 && t.startsWith("0")) {
            value = Long.parseLong(t, 8);
        } else {
            value = Long.parseLong(t, 10);
        }
        if (negative) value = -value;
        return (int) (value & 0xFFFFFFFFL);
    }

    private int parseReference(Entry context, String text) {
        String t = text.trim();
        if (t.startsWith("@")) t = t.substring(1);
        if (t.startsWith("?")) t = t.substring(1);
        if (t.startsWith("0x") || t.startsWith("0X")) return parseNumber(t);
        if (t.matches("[0-9a-fA-F]+") && (t.length() == 8 || t.startsWith("7f"))) {
            try {
                return (int) (Long.parseLong(t, 16) & 0xFFFFFFFFL);
            } catch (Exception ignored) {
            }
        }
        int slash = t.indexOf('/');
        if (slash > 0) {
            String type = t.substring(0, slash);
            String name = t.substring(slash + 1);
            if (type.startsWith("android:")) {
                type = type.substring(8);
            }
            try {
                for (PackageBlock pkg : table.listPackages()) {
                    int id = table.resolveResourceId(pkg.getName(), type, name);
                    if (id != 0) return id;
                }
            } catch (Exception ignored) {
            }
        }
        return parseNumber(t);
    }

    @Override
    public ResourceEntry addEntry(String pkgName, String type, String name) {
        PackageBlock pkg = null;
        for (PackageBlock p : table.listPackages()) {
            if (p.getName().equals(pkgName)) {
                pkg = p;
                break;
            }
        }
        if (pkg == null) return null;
        Entry e;
        try {
            e = pkg.getOrCreate("", type, name);
        } catch (Exception ex) {
            return null;
        }
        if (e == null) return null;
        try {
            ValueType typeEnum = e.getValueType();
            if (typeEnum == ValueType.STRING || typeEnum == null) {
                e.setValueAsString("");
            } else if (typeEnum == ValueType.BOOLEAN) {
                e.setValueAsBoolean(false);
            } else {
                e.setValueAsRaw(typeEnum, 0);
            }
        } catch (Exception ignored) {
        }
        try {
            SpecTypePair spec = pkg.getSpecTypePair(type);
            if (spec != null) {
                ResourceEntry re = spec.getResource(name);
                if (re != null) {
                    pushHistory("Add " + pkgName + "/" + type + "/" + name, () -> {
                        try {
                            Entry created = null;
                            for (Entry x : re) {
                                if (x != null && !x.isNull()) {
                                    created = x;
                                    break;
                                }
                            }
                            if (created != null) created.setNull(true);
                        } catch (Exception ignored) {
                        }
                    });
                    return re;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public boolean copyEntry(ResourceEntry src, String newName) {
        try {
            PackageBlock pkg = null;
            for (PackageBlock p : table.listPackages()) {
                if (p.getName().equals(src.getPackageName())) {
                    pkg = p;
                    break;
                }
            }
            if (pkg == null) return false;
            Entry dst = pkg.getOrCreate("", src.getType(), newName);
            if (dst == null) return false;
            Entry s = defaultEntry(src);
            if (s == null) return false;
            ResValue rv = s.getResValue();
            if (rv == null) return false;
            dst.setValueAsRaw(s.getValueType(), rv.getData());
            pushHistory("Copy to " + newName, () -> {
                try {
                    dst.setNull(true);
                } catch (Exception ignored) {
                }
            });
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public boolean renameEntry(ResourceEntry re, String newName) {
        try {
            String old = re.getName();
            re.setName(newName);
            pushHistory("Rename " + old + " to " + newName, () -> {
                try {
                    re.setName(old);
                } catch (Exception ignored) {
                }
            });
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean deleteEntry(ResourceEntry re) {
        try {
            List<Entry> removed = new ArrayList<>();
            List<ValueType> types = new ArrayList<>();
            List<Integer> datas = new ArrayList<>();
            for (Entry e : re) {
                if (e == null || e.isNull()) continue;
                removed.add(e);
                ValueType t = null;
                int d = 0;
                try {
                    t = e.getValueType();
                    ResValue rv = e.getResValue();
                    if (rv != null) d = rv.getData();
                } catch (Exception ignored) {
                }
                types.add(t);
                datas.add(d);
                try {
                    e.setNull(true);
                } catch (Exception ignored) {
                }
            }
            if (removed.isEmpty()) return false;
            pushHistory("Delete " + re.getName(), () -> {
                for (int i = 0; i < removed.size(); i++) {
                    try {
                        if (types.get(i) != null) {
                            removed.get(i).setValueAsRaw(types.get(i), datas.get(i));
                        }
                    } catch (Exception ignored) {
                    }
                }
            });
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public int deleteType(String pkgName, String type) {
        int count = 0;
        try {
            PackageBlock pkg = null;
            for (PackageBlock p : table.listPackages()) {
                if (p.getName().equals(pkgName)) {
                    pkg = p;
                    break;
                }
            }
            if (pkg == null) return 0;
            SpecTypePair spec = pkg.getSpecTypePair(type);
            if (spec == null) return 0;
            List<ResourceEntry> all = new ArrayList<>();
            Iterator<ResourceEntry> it = spec.getResources();
            while (it.hasNext()) all.add(it.next());
            for (ResourceEntry re : all) {
                if (deleteEntry(re)) count++;
            }
        } catch (Exception ignored) {
        }
        return count;
    }

    @Override
    public void pushHistory(String desc, Runnable revert) {
        history.add(0, new HistoryEntry(desc, revert));
        while (history.size() > 200) history.remove(history.size() - 1);
    }

    public List<SearchHit> search(String query, String searchType, String pathFilter, String[] SEARCH_TYPES) {
        return search(query, searchType, pathFilter, true, false, false, SEARCH_TYPES);
    }

    @Override
    public List<SearchHit> search(String query, String searchType, String pathFilter, boolean searchSubfolders, boolean matchCase, boolean regex, String[] SEARCH_TYPES) {
        List<SearchHit> out = new ArrayList<>();
        if (query == null) query = "";
        String q = query.trim();
        String[] types = (SEARCH_TYPES != null && SEARCH_TYPES.length >= 5)
                ? SEARCH_TYPES : new String[]{"XML", "resource_id", "string", "integer", "color"};
        String type = searchType == null ? types[0] : searchType;
        String path = pathFilter == null ? "" : pathFilter.trim();
        boolean isXmlType = types[0].equalsIgnoreCase(type);
        boolean isStringType = type.equals(types[2]) || "string".equalsIgnoreCase(type);
        Pattern pattern = null;
        if (regex && !q.isEmpty() && (isXmlType || isStringType)) {
            // Do not hide an invalid pattern as zero results.
            // Let PatternSyntaxException reach the caller.
            pattern = matchCase ? Pattern.compile(q) : Pattern.compile(q, Pattern.CASE_INSENSITIVE);
        }
        try {
            if (type.equals(types[1])) { // resource id
                ResourceEntry found = null;
                String t = q.startsWith("@") ? q.substring(1) : q;
                if (t.matches("(?i)(0x)?[0-9a-f]+")) {
                    String hex = t.startsWith("0x") || t.startsWith("0X") ? t.substring(2) : t;
                    if (hex.length() <= 8) {
                        try {
                            int id = (int) (Long.parseLong(hex, 16) & 0xFFFFFFFFL);
                            found = table.getResource(id);
                        } catch (Exception ignored) {
                        }
                    }
                }
                if (found == null && t.contains("/")) {
                    String ref = t.startsWith("?") ? t.substring(1) : t;
                    int slash = ref.indexOf('/');
                    if (slash > 0) {
                        String rtype = ref.substring(0, slash);
                        String rname = ref.substring(slash + 1);
                        if (rtype.contains(":")) rtype = rtype.substring(rtype.indexOf(':') + 1);
                        for (PackageBlock pkg : table.listPackages()) {
                            try {
                                int id = table.resolveResourceId(pkg.getName(), rtype, rname);
                                if (id != 0) {
                                    found = table.getResource(id);
                                    if (found != null) break;
                                }
                            } catch (Exception ignored) {
                            }
                        }
                    }
                }
                if (found != null && matchPath(found, path)) {
                    SearchHit hit = new SearchHit();
                    hit.entry = found;
                    hit.line = found.getType() + "/" + found.getName();
                    hit.detail = found.getHexId();
                    out.add(hit);
                }
                return out;
            }
            Iterator<ResourceEntry> all = table.getResources();
            while (all.hasNext()) {
                ResourceEntry re;
                try {
                    re = all.next();
                } catch (Exception e) {
                    continue;
                }
                if (re == null || !matchPath(re, path, searchSubfolders)) continue;
                if (isXmlType) {
                    if (q.isEmpty() || matchText(re.getName(), q, matchCase, pattern)) {
                        SearchHit hit = new SearchHit();
                        hit.entry = re;
                        hit.line = re.getType() + "/" + re.getName();
                        hit.detail = re.getHexId();
                        out.add(hit);
                    }
                } else if (isStringType) { // string
                    for (Entry e : re) {
                        if (e == null || e.isNull()) continue;
                        ValueType vt = null;
                        try {
                            vt = e.getValueType();
                        } catch (Exception ignored) {
                        }
                        if (vt != ValueType.STRING) continue;
                        String v = null;
                        try {
                            v = e.getValueAsString();
                        } catch (Exception ignored) {
                        }
                        if (v != null && (q.isEmpty() || matchText(v, q, matchCase, pattern))) {
                            SearchHit hit = new SearchHit();
                            hit.entry = re;
                            hit.sample = e;
                            hit.line = re.getName();
                            hit.detail = v;
                            out.add(hit);
                            break;
                        }
                    }
                } else if (type.equals(types[3])) { //int
                    int want;
                    try {
                        want = parseNumber(q);
                    } catch (Exception e) {
                        return out;
                    }
                    for (Entry e : re) {
                        if (e == null || e.isNull()) continue;
                        ValueType vt = null;
                        try {
                            vt = e.getValueType();
                        } catch (Exception ignored) {
                        }
                        if (vt == null || !vt.isInteger()) continue;
                        int data = 0;
                        try {
                            data = e.getResValue().getData();
                        } catch (Exception ignored) {
                        }
                        if (data == want) {
                            SearchHit hit = new SearchHit();
                            hit.entry = re;
                            hit.sample = e;
                            hit.line = re.getName();
                            hit.detail = String.valueOf(data);
                            out.add(hit);
                            break;
                        }
                    }
                } else if (type.equals(types[4])) { //color
                    int want;
                    try {
                        want = parseColor(q);
                    } catch (Exception e) {
                        return out;
                    }
                    for (Entry e : re) {
                        if (e == null || e.isNull()) continue;
                        ValueType vt = null;
                        try {
                            vt = e.getValueType();
                        } catch (Exception ignored) {
                        }
                        if (vt == null || !vt.isColor()) continue;
                        int data = 0;
                        try {
                            data = e.getResValue().getData();
                        } catch (Exception ignored) {
                        }
                        if (data == want) {
                            SearchHit hit = new SearchHit();
                            hit.entry = re;
                            hit.sample = e;
                            hit.line = re.getName();
                            hit.detail = String.format(Locale.US, "#%08X", data);
                            out.add(hit);
                            break;
                        }
                    }
                }
                if (out.size() >= 500) break;
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static boolean matchPath(ResourceEntry re, String path) {
        return matchPath(re, path, true);
    }

    public static boolean matchPath(ResourceEntry re, String path, boolean searchSubfolders) {
        if (path == null || path.isEmpty()) return true;
        String p = path.trim().replace("\\", "/");
        while (p.startsWith("/")) p = p.substring(1);
        while (p.endsWith("/")) p = p.substring(0, p.length() - 1);
        if (p.isEmpty()) return true;
        String full = re.getPackageName() + "/" + re.getType() + "/" + re.getName();
        if (!searchSubfolders) return full.equals(p);
        String[] parts = p.split("/");
        if (parts.length == 1) {
            String s = parts[0];
            if (re.getPackageName().equals(s) || re.getType().equals(s) || re.getName().equals(s)) return true;
            return full.contains(p) || re.getName().contains(s) || re.getType().contains(s);
        }
        if (parts.length == 2) {
            if (re.getPackageName().equals(parts[0]) && re.getType().equals(parts[1])) return true;
            return full.startsWith(p);
        }
        return full.equals(p) || full.startsWith(p + "/") || full.contains(p);
    }

    private static boolean matchText(String text, String query, boolean matchCase, Pattern pattern) {
        if (text == null || query == null) return false;
        if (pattern != null) {
            try {
                Matcher m = pattern.matcher(text);
                return m.find();
            } catch (Exception e) {
                return false;
            }
        }
        if (matchCase) return text.contains(query);
        return text.toLowerCase(Locale.US).contains(query.toLowerCase(Locale.US));
    }

    public static int parseColor(String text) {
        String t = text.trim();
        if (t.startsWith("#")) t = t.substring(1);
        t = t.replace("_", "").replace(" ", "");
        if (t.length() == 3) {
            char r = t.charAt(0);
            char g = t.charAt(1);
            char b = t.charAt(2);
            t = "FF" + r + r + g + g + b + b;
        } else if (t.length() == 4) {
            char a = t.charAt(0);
            char r = t.charAt(1);
            char g = t.charAt(2);
            char b = t.charAt(3);
            t = "" + a + a + r + r + g + g + b + b;
        } else if (t.length() == 6) {
            t = "FF" + t;
        } else if (t.length() != 8) {
            throw new IllegalArgumentException("Bad color");
        }
        return (int) (Long.parseLong(t, 16) & 0xFFFFFFFFL);
    }

    @Override
    public File exportStringsXml(File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) throw new IOException("Cannot create dir");
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n");
        int count = 0;
        try {
            Iterator<ResourceEntry> all = table.getResources();
            while (all.hasNext()) {
                ResourceEntry re;
                try {
                    re = all.next();
                } catch (Exception e) {
                    continue;
                }
                if (re == null || !"string".equals(re.getType())) continue;
                Entry e = defaultEntry(re);
                if (e == null || e.isNull()) continue;
                ValueType vt = null;
                try {
                    vt = e.getValueType();
                } catch (Exception ignored) {
                }
                if (vt != ValueType.STRING) continue;
                String v = null;
                try {
                    v = e.getValueAsString();
                } catch (Exception ignored) {
                }
                if (v == null) continue;
                sb.append("    <string name=\"").append(escapeXml(re.getName())).append("\">")
                        .append(escapeXml(v)).append("</string>\n");
                count++;
            }
        } catch (Exception ignored) {
        }
        sb.append("</resources>\n");
        File out = new File(dir, "strings_export_" + count + ".xml");
        try (OutputStream os = new FileOutputStream(out)) {
            os.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        }
        return out;
    }

    @Override
    public int importStringsXml(File xml) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(false);
        Document doc;
        try (InputStream in = new FileInputStream(xml)) {
            doc = dbf.newDocumentBuilder().parse(in);
        }
        NodeList nodes = doc.getElementsByTagName("string");
        int applied = 0;
        for (int i = 0; i < nodes.getLength(); i++) {
            org.w3c.dom.Node n = nodes.item(i);
            if (n == null || n.getNodeType() != org.w3c.dom.Node.ELEMENT_NODE) continue;
            Element el = (Element) n;
            String name = el.getAttribute("name");
            if (name == null || name.isEmpty()) continue;
            String value = el.getTextContent();
            if (value == null) value = "";
            try {
                Iterator<ResourceEntry> all = table.getResources();
                while (all.hasNext()) {
                    ResourceEntry re;
                    try {
                        re = all.next();
                    } catch (Exception e) {
                        continue;
                    }
                    if (re == null || !"string".equals(re.getType()) || !name.equals(re.getName())) continue;
                    for (Entry e : re) {
                        if (e == null || e.isNull()) continue;
                        if (setEntryValue(e, value)) applied++;
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (applied > 0) pushHistory("Import strings (" + applied + ")", null);
        return applied;
    }

    @Override
    public List<ResourceEntry> stringEntries(String query) {
        List<ResourceEntry> out = new ArrayList<>();
        try {
            Iterator<ResourceEntry> all = table.getResources();
            while (all.hasNext()) {
                ResourceEntry re;
                try {
                    re = all.next();
                } catch (Exception e) {
                    continue;
                }
                if (re == null || !"string".equals(re.getType())) continue;
                if (query != null && !query.isEmpty()) {
                    String n = re.getName().toLowerCase(Locale.US);
                    String v = entryDisplay(re).toLowerCase(Locale.US);
                    String lq = query.toLowerCase(Locale.US);
                    if (!n.contains(lq) && !v.contains(lq)) continue;
                }
                out.add(re);
                if (out.size() >= 2000) break;
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    @Override
    public PackageBlock packageByName(String name) {
        try {
            for (PackageBlock p : table.listPackages()) {
                if (p.getName().equals(name)) return p;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public List<SpecTypePair> typesOf(String pkgName) {
        List<SpecTypePair> out = new ArrayList<>();
        try {
            PackageBlock pkg = packageByName(pkgName);
            if (pkg == null) return out;
            for (SpecTypePair spec : pkg.listSpecTypePairs()) {
                if (spec != null) out.add(spec);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    @Override
    public List<TypeBlock> configsOf(String pkgName, String typeName) {
        List<TypeBlock> out = new ArrayList<>();
        try {
            PackageBlock pkg = packageByName(pkgName);
            if (pkg == null) return out;
            SpecTypePair spec = pkg.getSpecTypePair(typeName);
            if (spec == null) return out;
            Iterator<TypeBlock> it = spec.getTypeBlocks();
            while (it.hasNext()) {
                try {
                    TypeBlock tb = it.next();
                    if (tb != null) out.add(tb);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static String configLabel(TypeBlock tb) {
        try {
            String dir = tb.buildUniqueDirectoryName();
            if (dir != null && !dir.isEmpty()) return dir;
        } catch (Exception ignored) {
        }
        try {
            String type = tb.getTypeName();
            String q = tb.getQualifiers();
            if (q == null) q = "";
            if (q.isEmpty()) return type == null ? "" : type;
            if (q.startsWith("-")) return (type == null ? "" : type) + q;
            return (type == null ? "" : type) + "-" + q;
        } catch (Exception ignored) {
        }
        return "";
    }

    public static String entryValue(Entry e) {
        if (e == null) return "?";
        try {
            String s = e.getValueAsString();
            if (s != null) return s;
        } catch (Exception ignored) {
        }
        try {
            String s = e.getResValue().decodeValue();
            if (s != null) return s;
        } catch (Exception ignored) {
        }
        return "?";
    }

    public static String entryIdHex(Entry e) {
        try {
            return String.format(Locale.US, "%04X", e.getResourceId() & 0xFFFF);
        } catch (Exception ex) {
            return "????";
        }
    }

    public static String typeIdHex(PackageBlock pkg, SpecTypePair spec) {
        try {
            return String.format(Locale.US, "%02X%02X", pkg.getId() & 0xFF, spec.getTypeId() & 0xFF);
        } catch (Exception ex) {
            return "????";
        }
    }

    @Override
    public List<SimpleHit> searchSimple(String query, int kind) {
        List<SimpleHit> out = new ArrayList<>();
        if (query == null) query = "";
        String q = query.trim();
        if (q.isEmpty()) return out;
        try {
            if (kind == 1 || kind == 2) {
                int want;
                try {
                    if (kind == 2) {
                        String t = q.replace("0x", "").replace("0X", "")
                                .replace("#", "").replace("_", "").replace(" ", "");
                        want = (int) (Long.parseLong(t, 16) & 0xFFFFFFFFL);
                    } else {
                        want = parseNumber(q);
                    }
                } catch (Exception e) {
                    return out;
                }
                Iterator<ResourceEntry> all = table.getResources();
                while (all.hasNext()) {
                    ResourceEntry re;
                    try {
                        re = all.next();
                    } catch (Exception e) {
                        continue;
                    }
                    if (re == null) continue;
                    try {
                        for (Entry e : re) {
                            if (e == null || e.isNull()) continue;
                            ValueType vt = null;
                            try {
                                vt = e.getValueType();
                            } catch (Exception ignored) {
                            }
                            if (vt == null) continue;
                            boolean candidate = kind == 1 ? vt.isInteger()
                                    : (vt.isInteger() || vt.isColor() || vt.isReference());
                            if (!candidate) continue;
                            int d = 0;
                            try {
                                d = e.getResValue().getData();
                            } catch (Exception ignored) {
                                continue;
                            }
                            if (d == want) {
                                SimpleHit h = new SimpleHit();
                                h.re = re;
                                h.entry = e;
                                h.value = entryValue(e);
                                try {
                                    h.resId = re.getResourceId();
                                } catch (Exception ignored) {
                                }
                                out.add(h);
                                break;
                            }
                        }
                    } catch (Exception ignored) {
                    }
                    if (out.size() >= 1000) break;
                }
                return out;
            }
            String lq = q.toLowerCase(Locale.US);
            Iterator<ResourceEntry> all = table.getResources();
            while (all.hasNext()) {
                ResourceEntry re;
                try {
                    re = all.next();
                } catch (Exception e) {
                    continue;
                }
                if (re == null) continue;
                try {
                    for (Entry e : re) {
                        if (e == null || e.isNull()) continue;
                        ValueType vt = null;
                        try {
                            vt = e.getValueType();
                        } catch (Exception ignored) {
                        }
                        if (vt != ValueType.STRING) continue;
                        String v = null;
                        try {
                            v = e.getValueAsString();
                        } catch (Exception ignored) {
                        }
                        if (v != null && v.toLowerCase(Locale.US).contains(lq)) {
                            SimpleHit h = new SimpleHit();
                            h.re = re;
                            h.entry = e;
                            h.value = v;
                            try {
                                h.resId = re.getResourceId();
                            } catch (Exception ignored) {
                            }
                            out.add(h);
                            break;
                        }
                    }
                } catch (Exception ignored) {
                }
                if (out.size() >= 1000) break;
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    @Override
    public List<PoolString> poolStrings(String filter) {
        List<PoolString> out = new ArrayList<>();
        try {
            TableStringPool pool = table.getTableStringPool();
            if (pool == null) return out;
            String lq = filter == null ? "" : filter.toLowerCase(Locale.US);
            int n = pool.size();
            for (int i = 0; i < n; i++) {
                String s;
                try {
                    TableString ts = pool.get(i);
                    s = ts == null ? null : ts.get();
                } catch (Exception e) {
                    continue;
                }
                if (s == null) s = "";
                if (!lq.isEmpty() && !s.toLowerCase(Locale.US).contains(lq)) continue;
                out.add(new PoolString(i, s));
                if (out.size() >= 5000) break;
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    @Override
    public boolean setPoolString(int index, String text) {
        try {
            TableStringPool pool = table.getTableStringPool();
            if (pool == null) return false;
            TableString ts = pool.get(index);
            if (ts == null) return false;
            ts.set(text == null ? "" : text);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static final int TEXT_ENTRY_CAP = 5000;

    public static String typeBlockText(TypeBlock tb, int cap) {
        StringBuilder text = new StringBuilder();
        try {
            List<Entry> entries = tb.listEntries(true);
            int n = 0;
            for (Entry e : entries) {
                if (e == null || e.isNull()) continue;
                String name;
                try {
                    name = e.getName();
                } catch (Exception ex) {
                    continue;
                }
                if (name == null) continue;
                text.append(ArscResourceText.serializeLine(name, entryValue(e))).append('\n');
                if (++n >= cap) break;
            }
            return text.toString();
        } catch (Exception ex) {
            return "";
        }
    }

    public static String typeInfoText(SpecTypePair spec) {
        StringBuilder text = new StringBuilder("<?xml version='1.0' encoding='utf-8' ?>\n");
        text.append(String.format(Locale.US, "<type id=\"0x%02x\">\n", spec.getId()));
        List<ResourceEntry> entries = resourcesOf(spec);
        Collections.sort(entries, (a, b) -> Integer.compare(a.getResourceId(), b.getResourceId()));
        for (ResourceEntry entry : entries) {
            String name = escapeXml(entry.getName()).replace("\"", "&quot;")
                    .replace("\t", "&#9;").replace("\n", "&#10;").replace("\r", "&#13;");
            text.append(String.format(Locale.US, "  <entry id=\"0x%08x\" name=\"%s\" />\n",
                    entry.getResourceId(), name));
        }
        return text.append("</type>\n").toString();
    }

    /** Rename by resource ID so every configuration keeps its value and identity. */
    public TextApplyResult applyTypeInfoText(SpecTypePair spec, String text) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setExpandEntityReferences(false);
        for (String feature : new String[]{"http://apache.org/xml/features/disallow-doctype-decl",
                "http://xml.org/sax/features/external-general-entities",
                "http://xml.org/sax/features/external-parameter-entities"}) {
            try {
                factory.setFeature(feature, feature.contains("disallow-doctype"));
            } catch (ParserConfigurationException ignored) {
                // Older Android parsers expose fewer features; reject doctypes below too.
            }
        }
        DocumentBuilder builder = factory.newDocumentBuilder();
        builder.setEntityResolver((publicId, systemId) -> { throw new IOException("External entities are not supported."); });
        Document document = builder.parse(new InputSource(new StringReader(text)));
        if (document.getDoctype() != null) throw new IOException("Doctypes are not supported.");
        Element root = document.getDocumentElement();
        if (!"type".equals(root.getTagName()) || parseTypeInfoId(root.getAttribute("id")) != spec.getId()) {
            throw new IOException("Keep the original type ID; type-info edits rename entries only.");
        }
        Map<Integer, ResourceEntry> entries = new LinkedHashMap<>();
        for (ResourceEntry entry : resourcesOf(spec)) entries.put(entry.getResourceId(), entry);
        Map<Integer, String> names = new LinkedHashMap<>();
        NodeList children = root.getChildNodes();
        // Validate the entire document before mutating the live table.
        for (int i = 0; i < children.getLength(); i++) {
            if (!(children.item(i) instanceof Element element)) continue;
            if (!"entry".equals(element.getTagName()) || element.getElementsByTagName("*").getLength() != 0) {
                throw new IOException("Expected an entry with its original ID and a name.");
            }
            int id = parseTypeInfoId(element.getAttribute("id"));
            String name = element.getAttribute("name");
            if (!entries.containsKey(id) || names.containsKey(id) || name.isEmpty()) {
                throw new IOException("Each entry needs its original, unique ID and a non-empty name.");
            }
            names.put(id, name);
        }
        if (names.size() != entries.size()) {
            throw new IOException("Keep all entries and their IDs; type-info edits rename entries only.");
        }
        TextApplyResult result = new TextApplyResult();
        Map<ResourceEntry, String> previousNames = new LinkedHashMap<>();
        for (Map.Entry<Integer, String> edit : names.entrySet()) {
            ResourceEntry entry = entries.get(edit.getKey());
            if (!edit.getValue().equals(entry.getName())) previousNames.put(entry, entry.getName());
        }
        try {
            for (ResourceEntry entry : previousNames.keySet()) {
                entry.setName(names.get(entry.getResourceId()));
                result.updated++;
            }
        } catch (Exception e) {
            for (Map.Entry<ResourceEntry, String> previous : previousNames.entrySet()) {
                previous.getKey().setName(previous.getValue());
            }
            throw e;
        }
        if (result.updated > 0) pushHistory("Type-info edit (" + result.updated + ")", () -> {
            for (Map.Entry<ResourceEntry, String> previous : previousNames.entrySet()) {
                previous.getKey().setName(previous.getValue());
            }
        });
        return result;
    }

    private static int parseTypeInfoId(String text) throws IOException {
        if (!text.matches("0[xX][0-9a-fA-F]{1,8}")) throw new IOException("Invalid resource ID: " + text);
        return (int) Long.parseLong(text.substring(2), 16);
    }

    public TextApplyResult applyTypeBlockText(TypeBlock tb, String text) throws Exception {
        List<ArscResourceText.Entry> parsed = ArscResourceText.parse(text);
        TextApplyResult r = new TextApplyResult();
        for (ArscResourceText.Entry item : parsed) {
            String name = item.name;
            if (name == null || name.isEmpty()) continue;
            String vs = item.value == null ? "" : item.value;
            Entry en = null;
            boolean isNew = false;
            try {
                en = tb.getEntry(name);
            } catch (Exception ignored) {
            }
            if (en == null || en.isNull()) {
                try {
                    en = tb.getOrCreateEntry(name);
                    isNew = true;
                } catch (Exception ignored) {
                }
            }
            if (en == null) {
                r.invalid++;
                if (r.badNames.size() < 5) r.badNames.add(name);
                continue;
            }
            try {
                if (en.isComplex()) {
                    r.skippedComplex++;
                    continue;
                }
            } catch (Exception ignored) {
            }
            if (!isNew && vs.equals(entryValue(en))) {
                // Untouched entry: the displayed form of some types (dimensions,
                // references, ...) cannot always be re-encoded by parseNumber.
                // Leave the raw value/value type alone and do not mark it dirty.
                continue;
            }
            if (isNew) {
                try {
                    if (en.getValueType() == null) en.setValueAsString("");
                } catch (Exception ignored) {
                }
            }
            if (setEntryValue(en, vs)) {
                if (isNew) r.created++;
                else r.updated++;
            } else {
                if (isNew) {
                    try {
                        en.setNull(true);
                    } catch (Exception ignored) {
                    }
                }
                r.invalid++;
                if (r.badNames.size() < 5) r.badNames.add(name);
            }
        }
        if (r.updated + r.created > 0) pushHistory("Text edit (" + (r.updated + r.created) + ")", null);
        return r;
    }

    @Override
    public ResourceEntry findByHexId(String hex) {
        if (hex == null) return null;
        String t = hex.trim();
        if (t.startsWith("@")) t = t.substring(1);
        if (t.startsWith("?")) t = t.substring(1);
        if (t.startsWith("0x") || t.startsWith("0X")) t = t.substring(2);
        t = t.replace("_", "").replace(" ", "");
        if (!t.matches("(?i)[0-9a-f]{1,8}")) return null;
        try {
            int id = (int) (Long.parseLong(t, 16) & 0xFFFFFFFFL);
            return table.getResource(id);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public void save() throws IOException {
        try {
            table.refresh();
        } catch (Exception e) {
            throw new IOException("Cannot refresh table: " + e.getMessage());
        }
        File tmp = new File(arscFile.getParentFile(), arscFile.getName() + ".tmp" + System.currentTimeMillis());
        try {
            table.writeBytes(tmp);
            try {
                TableBlock.load(tmp);
            } catch (Exception e) {
                throw new IOException("Saved table is invalid, aborting: " + e.getMessage());
            }
            if (arscFile.isFile()) {
                File bak = new File(arscFile.getParentFile(), arscFile.getName() + ".bak");
                long mtime = arscFile.lastModified();
                copyFile(arscFile, bak);
                if (mtime > 0) bak.setLastModified(mtime);
            }
            if (!tmp.renameTo(arscFile)) {
                copyFile(tmp, arscFile);
            }
        } finally {
            try {
                tmp.delete();
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public File backup() throws IOException {
        File bak;
        if (apkFile != null && apkFile.isFile()) {
            bak = new File(apkFile.getParentFile(), apkFile.getName() + ".bak");
            long mtime = apkFile.lastModified();
            copyFile(apkFile, bak);
            if (mtime > 0) bak.setLastModified(mtime);
        } else {
            bak = new File(arscFile.getParentFile(), arscFile.getName() + ".bak");
            long mtime = arscFile.lastModified();
            copyFile(arscFile, bak);
            if (mtime > 0) bak.setLastModified(mtime);
        }
        return bak;
    }

    private static void copyFile(File src, File dst) throws IOException {
        try (InputStream in = new FileInputStream(src); OutputStream out = new FileOutputStream(dst)) {
            FileUtils.copyFile(in, out);
        }
    }

    @Override
    public void exportEntries(List<ResourceEntry> entries, File dir, String baseName) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) throw new IOException("Cannot create dir");
        Map<String, List<ResourceEntry>> byType = new LinkedHashMap<>();
        for (ResourceEntry re : entries) {
            if (re == null) continue;
            List<ResourceEntry> list = byType.get(re.getType());
            if (list == null) {
                list = new ArrayList<>();
                byType.put(re.getType(), list);
            }
            list.add(re);
        }
        for (Map.Entry<String, List<ResourceEntry>> group : byType.entrySet()) {
            StringBuilder sb = new StringBuilder();
            sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n");
            for (ResourceEntry re : group.getValue()) {
                String tag = "item";
                String value = "?";
                try {
                    Entry e = defaultEntry(re);
                    if (e != null) {
                        try {
                            tag = e.getXmlTag();
                        } catch (Exception ignored) {
                        }
                        try {
                            value = e.getValueAsString();
                            if (value == null) value = e.getResValue().decodeValue();
                        } catch (Exception ignored) {
                        }
                    }
                    if (value == null) value = "?";
                } catch (Exception ignored) {
                }
                sb.append("    <").append(tag).append(" name=\"").append(escapeXml(re.getName())).append("\">")
                        .append(escapeXml(value)).append("</").append(tag).append(">\n");
            }
            sb.append("</resources>\n");
            File out = new File(dir, baseName + "_" + group.getKey() + ".xml");
            try (OutputStream os = new FileOutputStream(out)) {
                os.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            }
        }
    }
    @Override
    public int importFromArsc(File other, String pkgName, String typeName) throws IOException {
        TableBlock otherTable = TableBlock.load(other);
        int count = 0;
        for (PackageBlock pkg : otherTable.listPackages()) {
            if (pkgName != null && !pkg.getName().equals(pkgName)) continue;
            PackageBlock mine = null;
            for (PackageBlock p : table.listPackages()) {
                if (p.getName().equals(pkg.getName())) {
                    mine = p;
                    break;
                }
            }
            if (mine == null) continue;
            for (SpecTypePair spec : pkg.listSpecTypePairs()) {
                if (typeName != null && !spec.getTypeName().equals(typeName)) continue;
                SpecTypePair mySpec = mine.getSpecTypePair(spec.getTypeName());
                if (mySpec == null) continue;
                Iterator<ResourceEntry> it = spec.getResources();
                while (it.hasNext()) {
                    ResourceEntry src;
                    try {
                        src = it.next();
                    } catch (Exception e) {
                        continue;
                    }
                    if (src == null) continue;
                    boolean exists = false;
                    try {
                        ResourceEntry have = mySpec.getResource(src.getName());
                        if (have != null) {
                            Entry he = null;
                            try {
                                for (Entry x : have) {
                                    if (x != null && !x.isNull()) {
                                        he = x;
                                        break;
                                    }
                                }
                            } catch (Exception ignored) {
                            }
                            exists = he != null;
                        }
                    } catch (Exception ignored) {
                    }
                    if (exists) continue;
                    Entry s = null;
                    try {
                        for (Entry x : src) {
                            if (x != null && !x.isNull()) {
                                s = x;
                                break;
                            }
                        }
                    } catch (Exception ignored) {
                    }
                    if (s == null) continue;
                    ResValue rv = null;
                    ValueType vt = null;
                    try {
                        rv = s.getResValue();
                        vt = s.getValueType();
                    } catch (Exception ignored) {
                    }
                    if (rv == null || vt == null) continue;
                    try {
                        Entry dst = mine.getOrCreate("", spec.getTypeName(), src.getName());
                        if (dst == null) continue;
                        if (vt == ValueType.STRING) {
                            String sv = null;
                            try {
                                sv = s.getValueAsString();
                            } catch (Exception ignored) {
                            }
                            dst.setValueAsString(sv == null ? "" : sv);
                        } else {
                            dst.setValueAsRaw(vt, rv.getData());
                        }
                        count++;
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        if (count > 0) pushHistory("Import " + count + " entries", null);
        return count;
    }

    @Override
    public TableBlock table() {
        return table;
    }

    @Override
    public File arscFile() {
        return arscFile;
    }

    @Override
    public File apkFile() {
        return apkFile;
    }

    @Override
    public String zipEntryPath() {
        return zipEntryPath;
    }

    @Override
    public List<HistoryEntry> history() {
        return history;
    }

    public static final class ArscDataLoaderImpl implements ArscDataLoader {
        @Override
        public ArscDataPort sessionData(long sessionId) {
            return io.github.abdurazaaqmohammed.ui.editor.arsc.ArscTranslationActivity.getSessionData(sessionId);
        }

        @Override
        public void markSessionDirty(long sessionId) {
            io.github.abdurazaaqmohammed.ui.editor.arsc.ArscTranslationActivity.markSessionDirty(sessionId);
        }

        @Override
        public int parseColor(String text) {
            return ArscData.parseColor(text);
        }

        @Override
        public String typeInfoText(SpecTypePair spec) {
            return ArscData.typeInfoText(spec);
        }

        @Override
        public String typeBlockText(TypeBlock tb, int cap) {
            return ArscData.typeBlockText(tb, cap);
        }

        @Override
        public ArscDataPort load(File arsc, File apk, String entryPath) throws IOException {
            return ArscData.load(arsc, apk, entryPath);
        }

        @Override
        public String configLabel(TypeBlock tb) {
            return ArscData.configLabel(tb);
        }

        @Override
        public List<ResourceEntry> resourcesOf(SpecTypePair spec) {
            return ArscData.resourcesOf(spec);
        }

        @Override
        public List<ResourceEntry> resourcesOf(TypeBlock tb) {
            return ArscData.resourcesOf(tb);
        }

        @Override
        public String typeIdHex(PackageBlock pkg, SpecTypePair spec) {
            return ArscData.typeIdHex(pkg, spec);
        }

        @Override
        public String entryValue(Entry e) {
            return ArscData.entryValue(e);
        }

        @Override
        public String entryIdHex(Entry e) {
            return ArscData.entryIdHex(e);
        }
    }
}
