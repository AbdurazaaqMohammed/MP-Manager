package io.github.abdurazaaqmohammed.re.impl.compare;

import android.content.Context;

import com.apk.axml.ResourceTableParser;
import com.apk.axml.aXMLDecoder;
import com.apk.axml.serializableItems.ResEntry;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;
import io.github.abdurazaaqmohammed.domain.compare.core.LineFilterMode;
import io.github.abdurazaaqmohammed.domain.compare.core.LineIgnoreMode;
import io.github.abdurazaaqmohammed.domain.compare.text.LoadedText;
import io.github.abdurazaaqmohammed.domain.compare.text.TextComparePort;
import io.github.abdurazaaqmohammed.domain.compare.text.TextDiffHunk;
import io.github.abdurazaaqmohammed.re.api.ManifestPermissionCommenter;
import io.github.abdurazaaqmohammed.re.impl.ReAppBinds;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.text.AbxUtil;
import io.github.abdurazaaqmohammed.util.text.TextDiffEngine;

/** Bridge from {@link TextComparePort} to {@link TextDiffEngine} and existing text decoders. */
public class TextCompareBridge implements TextComparePort {

    private final Context appContext;

    public TextCompareBridge() {
        this(null);
    }

    public TextCompareBridge(Context context) {
        Context resolved = context == null ? null : context.getApplicationContext();
        this.appContext = resolved != null ? resolved : context;
    }

