package io.github.abdurazaaqmohammed.feature.reader;

import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipFile;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;

/** xlsx workbook loader for {@link OfficeDocEngine}. Package-private contract. */
final class XlsxLoader {

    static final int MAX_ROWS = 200;
    static final int MAX_COLS = 26;
    /** Sheet cap for one workbook. Do not parse past this count. */
    private static final int MAX_SHEETS = 256;
    private static final int DEFAULT_ROW_PX = 20;
    private static final int DEFAULT_COL_PX = 64;

    private XlsxLoader() {}

    /** Parse {@code book} and append one unit per sheet via {@code engine.addUnit}. */
    static void load(File book, OfficeDocEngine engine) throws Exception {
        try (ZipFile zip = new ZipFile(book)) {
            byte[] workbookBytes = entryBytes(zip, "xl/workbook.xml");
            if (workbookBytes == null) throw new IOException("XLSX workbook part missing");
            List<String[]> sheets = parseSheets(workbookBytes); // [name, relId]
            Map<String, String> rels = parseRels(zip);
            List<String> sharedStrings = parseSharedStrings(zip);
            OfficeDiagnosticLog.log(null, "xlsx sheets=%d rels=%d sharedStrings=%d",
                    sheets.size(), rels.size(), sharedStrings.size());
            // Stop at the sheet cap. Do not parse unbounded workbooks.
            for (int i = 0; i < sheets.size() && i < MAX_SHEETS; i++) {
                String name = sheets.get(i)[0];
                String target = rels.get(sheets.get(i)[1]);
                Sheet sheet = target == null
                        ? new Sheet()
                        : parseSheet(zip, zipPath(target), sharedStrings);
                OfficeDiagnosticLog.log(null, "xlsx sheet %d name=%s target=%s rows=%d",
                        i, name, target, sheet.rows.size());
                String title = name == null || name.isEmpty() ? "Part " + (i + 1) : name;
                engine.addUnit(title, sheet.html, sheet.text,
                        new OfficeDocEngine.PageSpec(sheet.widthPx, sheet.heightPx));
            }
        }
    }

    // ---- SLICE-PART-2 ----

    /** Zip entries may be stored with a leading slash; try both spellings. */
    private static byte[] entryBytes(ZipFile zip, String path) throws IOException {
        byte[] bytes = TextBookEngine.readEntry(zip, path);
        if (bytes == null) bytes = TextBookEngine.readEntry(zip, "/" + path);
        return bytes;
    }

    /** Resolve a relationship target against the {@code xl/} base part. */
    private static String zipPath(String target) {
        String t = target.replace('\\', '/');
        while (t.startsWith("/")) t = t.substring(1);
        if (!t.startsWith("xl/")) t = "xl/" + t;
        return t;
    }

