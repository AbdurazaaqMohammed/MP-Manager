package io.github.abdurazaaqmohammed.domain.reader.core;

import java.io.File;
import java.io.FileInputStream;
import java.util.Locale;

/** Book/document formats the unified reader can open, directly or via an engine pack. */
public enum ReaderFormat {
    PDF(false),
    EPUB(false),
    TXT(false),
    FB2(false),
    DOCX(false),
    ODT(false),
    RTF(false),
    MOBI(false),
    CBZ(false),
    CBR(false),
    DJVU(true),
    XLSX(false),
    PPTX(false);

    /** True when rendering needs an optional downloadable engine pack. */
    public final boolean needsEnginePack;

    ReaderFormat(boolean needsEnginePack) {
        this.needsEnginePack = needsEnginePack;
    }

    public boolean isFixedPage() {
        return this == PDF || this == CBZ || this == CBR || this == DJVU;
    }

    /** True for OOXML formats the unified Office engine opens (xlsx/pptx). */
    public boolean isOfficeFormat() {
        return this == XLSX || this == PPTX || this == DOCX;
    }

    public static String extensionOf(String name) {
        if (name == null) return "";
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        String base = slash >= 0 ? name.substring(slash + 1) : name;
        int dot = base.lastIndexOf('.');
        return dot > 0 ? base.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }

    public static ReaderFormat fromExtension(String ext) {
        if (ext == null) return null;
        switch (ext.toLowerCase(Locale.ROOT)) {
            case "pdf": return PDF;
            case "epub": return EPUB;
            case "txt": return TXT;
            case "fb2": return FB2;
            case "docx": return DOCX;
            case "xlsx": return XLSX;
            case "pptx": return PPTX;
            case "odt": return ODT;
            case "rtf": return RTF;
            case "mobi": case "azw": case "azw3": case "azw4": return MOBI;
            case "cbz": return CBZ;
            case "cbr": case "cb7": return CBR;
            case "djvu": case "djv": return DJVU;
            default: return null;
        }
    }

    /** Formats opened directly in the reader from the file list. TXT keeps the text editor. */
    public static boolean isDirectReaderExt(String ext) {
        ReaderFormat format = fromExtension(ext);
        return format != null && format != TXT;
    }