    @Override
    public LoadedText loadText(String path, boolean isZip, String zipPath) throws Exception {
        ArrayList<String> lines = new ArrayList<>(4096);
        if (isZip) {
            try (ZipFile zf = new ZipFile(zipPath)) {
                ZipEntry ze = zf.getEntry(path);
                if (ze != null) {
                    try (BufferedInputStream bis = new BufferedInputStream(zf.getInputStream(ze), 65536)) {
                        if (AbxUtil.isAbxStream(bis)) {
                            return loadedFromString(AbxUtil.decodeToString(bis));
                        }
                        if (FileUtils.isAxml(bis)) {
                            List<ResEntry> res = loadZipResources(zf);
                            String decoded = new aXMLDecoder(bis, res).decodeAsString();
                            decoded = annotate(decoded, path);
                            return loadedFromString(decoded);
                        }
                        try (BufferedReader reader = new BufferedReader(new InputStreamReader(bis))) {
                            appendLines(lines, reader);
                        }
                    }
                    return new LoadedText(lines, entryEndsWithNewline(zf, ze));
                }
            }
            return new LoadedText(lines, true);
        }
        File file = new File(path);
        try (BufferedInputStream bis = new BufferedInputStream(new FileInputStream(file), 65536)) {
            if (AbxUtil.isAbxStream(bis)) {
                return loadedFromString(AbxUtil.decodeToString(bis));
            }
            if (FileUtils.isAxml(bis)) {
                String decoded = new aXMLDecoder(bis).decodeAsString();
                decoded = annotate(decoded, file.getName());
                return loadedFromString(decoded);
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(bis))) {
                appendLines(lines, reader);
            }
        }
        return new LoadedText(lines, fileEndsWithNewline(file));
    }

    @Override
    public List<LineDiff> buildDiff(List<String> leftRaw, boolean leftEndsWithNewline,
                                    List<String> rightRaw, boolean rightEndsWithNewline,
                                    LineIgnoreMode ignoreMode, boolean matchCase) {
        List<TextDiffEngine.DiffLine> built = TextDiffEngine.buildDiff(
                leftRaw, leftEndsWithNewline, rightRaw, rightEndsWithNewline,
                toEngineIgnore(ignoreMode), matchCase);
        List<LineDiff> out = new ArrayList<>(built.size());
        for (TextDiffEngine.DiffLine line : built) {
            out.add(new LineDiff(line.tag, line.oldLine, line.newLine, line.oldNumber, line.newNumber));
        }
        return out;
    }

    @Override
    public List<LineDiff> filter(List<LineDiff> lines, LineFilterMode mode) {
        List<TextDiffEngine.DiffLine> source = toEngineLines(lines);
        List<TextDiffEngine.DiffLine> filtered = TextDiffEngine.filter(source, toEngineFilter(mode));
        List<LineDiff> out = new ArrayList<>(filtered.size());
        for (TextDiffEngine.DiffLine line : filtered) {
            out.add(new LineDiff(line.tag, line.oldLine, line.newLine, line.oldNumber, line.newNumber));
        }
        return out;
    }

    @Override
    public List<TextDiffHunk> buildHunks(List<LineDiff> diffLines) {
        List<TextDiffEngine.DiffHunk> built = TextDiffEngine.buildHunks(toEngineLines(diffLines));
        List<TextDiffHunk> out = new ArrayList<>(built.size());
        for (TextDiffEngine.DiffHunk hunk : built) {
            out.add(new TextDiffHunk(hunk.tag, hunk.leftStart, hunk.leftEnd,
                    hunk.rightStart, hunk.rightEnd, hunk.firstDiffIndex));
        }
        return out;
    }

    @Override
    public String toUnifiedDiff(List<LineDiff> lines, List<String> oldRaw, List<String> newRaw,
                                String oldName, String newName,
                                boolean oldEndsWithNewline, boolean newEndsWithNewline) {
        return TextDiffEngine.toUnifiedDiff(toEngineLines(lines), oldRaw, newRaw,
                oldName, newName, oldEndsWithNewline, newEndsWithNewline);
    }

    private static TextDiffEngine.IgnoreMode toEngineIgnore(LineIgnoreMode mode) {
        return mode == null ? TextDiffEngine.IgnoreMode.NONE
                : TextDiffEngine.IgnoreMode.valueOf(mode.name());
    }

    private static TextDiffEngine.FilterMode toEngineFilter(LineFilterMode mode) {
        return mode == null ? TextDiffEngine.FilterMode.ALL
                : TextDiffEngine.FilterMode.valueOf(mode.name());
    }

    private static List<TextDiffEngine.DiffLine> toEngineLines(List<LineDiff> lines) {
        List<TextDiffEngine.DiffLine> out = new ArrayList<>(lines == null ? 0 : lines.size());
        if (lines == null) return out;
        for (LineDiff line : lines) {
            if (line == null) continue;
            out.add(new TextDiffEngine.DiffLine(line.tag, line.oldLine, line.newLine,
                    line.oldNumber, line.newNumber));
        }
        return out;
    }

    private String annotate(String decoded, String label) {
        Context ctx = resolveContext();
        if (ctx != null) return ManifestPermissionCommenter.annotate(ctx, decoded, label);
        return ManifestPermissionCommenter.annotate(decoded, label, permission -> null);
    }

    private Context resolveContext() {
        if (appContext != null) return appContext;
        try {
            return (Context) ReAppBinds.invoke("appContext");
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static LoadedText loadedFromString(String text) throws Exception {
        ArrayList<String> lines = new ArrayList<>();
        if (text != null) {
            try (BufferedReader reader = new BufferedReader(new StringReader(text))) {
                appendLines(lines, reader);
            }
        }
        boolean endsWithNewline = text != null && (text.endsWith("\n") || text.endsWith("\r"));
        return new LoadedText(lines, endsWithNewline);
    }

    private static List<ResEntry> loadZipResources(ZipFile zf) {
        try {
            ZipEntry arsc = zf.getEntry("resources.arsc");
            if (arsc == null) return null;
            try (InputStream ris = zf.getInputStream(arsc)) {
                return new ResourceTableParser(ris).parse();
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private static boolean fileEndsWithNewline(File file) throws Exception {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long length = raf.length();
            if (length == 0) return false;
            raf.seek(length - 1);
            int last = raf.read();
            return last == '\n' || last == '\r';
        }
    }

    private static boolean entryEndsWithNewline(ZipFile zf, ZipEntry ze) throws Exception {
        long size = ze.getSize();
        try (InputStream in = zf.getInputStream(ze)) {
            if (size == 0) return false;
            if (size > 0) {
                long remaining = size - 1;
                while (remaining > 0) {
                    long skipped = in.skip(remaining);
                    if (skipped <= 0) break;
                    remaining -= skipped;
                }
                if (remaining == 0) return in.read() == '\n';
            }
            int last = -1;
            int b;
            while ((b = in.read()) != -1) last = b;
            return last == '\n' || last == '\r';
        }
    }

    private static void appendLines(ArrayList<String> out, BufferedReader reader) throws Exception {
        String line;
        while ((line = reader.readLine()) != null) {
            out.add(line);
        }
    }
}
