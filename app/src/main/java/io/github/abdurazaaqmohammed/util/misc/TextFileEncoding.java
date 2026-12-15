package io.github.abdurazaaqmohammed.util.misc;

import org.mozilla.universalchardet.UniversalDetector;
import org.mozilla.universalchardet.prober.SingleByteCharsetProber;
import org.mozilla.universalchardet.prober.sequence.MacCyrillicModel;
import org.mozilla.universalchardet.prober.sequence.Win1251Model;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.util.ArrayList;
import java.util.List;

/** File encoding and signature are separate: UTF-8 never adds a BOM implicitly. */
public final class TextFileEncoding {
    public static final TextFileEncoding UTF8 = new TextFileEncoding("UTF-8", false);
    private static final int SAMPLE_BYTES = 65536;
    private final Charset charset;
    private final boolean bom;

    public TextFileEncoding(String name, boolean bom) {
        // Avoid Java's UTF-16 writer implicitly adding a big-endian signature.
        charset = Charset.forName("UTF-16".equalsIgnoreCase(name) ? "UTF-16BE" : name);
        this.bom = bom && signature(charset.name()).length > 0;
    }

    public String charsetName() { return charset.name(); }
    public boolean hasBom() { return bom; }
    public String displayName() {
        return charset.name() + (signature(charset.name()).length > 0 ? (bom ? " (BOM)" : " (no BOM)") : "");
    }

    // Broad zArchiver-style list. Availability is runtime/provider dependent
    // (Android uses ICU), so every name is filtered below: unsupported names
    // and decode-only charsets (no usable encoder for saving) are skipped,
    // and aliases are deduplicated by canonical charset name.
    private static final String[] CHOICE_NAMES = {
            "UTF-8", "UTF-16LE", "UTF-16BE", "UTF-32LE", "UTF-32BE",
            "US-ASCII",
            "ISO-8859-1", "ISO-8859-2", "ISO-8859-3", "ISO-8859-4", "ISO-8859-5",
            "ISO-8859-6", "ISO-8859-7", "ISO-8859-8", "ISO-8859-9", "ISO-8859-10",
            "ISO-8859-13", "ISO-8859-14", "ISO-8859-15", "ISO-8859-16",
            "windows-1250", "windows-1251", "windows-1252", "windows-1253", "windows-1254",
            "windows-1255", "windows-1256", "windows-1257", "windows-1258", "windows-874",
            "KOI8-R", "KOI8-U", "IBM866",
            "IBM437", "IBM775", "IBM850", "IBM852", "IBM855", "IBM857", "IBM862",
            "IBM863", "IBM864", "IBM865", "IBM869",
            "GB2312", "GBK", "GB18030", "Big5", "Big5-HKSCS", "EUC-TW",
            "Shift_JIS", "windows-31j", "EUC-JP", "ISO-2022-JP", "ISO-2022-JP-2",
            "EUC-KR", "windows-949", "ISO-2022-KR", "ISO-2022-CN",
            "TIS-620", "x-MacCyrillic"
    };

    public static List<TextFileEncoding> choices() {
        List<TextFileEncoding> result = new ArrayList<>();
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        for (String name : CHOICE_NAMES) {
            if (!Charset.isSupported(name)) continue;
            Charset charset = Charset.forName(name);
            if (!seen.add(charset.name())) continue;
            if (!canEncode(charset)) continue;
            result.add(new TextFileEncoding(charset.name(), false));
            if (signature(charset.name()).length > 0) result.add(new TextFileEncoding(charset.name(), true));
        }
        return result;
    }

