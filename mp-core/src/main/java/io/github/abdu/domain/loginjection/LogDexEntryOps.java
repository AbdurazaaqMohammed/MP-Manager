// LogInjector DEX entry lookup, reading and ordering. Bodies move verbatim from LogInjector.
package io.github.abdu.domain.loginjection;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
public final class LogDexEntryOps {

    static boolean isBranchOffsetOverflow(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause.getMessage() != null
                    && cause.getMessage().contains("Offset must be in [-32768, 32767]")) {
                return true;
            }
        }
        return false;
    }

    /** DEX entry names to headers, sorted by DEX number. The zip stays open. */
    static Map<String, FileHeader> dexHeaders(ZipFile zip) throws IOException {
        Map<String, FileHeader> headers = new LinkedHashMap<>();
        for (FileHeader header : zip.getFileHeaders()) {
            if (header == null || header.isDirectory()) continue;
            String name = header.getFileName();
            if (name != null && LogInjector.DEX_ENTRY.matcher(name).matches()) {
                headers.put(name, header);
            }
        }
        List<String> names = new ArrayList<>(headers.keySet());
        Collections.sort(names, Comparator.comparingInt(LogDexEntryOps::dexNumber));
        Map<String, FileHeader> sorted = new LinkedHashMap<>();
        for (String name : names) sorted.put(name, headers.get(name));
        return sorted;
    }

    static byte[] readDex(ZipFile zip, FileHeader header) throws IOException {
        try (InputStream input = zip.getInputStream(header);
             ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[65536];
            int read;
            while ((read = input.read(chunk)) != -1) buffer.write(chunk, 0, read);
            return buffer.toByteArray();
        }
    }

    static int dexNumber(String name) {
        String digits = name.substring("classes".length(), name.length() - ".dex".length());
        if (digits.isEmpty()) return 1;
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

}
