package io.github.abdurazaaqmohammed.domain.files;

import com.apk.axml.aXMLDecoder;
import com.apk.axml.aXMLUtils.AXmlResourceParser;
import com.apk.axml.serializableItems.ResEntry;

import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.domain.files.XmlSearchOptions.XmlSearchType;

/**
 * Binary AXML typed search scanner using {@link AXmlResourceParser} directly
 * without building full XML strings for String/ResourceId/Color/Integer modes.
 */
public final class BinaryXmlSearchScanner {

    /** Local copies of android.util.TypedValue type constants. Keeps domain free of android. */
    private static final int TYPE_REFERENCE = 0x01;
    private static final int TYPE_ATTRIBUTE = 0x02;
    private static final int TYPE_STRING = 0x03;
    private static final int TYPE_INT_DEC = 0x10;
    private static final int TYPE_INT_HEX = 0x11;
    private static final int TYPE_INT_COLOR_ARGB8 = 0x1c;
    private static final int TYPE_INT_COLOR_RGB8 = 0x1d;
    private static final int TYPE_INT_COLOR_ARGB4 = 0x1e;
    private static final int TYPE_INT_COLOR_RGB4 = 0x1f;
    private static final int TYPE_FIRST_COLOR_INT = TYPE_INT_COLOR_ARGB8;
    private static final int TYPE_LAST_COLOR_INT = TYPE_INT_COLOR_RGB4;

    private BinaryXmlSearchScanner() {
    }

    /** Indexes parsed resource entries by numeric resource ID once for a scan pass. */
    public static Map<Integer, ResEntry> indexResources(List<ResEntry> entries) {
        if (entries == null || entries.isEmpty()) return null;
        Map<Integer, ResEntry> map = new HashMap<>(entries.size() * 2);
        for (ResEntry entry : entries) {
            if (entry != null) {
                map.putIfAbsent(entry.getResourceId(), entry);
            }
        }
        return map;
    }

