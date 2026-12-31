package io.github.abdurazaaqmohammed.domain.reader.epub;

import org.xmlpull.v1.XmlPullParser;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;

/**
 * ODT document rules: content.xml pull parsing into chapter HTML.
 * Moved verbatim from feature/reader/TextBookEngine.java:845-904
 * (shared zip/xml helpers delegate to {@link BookZipXml}; chapter flushing
 * reuses {@link DocxDocument#flushDocxChapter}).
 */
public final class OdtDocument {

    private OdtDocument() {}

    // Moved verbatim from TextBookEngine.java:845-904
    // (xmlParser -> BookZipXml.xmlParser, local -> BookZipXml.local,
    // flushDocxChapter -> DocxDocument.flushDocxChapter).
    public static List<String[]> parseOdt(byte[] xml) throws Exception {
        List<String[]> chapters = new ArrayList<>();
        StringBuilder body = new StringBuilder();
        StringBuilder para = new StringBuilder();
        String heading = null;
        int headingLevel = 0;
        boolean inPara = false;
        boolean inHeading = false;
        XmlPullParser parser = BookZipXml.xmlParser(new java.io.ByteArrayInputStream(xml));
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            String name = BookZipXml.local(parser);
            if (event == XmlPullParser.START_TAG) {
                if (name.equals("h")) {
                    inHeading = true;
                    inPara = true;
                    para.setLength(0);
                    String outline = parser.getAttributeValue(null, "outline-level");
                    headingLevel = 1;
                    try {
                        if (outline != null) headingLevel = Math.min(6, Math.max(1, Integer.parseInt(outline)));
                    } catch (NumberFormatException ignored) {
                    }
                } else if (name.equals("p")) {
                    inPara = true;
                    inHeading = false;
                    para.setLength(0);
                } else if (name.equals("tab")) {
                    para.append(' ');
                } else if (name.equals("line-break")) {
                    para.append('\n');
                }
            } else if (event == XmlPullParser.TEXT) {
                if ((inPara || inHeading) && parser.getText() != null) para.append(parser.getText());
            } else if (event == XmlPullParser.END_TAG) {
                if (name.equals("h") && inHeading) {
                    String text = para.toString().trim();
                    inHeading = false;
                    inPara = false;
                    if (text.isEmpty()) continue;
                    if (headingLevel == 1) {
                        DocxDocument.flushDocxChapter(chapters, heading, body);
                        heading = text;
                        body.setLength(0);
                    }
                    body.append("<h").append(headingLevel).append('>')
                            .append(ReaderEngine.escapeHtml(text))
                            .append("</h").append(headingLevel).append(">\n");
                } else if (name.equals("p") && inPara && !inHeading) {
                    inPara = false;
                    String text = para.toString().trim();
                    if (!text.isEmpty()) {
                        body.append("<p>").append(ReaderEngine.escapeHtml(text)).append("</p>\n");
                    }
                }
            }
        }
        DocxDocument.flushDocxChapter(chapters, heading, body);
        return chapters;
    }
}
