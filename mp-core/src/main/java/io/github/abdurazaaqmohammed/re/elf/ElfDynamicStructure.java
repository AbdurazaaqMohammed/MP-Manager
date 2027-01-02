package io.github.abdurazaaqmohammed.re.elf;

import io.github.abdurazaaqmohammed.re.api.ElfDynamicEditor;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.re.api.ElfStructureData;

/**
 * Builds structure-tab library rows and dynamic-tag rows from
 * {@link ElfDynamicEditor}. New values can be edited in place later; this
 * class never changes the file.
 */
public final class ElfDynamicStructure {

    private ElfDynamicStructure() {
    }

    public static List<ElfStructureData.Entry> libraries(File file) {
        ElfDynamicEditor.Snapshot snapshot = inspect(file);
        if (snapshot == null) return new ArrayList<>();
        List<ElfStructureData.Entry> out = new ArrayList<>();
        int idx = 0;
        for (ElfDynamicEditor.Entry d : snapshot.neededEntries()) {
            ElfStructureData.Entry e = new ElfStructureData.Entry();
            e.category = ElfStructureData.CAT_LIBRARIES;
            e.index = idx;
            e.name = d.stringValue != null ? d.stringValue : "";
            e.section = "DYNAMIC";
            e.offset = d.resolvedString
                    ? d.stringOffset : snapshot.dynstrOffset + d.value;
            e.hasOffset = true;
            e.subtitle = "DT_NEEDED #" + idx + " \u00b7 dynstr+"
                    + String.format(Locale.US, "%08X", d.value);
            e.detail("Index", String.valueOf(idx));
            e.detail("Dependency type", "DT_NEEDED");
            e.detail("Dependency order", String.valueOf(idx));
            e.detail("Dynamic string", e.name);
            e.detail("Dynamic string offset", "0x" + Long.toHexString(e.offset));
            out.add(e);
            idx++;
        }
        return out;
    }

    public static List<ElfStructureData.DynamicTag> dynamicTags(File file) {
        ElfDynamicEditor.Snapshot snapshot = inspect(file);
        if (snapshot == null) return new ArrayList<>();
        List<ElfStructureData.DynamicTag> out = new ArrayList<>();
        for (ElfDynamicEditor.Entry d : snapshot.entries) {
            ElfStructureData.DynamicTag t = new ElfStructureData.DynamicTag();
            t.tag = d.tag;
            t.tagName = d.tagName;
            t.value = d.value;
            t.resolved = resolveValue(d);
            t.offsetHex = "0x" + Long.toHexString(d.entryOffset);
            out.add(t);
        }
        return out;
    }

    private static ElfDynamicEditor.Snapshot inspect(File file) {
        try {
            return ElfDynamicEditor.inspect(file);
        } catch (Exception e) {
            return null;
        }
    }

    private static String resolveValue(ElfDynamicEditor.Entry d) {
        if (d.stringValued) {
            return d.resolvedString && d.stringValue != null ? d.stringValue : "";
        }
        int tag = (int) d.tag;
        switch (tag) {
            case 30:
                return decodeFlags(d.value);
            case 0x6ffffffb:
                return decodeFlags1(d.value);
            case 24:
                return "BIND_NOW";
            case 22:
                return "TEXTREL";
            default:
                return "";
        }
    }

    private static String decodeFlags(long v) {
        List<String> parts = new ArrayList<>();
        if ((v & 0x1) != 0) parts.add("ORIGIN");
        if ((v & 0x2) != 0) parts.add("SYMBOLIC");
        if ((v & 0x4) != 0) parts.add("TEXTREL");
        if ((v & 0x8) != 0) parts.add("BIND_NOW");
        if ((v & 0x10) != 0) parts.add("STATIC_TLS");
        return join(parts);
    }

    private static String decodeFlags1(long v) {
        String[][] bits = {{"NOW", "0x1"}, {"GLOBAL", "0x2"}, {"GROUP", "0x4"}, {"NODELETE", "0x8"},
                {"LOADFLTR", "0x10"}, {"INITFIRST", "0x20"}, {"NOOPEN", "0x40"}, {"ORIGIN", "0x80"},
                {"DIRECT", "0x100"}, {"TRANS", "0x200"}, {"INTERPOSE", "0x400"}, {"NODEFLIB", "0x800"},
                {"NODUMP", "0x1000"}, {"CONFALT", "0x2000"}, {"ENDFILTEE", "0x4000"},
                {"DISPRELDNE", "0x8000"}, {"DISPRELPND", "0x10000"}, {"NODIRECT", "0x20000"},
                {"IGNMULDEF", "0x40000"}, {"NOKSYMS", "0x80000"}, {"NOHDR", "0x100000"},
                {"EDITED", "0x200000"}, {"NORELOC", "0x400000"}, {"SYMINTPOSE", "0x800000"},
                {"GLOBAUDIT", "0x1000000"}, {"SINGLETON", "0x2000000"}, {"STUB", "0x4000000"},
                {"PIE", "0x8000000"}};
        List<String> parts = new ArrayList<>();
        for (String[] b : bits) {
            if ((v & Long.decode(b[1])) != 0) parts.add(b[0]);
        }
        return join(parts);
    }

    private static String join(List<String> parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (sb.length() > 0) sb.append(" | ");
            sb.append(p);
        }
        return sb.toString();
    }
}
