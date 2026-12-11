package io.github.abdurazaaqmohammed.feature.epub;

import android.util.Base64;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** An EPUB with a nested OPF, encoded chapter names, relative assets and UTF-8 boundary text. */
public final class EpubFixtures {
    private EpubFixtures() {}

    public static File nestedBook(File directory) throws IOException {
        File epub = File.createTempFile("fixture-", ".epub", directory);
        StringBuilder padding = new StringBuilder();
        String prefix = "<html><head><title>Fixture first</title>"
                + "<link rel='stylesheet' href='../styles/book.css'/></head><body>";
        for (int i = prefix.length(); i < 16383; i++) padding.append('a');
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(epub))) {
            text(zip, "META-INF/container.xml", "<container><rootfiles><rootfile "
                    + "full-path='OPS/package/book.opf'/></rootfiles></container>");
            text(zip, "OPS/package/book.opf", "<package xmlns:dc='http://purl.org/dc/elements/1.1/'>"
                    + "<metadata><dc:title>EPUB fixture</dc:title></metadata><manifest>"
                    + "<item id='one' href='../text/first.xhtml'/>"
                    + "<item id='two' href='../text/a+b%20%25.xhtml#part%202'/>"
                    + "<item id='three' href='../text/third.xhtml'/></manifest><spine>"
                    + "<itemref idref='one'/><itemref idref='two'/><itemref idref='three'/>"
                    + "</spine></package>");
            text(zip, "OPS/text/first.xhtml", prefix + padding + "😀é文"
                    + "<a href='a+b%20%25.xhtml#part%202'>Next link</a>"
                    + "<img id='local-image' src='../images/pixel.png'/></body></html>");
            text(zip, "OPS/text/a+b %.xhtml", "<html><head><title>Fixture second</title></head><body id='part 2'>"
                    + "second chapter</body></html>");
            text(zip, "OPS/text/third.xhtml", "<html><head><title>Fixture third</title></head>"
                    + "<body>third chapter</body></html>");
            text(zip, "OPS/styles/book.css", "body { color: rgb(10, 20, 30); }");
            zip.putNextEntry(new ZipEntry("OPS/images/pixel.png"));
            zip.write(Base64.decode(
                    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+a1xkAAAAASUVORK5CYII=",
                    Base64.DEFAULT));
            zip.closeEntry();
        }
        return epub;
    }

    private static void text(ZipOutputStream zip, String name, String value) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(value.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
