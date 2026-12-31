package io.github.abdurazaaqmohammed.domain.reader.epub;

import org.xmlpull.v1.XmlPullParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;

/**
 * DOCX document rules: word/document.xml pull parsing into chapter HTML.
 * Moved verbatim from feature/reader/TextBookEngine.java:752-826
 * (shared zip/xml helpers delegate to {@link BookZipXml}).
 */
public final class DocxDocument {

    private DocxDocument() {}

    // Moved verbatim from TextBookEngine.java:752-814
    // (xmlParser -> BookZipXml.xmlParser, local -> BookZipXml.local).
    public static List<String[]> parseDocx(byte[] xml) throws Exception {
        List<String[]> chapters = new ArrayList<>();
        StringBuilder body = new StringBuilder();
        StringBuilder para = new StringBuilder();
        String heading = null;
        int headingLevel = 0;
        boolean inParagraph = false;
        boolean inText = false;
        XmlPullParser parser = BookZipXml.xmlParser(new java.io.ByteArrayInputStream(xml));
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            String name = BookZipXml.local(parser);
            if (event == XmlPullParser.START_TAG) {
                if (name.equals("p")) {
                    inParagraph = true;
                    para.setLength(0);
                    headingLevel = 0;
                } else if (inParagraph && name.equals("pStyle")) {
                    String style = parser.getAttributeValue(null, "val");
                    if (style == null) {
                        for (int i = 0; i < parser.getAttributeCount(); i++) {
                            if (BookZipXml.local(parser, i).equals("val")) style = parser.getAttributeValue(i);
                        }
                    }
                    if (style != null) {
                        String lower = style.toLowerCase(Locale.ROOT);
                        if (lower.startsWith("heading1") || lower.equals("title")) headingLevel = 1;
                        else if (lower.startsWith("heading2")) headingLevel = 2;
                        else if (lower.startsWith("heading")) headingLevel = 3;
                    }
                } else if (inParagraph && name.equals("t")) {
                    inText = true;
                } else if (inParagraph && name.equals("tab")) {
                    para.append(' ');
                } else if (inParagraph && name.equals("br")) {
                    para.append('\n');
                }
            } else if (event == XmlPullParser.TEXT) {
                if (inText && parser.getText() != null) para.append(parser.getText());
            } else if (event == XmlPullParser.END_TAG) {
                if (name.equals("t")) inText = false;
                else if (name.equals("p") && inParagraph) {
                    inParagraph = false;
                    String text = para.toString().trim();
                    if (text.isEmpty()) continue;
                    if (headingLevel == 1) {
                        flushDocxChapter(chapters, heading, body);
                        heading = text;
                        body.setLength(0);
                        body.append("<h1>").append(ReaderEngine.escapeHtml(text)).append("</h1>\n");
                    } else if (headingLevel > 0) {
                        body.append("<h").append(headingLevel).append('>')
                                .append(ReaderEngine.escapeHtml(text))
                                .append("</h").append(headingLevel).append(">\n");
                    } else {
                        body.append("<p>").append(ReaderEngine.escapeHtml(text)).append("</p>\n");
                    }
                }
            }
        }
        flushDocxChapter(chapters, heading, body);
        return chapters;
    }

    // Moved verbatim from TextBookEngine.java:823-826 (shared by parseOdt).
    static void flushDocxChapter(List<String[]> chapters, String heading, StringBuilder body) {
        if (body.length() == 0) return;
        chapters.add(new String[]{heading == null ? "" : heading, body.toString()});
    }
}