    /**
     * Scans a binary AXML payload according to {@code options}.
     *
     * @return {@code true} if binary AXML parsed cleanly, {@code false} if decoding failed
     * so callers can fall back to UTF-8 plain-text scanning.
     */
    public static boolean searchBinaryXml(
            byte[] bytes,
            File file,
            String displayName,
            String normQuery,
            XmlSearchOptions options,
            Pattern pattern,
            Map<Integer, ResEntry> resById,
            List<ContentHit> hits,
            int maxHits) {
        if (hits.size() >= maxHits) return true;
        XmlSearchOptions opts = options != null ? options : XmlSearchOptions.defaults(true, false, false);
        if (opts.type == XmlSearchType.XML) {
            try {
                Map<Integer, ResEntry> lookup = opts.id2Name ? resById : null;
                String decoded = aXMLDecoder.withIndexedResources(new ByteArrayInputStream(bytes), lookup)
                        .decodeAsString();
                if (decoded == null) return false;
                PlainXmlSearchScanner.searchPlainXml(decoded, file, displayName, normQuery, opts, pattern, hits, maxHits);
                return true;
            } catch (Exception ignored) {
                return false;
            }
        }

        Integer exactResId = (opts.type == XmlSearchType.RESOURCE_ID && pattern == null)
                ? PlainXmlSearchScanner.parseOptionalResourceId(normQuery)
                : null;

        AXmlResourceParser parser = new AXmlResourceParser();
        try {
            parser.open(new ByteArrayInputStream(bytes));
            int fallbackLine = 0;
            while (hits.size() < maxHits) {
                int event = parser.next();
                if (event == XmlPullParser.END_DOCUMENT) break;
                if (event == XmlPullParser.START_TAG) {
                    fallbackLine++;
                    int lineNo = parser.getLineNumber() > 0 ? parser.getLineNumber() : fallbackLine;
                    int attrCount = parser.getAttributeCount();
                    for (int i = 0; i < attrCount && hits.size() < maxHits; i++) {
                        int type = parser.getAttributeValueType(i);
                        int data = parser.getAttributeValueData(i);
                        String attrName = formatAttrName(parser, i);
                        switch (opts.type) {
                            case STRING -> {
                                if (type == TYPE_STRING) {
                                    String val = parser.getAttributeValue(i);
                                    if (PlainXmlSearchScanner.matchesValue(val, normQuery, opts.matchCase, pattern)) {
                                        PlainXmlSearchScanner.addHit(hits, file, lineNo,
                                                attrName + "=\"" + val + "\"", displayName);
                                    }
                                }
                            }
                            case RESOURCE_ID -> {
                                boolean matched = false;
                                String displayVal = null;
                                if (type == TYPE_REFERENCE || type == TYPE_ATTRIBUTE) {
                                    String prefix = type == TYPE_ATTRIBUTE ? "?" : "@";
                                    String rawRef = prefix + String.format(Locale.ROOT, "%08X", data);
                                    String hexRef = String.format(Locale.ROOT, "0x%08X", data);
                                    String resolved = resolveResourceEntry(type, data,
                                            opts.id2Name ? resById : null);
                                    if ((exactResId != null && data == exactResId)
                                            || PlainXmlSearchScanner.matchesValue(rawRef, normQuery, opts.matchCase, pattern)
                                            || PlainXmlSearchScanner.matchesValue(hexRef, normQuery, opts.matchCase, pattern)
                                            || (resolved != null && PlainXmlSearchScanner.matchesValue(
                                                    resolved, normQuery, opts.matchCase, pattern))) {
                                        matched = true;
                                        displayVal = resolved != null ? resolved : rawRef;
                                    }
                                }
                                if (!matched && exactResId != null && parser.getAttributeNameResource(i) == exactResId) {
                                    matched = true;
                                    displayVal = String.format(Locale.ROOT, "0x%08X", parser.getAttributeNameResource(i));
                                }
                                if (matched) {
                                    PlainXmlSearchScanner.addHit(hits, file, lineNo,
                                            attrName + "=\"" + displayVal + "\"", displayName);
                                }
                            }
                            case COLOR -> {
                                if (type >= TYPE_FIRST_COLOR_INT && type <= TYPE_LAST_COLOR_INT) {
                                    String colorStr = formatColor(type, data);
                                    if (PlainXmlSearchScanner.matchesValue(colorStr, normQuery, opts.matchCase, pattern)) {
                                        PlainXmlSearchScanner.addHit(hits, file, lineNo,
                                                attrName + "=\"" + colorStr + "\"", displayName);
                                    }
                                }
                            }
                            case INTEGER -> {
                                if (type == TYPE_INT_DEC || type == TYPE_INT_HEX) {
                                    String dec = Integer.toString(data);
                                    String hex = type == TYPE_INT_HEX
                                            ? String.format(Locale.ROOT, "0x%08X", data) : null;
                                    if (PlainXmlSearchScanner.matchesValue(dec, normQuery, opts.matchCase, pattern)) {
                                        PlainXmlSearchScanner.addHit(hits, file, lineNo,
                                                attrName + "=\"" + dec + "\"", displayName);
                                    } else if (hex != null && PlainXmlSearchScanner.matchesValue(
                                            hex, normQuery, opts.matchCase, pattern)) {
                                        PlainXmlSearchScanner.addHit(hits, file, lineNo,
                                                attrName + "=\"" + hex + "\"", displayName);
                                    }
                                }
                            }
                            default -> {
                            }
                        }
                    }
                } else if (event == XmlPullParser.TEXT && opts.type == XmlSearchType.STRING) {
                    fallbackLine++;
                    int lineNo = parser.getLineNumber() > 0 ? parser.getLineNumber() : fallbackLine;
                    String text = parser.getText();
                    if (text != null && PlainXmlSearchScanner.matchesValue(text, normQuery, opts.matchCase, pattern)) {
                        PlainXmlSearchScanner.addHit(hits, file, lineNo, text.trim(), displayName);
                    }
                }
            }
            return true;
        } catch (Exception ignored) {
            return false;
        } finally {
            parser.close();
        }
    }

    private static String resolveResourceEntry(int attrType, int data, Map<Integer, ResEntry> resById) {
        if (resById == null) return null;
        ResEntry e = resById.get(data);
        if (e == null) return null;
        if (attrType == TYPE_ATTRIBUTE) {
            if (e.getName() != null) {
                return e.getName().length() > 1 ? "?" + e.getName().substring(1) : "?" + e.getName();
            }
            return e.getValue();
        }
        if (e.getName() != null) return e.getName();
        if (e.getValue() != null) return e.getValue();
        return e.getResAttr();
    }

    private static String formatColor(int type, int data) {
        return switch (type) {
            case TYPE_INT_COLOR_ARGB8 -> String.format(Locale.ROOT, "#%08X", data);
            case TYPE_INT_COLOR_RGB8 -> String.format(Locale.ROOT, "#%06X", data & 0x00FFFFFF);
            case TYPE_INT_COLOR_ARGB4 -> String.format(Locale.ROOT, "#%04X", data & 0x0000FFFF);
            case TYPE_INT_COLOR_RGB4 -> String.format(Locale.ROOT, "#%03X", data & 0x00000FFF);
            default -> String.format(Locale.ROOT, "#%08X", data);
        };
    }

    private static String formatAttrName(AXmlResourceParser parser, int index) {
        String prefix = parser.getAttributePrefix(index);
        String name = parser.getAttributeName(index);
        if (name == null) name = "";
        return (prefix != null && !prefix.isEmpty()) ? prefix + ":" + name : name;
    }
}