    private static boolean canEncode(Charset charset) {
        try {
            return charset.newEncoder().canEncode('a');
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Bounded sampling, with reset so pipes/content-provider streams work too. */
    public static TextFileEncoding detect(BufferedInputStream input) throws IOException {
        input.mark(SAMPLE_BYTES + 1);
        byte[] sample = new byte[SAMPLE_BYTES];
        int length = 0;
        boolean eof = false;
        while (length < sample.length) {
            int read = input.read(sample, length, sample.length - length);
            if (read < 0) { eof = true; break; }
            if (read == 0) continue;
            length += read;
        }
        input.reset();
        TextFileEncoding signed = detectSignature(sample, length);
        if (signed != null) return signed;
        if (length >= 8) {
            int groups = length / 4;
            int[] zeroes = new int[4];
            for (int i = 0; i < groups * 4; i++) if (sample[i] == 0) zeroes[i & 3]++;
            if (zeroes[0] < groups * 0.1 && zeroes[1] > groups * 0.8
                    && zeroes[2] > groups * 0.8 && zeroes[3] > groups * 0.8
                    && Charset.isSupported("UTF-32LE")) return new TextFileEncoding("UTF-32LE", false);
            if (zeroes[3] < groups * 0.1 && zeroes[0] > groups * 0.8
                    && zeroes[1] > groups * 0.8 && zeroes[2] > groups * 0.8
                    && Charset.isSupported("UTF-32BE")) return new TextFileEncoding("UTF-32BE", false);
        }
        // UTF-16 ASCII-heavy files without a signature are otherwise valid UTF-8
        // containing NULs. Require a strong, consistent byte-position pattern.
        if (length >= 2) {
            int even = 0, odd = 0;
            for (int i = 0; i < length; i++) if (sample[i] == 0) { if ((i & 1) == 0) even++; else odd++; }
            int pairs = length / 2;
            if (odd > pairs * 0.6 && even < pairs * 0.1) return new TextFileEncoding("UTF-16LE", false);
            if (even > pairs * 0.6 && odd < pairs * 0.1) return new TextFileEncoding("UTF-16BE", false);
        }
        CharsetDecoder utf8 = UTF8.charset.newDecoder();
        if (!utf8.decode(ByteBuffer.wrap(sample, 0, length), CharBuffer.allocate(length + 1), eof).isError()) {
            return UTF8;
        }
        UniversalDetector detector = new UniversalDetector(null);
        detector.handleData(sample, 0, length);
        detector.dataEnd();
        String detected = detector.getDetectedCharset();
        if (detected != null && (detected.equalsIgnoreCase("MACCYRILLIC")
                || detected.equalsIgnoreCase("x-MacCyrillic"))) {
            // The Russian models overlap heavily. A saturated Windows score
            // can lose to Mac by less than 1%; use Windows as the near-tie prior,
            // while retaining a clearly stronger Mac result.
            SingleByteCharsetProber windows = new SingleByteCharsetProber(new Win1251Model());
            SingleByteCharsetProber mac = new SingleByteCharsetProber(new MacCyrillicModel());
            windows.handleData(sample, 0, length);
            mac.handleData(sample, 0, length);
            if (windows.getConfidence() >= 0.9f && mac.getConfidence() - windows.getConfidence() <= 0.01f) {
                detected = "windows-1251";
            }
        }
        if (detected != null && Charset.isSupported(detected)) return new TextFileEncoding(detected, false);
        // A guess, never proof: users can reload with a different encoding.
        return new TextFileEncoding("windows-1252", false);
    }

    public Reader reader(BufferedInputStream input) throws IOException {
        return reader(input, true);
    }

    /**
     * Opens a reader for this encoding, consuming a matching BOM signature if present.
     * Callers opening files with guessed encodings can pass {@code strict = false} on fallback
     * so files with malformed trailing bytes still open instead of failing completely.
     */
    public Reader reader(BufferedInputStream input, boolean strict) throws IOException {
        // Consume only a matching signature. Never expose it as editable U+FEFF.
        byte[] prefix = signature(charset.name());
        if (prefix.length > 0) {
            input.mark(4);
            boolean match = true;
            for (byte b : prefix) if (input.read() != (b & 255)) { match = false; break; }
            if (!match) input.reset();
        }
        CodingErrorAction action = strict ? CodingErrorAction.REPORT : CodingErrorAction.REPLACE;
        return new InputStreamReader(input, charset.newDecoder()
                .onMalformedInput(action).onUnmappableCharacter(action));
    }

    /** Preflight before opening/truncating a destination; constant extra memory. */
    public void validate(CharSequence text) throws IOException {
        write(text, new OutputStream() {
            @Override public void write(int b) { }
            @Override public void write(byte[] b, int offset, int length) { }
        });
    }

    public void write(CharSequence text, OutputStream output) throws IOException {
        if (bom) output.write(signature(charset.name()));
        // Close the encoder to detect a final unpaired surrogate, without closing
        // the caller's stream. REPORT prevents silently replacing text with '?'.
        OutputStream nonClosing = new java.io.FilterOutputStream(output) {
            @Override public void write(byte[] b, int off, int len) throws IOException { out.write(b, off, len); }
            @Override public void close() throws IOException { flush(); }
        };
        try (Writer writer = new OutputStreamWriter(nonClosing, charset.newEncoder()
                .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT))) {
            char[] buffer = new char[8192];
            for (int offset = 0; offset < text.length();) {
                int count = Math.min(buffer.length, text.length() - offset);
                for (int i = 0; i < count; i++) buffer[i] = text.charAt(offset + i);
                writer.write(buffer, 0, count);
                offset += count;
            }
        }
    }

    private static TextFileEncoding detectSignature(byte[] bytes, int length) {
        for (String name : new String[]{"UTF-32BE", "UTF-32LE", "UTF-8", "UTF-16BE", "UTF-16LE"}) {
            byte[] sig = signature(name);
            if (length < sig.length || !Charset.isSupported(name)) continue;
            boolean match = true;
            for (int i = 0; i < sig.length; i++) if (sig[i] != bytes[i]) { match = false; break; }
            if (match) return new TextFileEncoding(name, true);
        }
        return null;
    }

    private static byte[] signature(String name) {
        switch (name) {
            case "UTF-8": return new byte[]{(byte) 0xef, (byte) 0xbb, (byte) 0xbf};
            case "UTF-16LE": return new byte[]{(byte) 0xff, (byte) 0xfe};
            case "UTF-16BE": return new byte[]{(byte) 0xfe, (byte) 0xff};
            case "UTF-32LE": return new byte[]{(byte) 0xff, (byte) 0xfe, 0, 0};
            case "UTF-32BE": return new byte[]{0, 0, (byte) 0xfe, (byte) 0xff};
            default: return new byte[0];
        }
    }

    @Override public boolean equals(Object other) {
        return other instanceof TextFileEncoding && charset.equals(((TextFileEncoding) other).charset)
                && bom == ((TextFileEncoding) other).bom;
    }
    @Override public int hashCode() { return 31 * charset.hashCode() + (bom ? 1 : 0); }
    @Override public String toString() { return displayName(); }
}