    /** Formats opened directly by filename, including compound {@code .fb2.zip} archives. */
    public static boolean isDirectReaderName(String fileName) {
        if (fileName == null) return false;
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".fb2.zip")) return true;
        // Compound office containers keep the reader path; plain .zip stays
        // with the archive browser unless the dispatcher's content sniff
        // proves office parts inside.
        if (lower.endsWith(".xlsx.zip") || lower.endsWith(".pptx.zip")) return true;
        return isDirectReaderExt(extensionOf(fileName));
    }

    /**
     * Detect by extension, then resolve ZIP-based formats by inner entries.
     * A .zip/.fb2.zip holding a single FB2 document maps to FB2. Zip sniffing
     * also runs for unknown extensions and for direct-office extensions whose
     * container is broken, so content always wins over a lying name.
     */
    public static ReaderFormat detect(File file) {
        if (file == null) return null;
        String ext = extensionOf(file.getName());
        ReaderFormat byExt = fromExtension(ext);
        if (byExt != null && byExt != FB2 && !"zip".equals(ext)) {
            // Trust the name only when the claimed container actually holds
            // that format's marker part; otherwise sniff.
            ReaderFormat inner = sniffZipIfContainer(file, byExt);
            return inner != null ? inner : byExt;
        }
        if ("zip".equals(ext) || byExt == FB2) {
            ReaderFormat inner = sniffZip(file);
            if (inner != null) return inner;
        }
        if (byExt == FB2) return FB2;
        if (byExt == null) {
            // Unknown extension: sniff the bytes before giving up.
            ReaderFormat inner = sniffZip(file);
            if (inner != null) return inner;
        }
        // Signature fallback: %PDF, AT&T DJVU, MOBI PalmDB name field.
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] head = new byte[16];
            int n = in.read(head);
            if (n >= 4 && head[0] == '%' && head[1] == 'P' && head[2] == 'D' && head[3] == 'F') return PDF;
            if (n >= 8 && head[0] == 'A' && head[1] == 'T' && head[2] == '&' && head[3] == 'T') return DJVU;
        } catch (Exception ignored) {
        }
        return byExt;
    }

    /**
     * Sniffs a claimed office/zip-container file only when the quick byte
     * check says it is a real zip; returns the inner format or null. Cheap:
     * four header bytes, then the full marker scan only for office claims.
     */
    static ReaderFormat sniffZipIfContainer(File file, ReaderFormat claimed) {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] head = new byte[4];
            int n = in.read(head);
            // PK\x03\x04 little-endian signature (also handles PK\x05\x06 empty).
            boolean zipLike = n >= 4 && head[0] == 'P' && head[1] == 'K'
                    && (head[2] == 3 || head[2] == 5 || head[2] == 7);
            if (!zipLike) return null;
        } catch (Exception ignored) {
            return null;
        }
        if (claimed == XLSX || claimed == PPTX || claimed == DOCX) {
            return sniffZip(file);
        }
        return null;
    }

    static ReaderFormat sniffZip(File file) {
        java.util.zip.ZipFile zip = null;
        try {
            zip = new java.util.zip.ZipFile(file);
            java.util.Enumeration<? extends java.util.zip.ZipEntry> entries = zip.entries();
            int count = 0;
            String fb2Entry = null;
            while (entries.hasMoreElements() && count++ < 512) {
                java.util.zip.ZipEntry entry = entries.nextElement();
                String name = entry.getName().toLowerCase(Locale.ROOT);
                if (entry.isDirectory()) continue;
                if (name.endsWith("mimetype")) {
                    try (java.io.InputStream in = zip.getInputStream(entry)) {
                        String mime = new String(readUpTo(in, 64), "UTF-8").trim();
                        if (mime.startsWith("application/epub+zip")) return EPUB;
                    } catch (Exception ignored) {
                    }
                } else if (name.equals("word/document.xml")) {
                    return DOCX;
                } else if (name.equals("xl/workbook.xml")) {
                    return XLSX;
                } else if (name.equals("ppt/presentation.xml")) {
                    return PPTX;
                } else if (name.toLowerCase(Locale.ROOT).endsWith(".fb2")) {
                    fb2Entry = name;
                }
            }
            // ODT marker: a 'mimetype' entry already handled; content.xml at root with
            // META-INF/manifest.xml is OpenDocument. Re-scan cheaply for manifest.
            java.util.Enumeration<? extends java.util.zip.ZipEntry> again = zip.entries();
            boolean hasContent = false;
            boolean hasManifest = false;
            boolean hasImage = false;
            while (again.hasMoreElements()) {
                String name = again.nextElement().getName().toLowerCase(Locale.ROOT);
                if (name.equals("content.xml")) hasContent = true;
                else if (name.equals("meta-inf/manifest.xml")) hasManifest = true;
                else if (isImageName(name)) hasImage = true;
            }
            if (hasContent && hasManifest) return ODT;
            if (fb2Entry != null) return FB2;
            if (hasImage) return CBZ;
        } catch (Exception ignored) {
        } finally {
            if (zip != null) {
                try { zip.close(); } catch (Exception ignored) {}
            }
        }
        return null;
    }

    private static boolean isImageName(String name) {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
                || lower.endsWith(".gif") || lower.endsWith(".webp") || lower.endsWith(".bmp");
    }

    private static byte[] readUpTo(java.io.InputStream in, int max) throws java.io.IOException {
        byte[] buffer = new byte[max];
        int total = 0;
        int read;
        while (total < max && (read = in.read(buffer, total, max - total)) > 0) total += read;
        byte[] out = new byte[total];
        System.arraycopy(buffer, 0, out, 0, total);
        return out;
    }
}
