package io.github.abdurazaaqmohammed.re.translation;

import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ValueType;
import com.reandroid.xml.StyleDocument;

import java.util.LinkedHashMap;
import java.util.Map;

/** Resource-entry string read helpers extracted from {@link ArscTranslationEngine}. */
public final class ArscTranslationOps {

    private ArscTranslationOps() {
    }

    /** One read {@code string} entry: entry id, spec reference, and value. */
    public static final class StringEntryRecord {
        final int entryId;
        final int specRef;
        final String value;

        StringEntryRecord(int entryId, int specRef, String value) {
            this.entryId = entryId;
            this.specRef = specRef;
            this.value = value;
        }
    }

    /** Counts non-null string entries in {@code tb}. */
    public static int countStringEntries(TypeBlock tb) {
        int count = 0;
        if (tb == null) return 0;
        try {
            for (Entry e : tb.listEntries(true)) {
                if (e == null || e.isNull()) continue;
                try {
                    if (!e.isComplex() && e.getValueType() == ValueType.STRING
                            && readEntryString(e) != null) {
                        count++;
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        return count;
    }

    /** Reads string entries from {@code tb} into a map keyed by entry id. */
    public static Map<Integer, StringEntryRecord> readStringEntriesById(TypeBlock tb) {
        Map<Integer, StringEntryRecord> out = new LinkedHashMap<>();
        if (tb == null) return out;
        try {
            for (Entry e : tb.listEntries(true)) {
                if (e == null || e.isNull()) continue;
                try {
                    if (e.isComplex() || e.getValueType() != ValueType.STRING) continue;
                    String val = readEntryString(e);
                    if (val == null) continue;
                    int entryId = e.getId();
                    out.put(entryId, new StringEntryRecord(entryId, e.getSpecReference(), val));
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** Reads one entry value, preferring styled XML text when present. */
    public static String readEntryString(Entry entry) {
        StyleDocument styleDoc = entry.getValueAsStyleDocument();
        if (styleDoc != null && styleDoc.hasElements()) {
            return styleDoc.getXml(false);
        }
        return entry.getValueAsString();
    }
}