    /** Returns sheet name + relationship id pairs in workbook order. */
    private static List<String[]> parseSheets(byte[] workbookXml) throws Exception {
        List<String[]> sheets = new ArrayList<>();
        XmlPullParser parser = TextBookEngine.xmlParser(new ByteArrayInputStream(workbookXml));
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            String name = TextBookEngine.local(parser);
            if (event == XmlPullParser.START_TAG && name.equals("sheet")) {
                sheets.add(new String[]{attr(parser, "name"), attr(parser, "id")});
            }
        }
        return sheets;
    }

    private static Map<String, String> parseRels(ZipFile zip) throws Exception {
        Map<String, String> rels = new HashMap<>();
        byte[] bytes = entryBytes(zip, "xl/_rels/workbook.xml.rels");
        if (bytes == null) return rels;
        XmlPullParser parser = TextBookEngine.xmlParser(new ByteArrayInputStream(bytes));
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            String name = TextBookEngine.local(parser);
            if (event == XmlPullParser.START_TAG && name.equals("Relationship")) {
                String id = attr(parser, "Id");
                String target = attr(parser, "Target");
                if (id != null && target != null) rels.put(id, target);
            }
        }
        return rels;
    }

    /** One string per {@code <si>}; all {@code <t>} text inside is concatenated. */
    private static List<String> parseSharedStrings(ZipFile zip) throws Exception {
        List<String> strings = new ArrayList<>();
        byte[] bytes = entryBytes(zip, "xl/sharedStrings.xml");
        if (bytes == null) return strings;
        XmlPullParser parser = TextBookEngine.xmlParser(new ByteArrayInputStream(bytes));
        StringBuilder current = new StringBuilder();
        boolean inItem = false;
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            String name = TextBookEngine.local(parser);
            if (event == XmlPullParser.START_TAG) {
                if (name.equals("si")) {
                    inItem = true;
                    current.setLength(0);
                }
            } else if (event == XmlPullParser.TEXT) {
                if (inItem && parser.getText() != null) current.append(parser.getText());
            } else if (event == XmlPullParser.END_TAG && name.equals("si")) {
                strings.add(current.toString());
                inItem = false;
            }
        }
        return strings;
    }

    /** Namespace-stripped attribute lookup by local name. */
    /** Namespace-stripped attribute lookup by local name. */
    static String attr(XmlPullParser parser, String localName) {
        String direct = parser.getAttributeValue(null, localName);
        if (direct != null) return direct;
        for (int i = 0; i < parser.getAttributeCount(); i++) {
            if (TextBookEngine.local(parser, i).equals(localName)) return parser.getAttributeValue(i);
        }
        return null;
    }

    // ---- SLICE-PART-3 ----

    /** One sheet's preview data: rows of cell text plus the fixed canvas size. */
    private static final class Sheet {
        final List<TreeMap<Integer, String>> rows = new ArrayList<>();
        boolean rowDropped;
        String html = "";
        String text = "";
        int widthPx = DEFAULT_COL_PX;
        int heightPx = DEFAULT_ROW_PX;
    }

    /**
     * Extracts cell text for t="s", t="inlineStr", t="str" and plain numbers
     * only. Styles, dates, merges and widths are deferred to later slices.
     */
    private static Sheet parseSheet(ZipFile zip, String path,
                                    List<String> sharedStrings) throws Exception {
        Sheet sheet = new Sheet();
        byte[] bytes = entryBytes(zip, path);
        if (bytes == null) {
            finishSheet(sheet);
            return sheet;
        }
        XmlPullParser parser = TextBookEngine.xmlParser(new ByteArrayInputStream(bytes));
        TreeMap<Integer, String> row = null;
        int cellCol = 0;
        String cellType = "";
        boolean inValue = false;
        boolean inInline = false;
        boolean inInlineText = false;
        StringBuilder valueBuf = new StringBuilder();
        StringBuilder inlineBuf = new StringBuilder();
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            String name = TextBookEngine.local(parser);
            if (event == XmlPullParser.START_TAG) {
                switch (name) {
                    case "row":
                        row = new TreeMap<>();
                        break;
                    case "c":
                        cellType = attr(parser, "t");
                        if (cellType == null) cellType = "";
                        int[] ref = parseRef(attr(parser, "r"));
                        cellCol = ref != null ? ref[1] : (row == null ? 0 : row.size());
                        valueBuf.setLength(0);
                        inlineBuf.setLength(0);
                        break;
                    case "v":
                        inValue = true;
                        break;
                    case "is":
                        inInline = true;
                        break;
                    case "t":
                        inInlineText = inInline;
                        break;
                    default:
                        break;
                }
            } else if (event == XmlPullParser.TEXT) {
                if (parser.getText() == null) continue;
                if (inValue) valueBuf.append(parser.getText());
                else if (inInlineText) inlineBuf.append(parser.getText());
            } else if (event == XmlPullParser.END_TAG) {
                switch (name) {
                    case "v":
                        inValue = false;
                        break;
                    case "t":
                        inInlineText = false;
                        break;
                    case "is":
                        inInline = false;
                        break;
                    case "c": {
                        String text = cellText(cellType, valueBuf.toString(),
                                inlineBuf.toString(), sharedStrings);
                        if (row != null && cellCol < MAX_COLS) row.put(cellCol, text);
                        break;
                    }
                    case "row":
                        if (row != null) {
                            if (sheet.rows.size() < MAX_ROWS) sheet.rows.add(row);
                            else sheet.rowDropped = true;
                        }
                        row = null;
                        break;
                    default:
                        break;
                }
            }
        }
        finishSheet(sheet);
        return sheet;
    }

    /** "A1" to the 0-based column index; -1 when missing or malformed. */
    private static int[] parseRef(String ref) {
        if (ref == null) return null;
        int i = 0;
        int col = 0;
        while (i < ref.length() && Character.isLetter(ref.charAt(i))) {
            col = col * 26 + (Character.toUpperCase(ref.charAt(i)) - 'A' + 1);
            i++;
        }
        if (i == 0 || i >= ref.length()) return null;
        try {
            return new int[]{Integer.parseInt(ref.substring(i)) - 1, col - 1};
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    // ---- SLICE-PART-4 ----

    /** Resolve one cell's display text from its type and raw value. */
    private static String cellText(String type, String rawValue, String inlineValue,
                                   List<String> sharedStrings) {
        switch (type) {
            case "s": {
                String v = rawValue.trim();
                if (v.isEmpty()) return "";
                try {
                    int index = Integer.parseInt(v);
                    return index >= 0 && index < sharedStrings.size()
                            ? sharedStrings.get(index) : "";
                } catch (NumberFormatException ignored) {
                    return "";
                }
            }
            case "inlineStr":
                return inlineValue;
            case "str":
            case "e":
                return rawValue;
            default:
                return rawValue.trim();
        }
    }

    /** Fixed 64px-column, 20px-row canvas; emits one <tr> per stored row. */
    private static void finishSheet(Sheet sheet) {
        int maxCol = 0;
        StringBuilder html = new StringBuilder();
        StringBuilder text = new StringBuilder();
        html.append("<table>");
        if (sheet.rows.isEmpty()) html.append("<tr><td></td></tr>");
        for (TreeMap<Integer, String> row : sheet.rows) {
            if (!row.isEmpty()) maxCol = Math.max(maxCol, row.lastKey());
            html.append("<tr>");
            int width = row.isEmpty() ? 0 : row.lastKey();
            for (int c = 0; c <= width; c++) {
                String value = row.get(c);
                html.append("<td>").append(ReaderEngine.escapeHtml(value == null ? "" : value))
                        .append("</td>");
                if (value != null && !value.isEmpty()) text.append(value).append('\n');
            }
            html.append("</tr>");
        }
        if (sheet.rowDropped) {
            html.append("<tr><td>[truncated]</td></tr>");
            text.append("[truncated]");
        }
        html.append("</table>");
        sheet.html = html.toString();
        if (text.length() > 0 && text.charAt(text.length() - 1) == '\n') {
            text.setLength(text.length() - 1);
        }
        sheet.text = text.toString();
        sheet.widthPx = Math.max((maxCol + 1) * DEFAULT_COL_PX, DEFAULT_COL_PX);
        sheet.heightPx = Math.max(sheet.rows.size() * DEFAULT_ROW_PX, DEFAULT_ROW_PX);
    }
}
