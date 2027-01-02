package io.github.abdu.nativelib;

// Extracted from ElfParser: strings extraction over string sections/segments.

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.List;

final class ElfParserStringsOps {

    private ElfParserStringsOps() {
    }

    static List<ElfParser.ElfString> allStrings(
            ElfParser parser, RandomAccessFile raf, int minLen, int maxResults)
            throws IOException {
        List<ElfParser.ElfString> out = new java.util.ArrayList<>();
        ElfParser.Section[] secs = parser.sections();
        if (secs != null && secs.length > 0) {
            for (ElfParser.Section s : secs) {
                if (s.size == 0 || s.type == 8 /* NOBITS */) continue;
                if ((s.flags & 2 /* SHF_ALLOC */) == 0 && (s.name == null || !s.name.contains("str"))) continue;
                extractStringsFromRange(raf, s.offset, s.addr, s.size, minLen, maxResults, out);
                if (out.size() >= maxResults) break;
            }
        } else {
            for (ElfParser.ProgramHeader ph : parser.segments()) {
                if (ph.type == 1 /* LOAD */ && ph.filesz > 0) {
                    extractStringsFromRange(raf, ph.offset, ph.vaddr, ph.filesz, minLen, maxResults, out);
                    if (out.size() >= maxResults) break;
                }
            }
        }
        return out;
    }

    private static void extractStringsFromRange(
            RandomAccessFile raf,
            long fileOff, long vaddr, long size, int minLen, int maxResults,
            List<ElfParser.ElfString> out) throws IOException {
        long lenToRead = Math.min(size, Math.max(0, raf.length() - fileOff));
        if (lenToRead <= 0) return;
        int bufSize = 65536;
        byte[] buf = new byte[bufSize];
        long pos = 0;
        int currentStart = -1;
        ByteArrayOutputStream currentStr = new ByteArrayOutputStream(128);

        while (pos < lenToRead && out.size() < maxResults) {
            int chunk = (int) Math.min(bufSize, lenToRead - pos);
            raf.seek(fileOff + pos);
            int read = raf.read(buf, 0, chunk);
            if (read <= 0) break;

            for (int i = 0; i < read; i++) {
                byte b = buf[i];
                boolean isPrintable = (b >= 0x20 && b <= 0x7E) || b == '\t';
                if (isPrintable) {
                    if (currentStart < 0) {
                        currentStart = (int) (pos + i);
                    }
                    currentStr.write(b);
                } else {
                    if (currentStart >= 0) {
                        if (currentStr.size() >= minLen) {
                            String s = currentStr.toString(StandardCharsets.UTF_8.name());
                            if (isUsefulString(s)) {
                                long strOffset = fileOff + currentStart;
                                long strVaddr = vaddr >= 0 ? (vaddr + currentStart) : strOffset;
                                out.add(new ElfParser.ElfString(strVaddr, strOffset, s, s.length()));
                                if (out.size() >= maxResults) break;
                            }
                        }
                        currentStart = -1;
                        currentStr.reset();
                    }
                }
            }
            pos += read;
        }
        if (currentStart >= 0 && currentStr.size() >= minLen && out.size() < maxResults) {
            String s = currentStr.toString(StandardCharsets.UTF_8.name());
            if (isUsefulString(s)) {
                long strOffset = fileOff + currentStart;
                long strVaddr = vaddr >= 0 ? (vaddr + currentStart) : strOffset;
                out.add(new ElfParser.ElfString(strVaddr, strOffset, s, s.length()));
            }
        }
    }

    private static boolean isUsefulString(String s) {
        if (s == null || s.length() < 4) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) {
                return true;
            }
        }
        return s.length() >= 6;
    }
}