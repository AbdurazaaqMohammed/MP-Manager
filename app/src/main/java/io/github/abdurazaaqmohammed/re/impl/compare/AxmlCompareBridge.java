package io.github.abdurazaaqmohammed.re.impl.compare;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;

import com.apk.axml.ResourceTableParser;
import com.apk.axml.aXMLDecoder;
import com.apk.axml.serializableItems.ResEntry;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlArchiveResult;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlComparePort;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlDecodedTexts;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlDiffResult;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlDocumentDiff;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlElementChange;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlFileChange;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlSourceSession;
import io.github.abdurazaaqmohammed.domain.compare.core.FilePair;
import io.github.abdurazaaqmohammed.re.diff.AxmlArchiveDiff;
import io.github.abdurazaaqmohammed.re.diff.AxmlDiffEngine;
import io.github.abdurazaaqmohammed.re.diff.AxmlTextSource;
import io.github.abdurazaaqmohammed.re.diff.AxmlTextSources;

/** Bridge from {@link AxmlComparePort} to the AXML diff and decode engines. */
public class AxmlCompareBridge implements AxmlComparePort {

    private static final int MAX_TEXT_DOCUMENT_BYTES = 32 * 1024 * 1024;

    public AxmlCompareBridge() {
    }

    public AxmlCompareBridge(Context context) {
    }

    @Override
    public AxmlArchiveResult compareArchives(File leftArchive, File rightArchive) throws IOException {
        try (ZipFile left = new ZipFile(leftArchive);
             ZipFile right = new ZipFile(rightArchive)) {
            return toDomainArchive(AxmlArchiveDiff.compare(left, right));
        }
    }

    @Override
    public AxmlArchiveResult refineArchive(AxmlArchiveResult base, Set<String> textIdentical) {
        if (base == null) return null;
        if (base.sourceHandle() instanceof AxmlArchiveDiff.Result) {
            AxmlArchiveDiff.Result refined = AxmlArchiveDiff.refine(
                    (AxmlArchiveDiff.Result) base.sourceHandle(), textIdentical);
            return toDomainArchive(refined);
        }
        if (textIdentical == null || textIdentical.isEmpty()) return base;
        List<AxmlFileChange> files = new ArrayList<>(base.files.size());
        int modified = 0;
        for (AxmlFileChange change : base.files) {
            if (change.kind == AxmlFileChange.Kind.MODIFIED && textIdentical.contains(change.path)) {
                continue;
            }
            files.add(change);
            if (change.kind == AxmlFileChange.Kind.MODIFIED) modified++;
        }
        int moved = base.modified - modified;
        return new AxmlArchiveResult(files, base.added, base.removed, modified,
                base.unchanged + moved);
    }

    @Override
    public String archiveReport(AxmlArchiveResult result, String name1, String name2) {
        if (result == null) return "";
        if (result.sourceHandle() instanceof AxmlArchiveDiff.Result) {
            return AxmlArchiveDiff.report(
                    (AxmlArchiveDiff.Result) result.sourceHandle(), name1, name2);
        }
        StringBuilder out = new StringBuilder();
        out.append("AXML Diff\n");
        out.append(name1 == null ? "" : name1).append(" -> ")
                .append(name2 == null ? "" : name2).append('\n');
        out.append("Modified: ").append(result.modified)
                .append("   Added: ").append(result.added)
                .append("   Removed: ").append(result.removed).append('\n');
        for (AxmlFileChange change : result.files) {
            out.append(change.kind == AxmlFileChange.Kind.ADDED ? "+ "
                    : change.kind == AxmlFileChange.Kind.REMOVED ? "- " : "~ ").append(change.path);
            if (change.kind == AxmlFileChange.Kind.MODIFIED) {
                out.append("  (").append(change.oldSize).append(" -> ")
                        .append(change.newSize).append(" bytes)");
            }
            out.append('\n');
        }
        return out.toString();
    }

    @Override
    public void warmUpSources() {
        AxmlTextSources.warmUp();
    }

    @Override
    public AxmlSourceSession openSource(File apk) throws IOException {
        return new SourceHandle(AxmlTextSources.open(apk));
    }

    @Override
    public Set<String> verifyModifiedEntries(AxmlSourceSession left, AxmlSourceSession right,
                                             List<AxmlFileChange> changes,
                                             BooleanSupplier cancelled) {
        return verifyModifiedEntries(left, right, changes, cancelled, null);
    }

    @Override
    public Set<String> verifyModifiedEntries(AxmlSourceSession left, AxmlSourceSession right,
                                             List<AxmlFileChange> changes,
                                             BooleanSupplier cancelled,
                                             java.util.function.IntConsumer progress) {
        long started = SystemClock.elapsedRealtime();
        Set<String> equal = new LinkedHashSet<>();
        int processed = 0;
        if (left == null || right == null || changes == null) return equal;
        for (AxmlFileChange change : changes) {
            if (cancelled != null && cancelled.getAsBoolean()) break;
            if (change == null || change.kind != AxmlFileChange.Kind.MODIFIED) continue;
            try {
                long leftCrc = left.entryCrc(change.path);
                long rightCrc = right.entryCrc(change.path);
                if (leftCrc >= 0 && leftCrc == rightCrc && change.oldSize == change.newSize) {
                    equal.add(change.path);
                } else {
                    String leftXml = left.read(change.path);
                    if (cancelled != null && cancelled.getAsBoolean()) break;
                    String rightXml = right.read(change.path);
                    if (leftXml != null && leftXml.equals(rightXml)) equal.add(change.path);
                }
            } catch (OutOfMemoryError oom) {
                Log.w("AxmlDiffPerf", "stopping verification after OOM at " + change.path, oom);
                break;
            } catch (Throwable ignored) {
                // Decode failure keeps the entry listed; it can still be opened.
            }
            processed++;
            if (progress != null && (processed % 20 == 0 || processed == changes.size())) {
                progress.accept(processed);
            }
        }
        Log.d("AxmlDiffPerf", "verified " + processed + " files in "
                + (SystemClock.elapsedRealtime() - started) + "ms text-identical="
                + equal.size() + " source=" + (left.isArscLib() ? "ARSCLib" : "legacy"));
        return equal;
    }

    @Override
    public AxmlDecodedTexts decodeEntry(AxmlSourceSession left, AxmlSourceSession right,
                                        AxmlFileChange change) throws Exception {
        if (change == null) return new AxmlDecodedTexts("", "");
        long started = SystemClock.elapsedRealtime();
        String leftText = change.kind == AxmlFileChange.Kind.ADDED
                ? "" : left.read(change.path);
        String rightText = change.kind == AxmlFileChange.Kind.REMOVED
                ? "" : right.read(change.path);
        Log.d("AxmlDiffPerf", "decoded " + change.path + " in "
                + (SystemClock.elapsedRealtime() - started) + "ms");
        return new AxmlDecodedTexts(leftText, rightText);
    }

    @Override
    public FilePair decodeEntryToTempFiles(File appCacheDir, AxmlSourceSession left,
                                           AxmlSourceSession right, AxmlFileChange change,
                                           String name1, String name2) throws Exception {
        AxmlDecodedTexts texts = decodeEntry(left, right, change);
        String suffix = change == null ? "" : flatten(change.path);
        return writeTempPair(appCacheDir, name1, name2, suffix, texts.leftText, texts.rightText);
    }

    @Override
    public FilePair writeTempPair(File appCacheDir, String name1, String name2, String suffix,
                                  String leftXml, String rightXml) throws IOException {
        String leftPrefix = safePrefix(name1);
        String rightPrefix = safePrefix(name2);
        if (leftPrefix.equals(rightPrefix)) {
            leftPrefix = "1_" + leftPrefix;
            rightPrefix = "2_" + rightPrefix;
        }
        String tail = suffix == null ? "" : suffix;
        File leftFile = writeTempDocument(appCacheDir, leftPrefix + tail, leftXml);
        File rightFile = writeTempDocument(appCacheDir, rightPrefix + tail, rightXml);
        return new FilePair(leftFile, rightFile);
    }

    @Override
    public String loadDocument(String path, boolean isZipEntry, String zipPath) throws Exception {
        if (path == null) throw new IllegalArgumentException("Missing document path");
        if (isZipEntry) {
            if (isArchive(path)) {
                throw new IOException("Nested archive cannot be compared as an XML document: " + path);
            }
            return readFromZip(new File(zipPath), path);
        }
        File file = new File(path);
        String lower = file.getName().toLowerCase(Locale.ROOT);
        if (lower.endsWith(".apk") || lower.endsWith(".zip") || lower.endsWith(".jar")) {
            return readFromZip(file, "AndroidManifest.xml");
        }
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            return decodeStream(in, null, file.getName());
        }
    }

    @Override
    public AxmlDiffResult diffXml(String xml1, String xml2) throws Exception {
        return toDomainDiff(AxmlDiffEngine.diff(xml1, xml2));
    }

    @Override
    public AxmlDocumentDiff compareDocuments(String path1, boolean isZip1, String zip1Path,
                                             String path2, boolean isZip2, String zip2Path) throws Exception {
        String xml1 = loadDocument(path1, isZip1, zip1Path);
        String xml2 = loadDocument(path2, isZip2, zip2Path);
        return new AxmlDocumentDiff(xml1, xml2, diffXml(xml1, xml2));
    }

    @Override
    public String diffReport(AxmlDiffResult result, String name1, String name2) {
        if (result == null) return "";
        if (result.sourceHandle() instanceof AxmlDiffEngine.Result) {
            return AxmlDiffEngine.report(
                    (AxmlDiffEngine.Result) result.sourceHandle(), name1, name2);
        }
        StringBuilder out = new StringBuilder();
        out.append("AXML Diff\n");
        out.append(name1 == null ? "" : name1).append(" -> ")
                .append(name2 == null ? "" : name2).append('\n');
        out.append("Added: ").append(result.added)
                .append("  Removed: ").append(result.removed)
                .append("  Modified: ").append(result.modified).append('\n');
        for (AxmlElementChange change : result.changes) {
            out.append(change.kind == AxmlElementChange.Kind.ADDED ? "[+] "
                    : change.kind == AxmlElementChange.Kind.REMOVED ? "[-] " : "[~] ");
            out.append(change.path);
            if (!change.detail.isEmpty()) {
                out.append('\n').append("    ").append(change.detail.replace("\n", "\n    "));
            }
            out.append('\n');
        }
        if (result.changes.isEmpty()) {
            out.append("No differences found.\n");
        }
        return out.toString();
    }

    @Override
    public boolean isCandidate(String name) {
        return AxmlArchiveDiff.isCandidate(name);
    }

    @Override
    public boolean isArchive(String path) {
        if (path == null) return false;
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.endsWith(".apk") || lower.endsWith(".zip") || lower.endsWith(".jar");
    }

    @Override
    public boolean shouldUseFileList(String mode, boolean isZip1, boolean isZip2,
                                     String file1, String file2) {
        if ("structure".equals(mode)) return false;
        if (isZip1 || isZip2) return false;
        return isArchive(file1) && isArchive(file2);
    }

    private static AxmlArchiveResult toDomainArchive(AxmlArchiveDiff.Result result) {
        List<AxmlFileChange> files = new ArrayList<>(result.files.size());
        for (AxmlArchiveDiff.FileChange change : result.files) {
            AxmlFileChange.Kind kind = change.kind == AxmlArchiveDiff.Kind.ADDED
                    ? AxmlFileChange.Kind.ADDED
                    : change.kind == AxmlArchiveDiff.Kind.REMOVED
                    ? AxmlFileChange.Kind.REMOVED : AxmlFileChange.Kind.MODIFIED;
            files.add(new AxmlFileChange(change.path, kind, change.oldSize, change.newSize));
        }
        return new AxmlArchiveResult(files, result.added, result.removed,
                result.modified, result.unchanged, result);
    }

    private static AxmlDiffResult toDomainDiff(AxmlDiffEngine.Result result) {
        List<AxmlElementChange> changes = new ArrayList<>(result.changes.size());
        for (AxmlDiffEngine.Change change : result.changes) {
            AxmlElementChange.Kind kind = change.kind == AxmlDiffEngine.Kind.ADDED
                    ? AxmlElementChange.Kind.ADDED
                    : change.kind == AxmlDiffEngine.Kind.REMOVED
                    ? AxmlElementChange.Kind.REMOVED : AxmlElementChange.Kind.MODIFIED;
            changes.add(new AxmlElementChange(kind, change.path, change.detail, change.order));
        }
        return new AxmlDiffResult(changes, result.added, result.removed, result.modified, result);
    }

    private String readFromZip(File zipFile, String entryName) throws Exception {
        try (ZipFile zf = new ZipFile(zipFile)) {
            ZipEntry entry = zf.getEntry(entryName);
            if (entry == null && "AndroidManifest.xml".equals(entryName)) {
                entry = findManifestEntry(zf);
            }
            if (entry == null) {
                throw new IOException("AndroidManifest.xml not found in " + zipFile.getName());
            }
            List<ResEntry> resources = new ArrayList<>();
            ZipEntry table = zf.getEntry("resources.arsc");
            if (table != null) {
                try (InputStream ris = zf.getInputStream(table)) {
                    long r0 = SystemClock.elapsedRealtime();
                    resources = new ResourceTableParser(ris, true).parse();
                    Log.d("AxmlDiffPerf", "arsc " + table.getSize() + "B in "
                            + (SystemClock.elapsedRealtime() - r0) + "ms entries="
                            + resources.size());
                } catch (Exception ignored) {
                    resources = new ArrayList<>();
                }
            }
            try (InputStream is = zf.getInputStream(entry)) {
                return decodeStream(is, resources, entry.getName());
            }
        }
    }

    private static ZipEntry findManifestEntry(ZipFile zf) {
        Enumeration<? extends ZipEntry> entries = zf.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String name = entry.getName();
            if ("AndroidManifest.xml".equals(name) || name.endsWith("/AndroidManifest.xml")) {
                return entry;
            }
        }
        return null;
    }

    private static String decodeStream(InputStream in, List<ResEntry> resources, String label)
            throws Exception {
        BufferedInputStream buffered = in instanceof BufferedInputStream
                ? (BufferedInputStream) in : new BufferedInputStream(in);
        buffered.mark(8);
        byte[] header = new byte[4];
        int read = buffered.read(header);
        buffered.reset();
        if (read >= 4 && isBinaryXml(header)) {
            aXMLDecoder decoder = resources == null
                    ? new aXMLDecoder(buffered)
                    : new aXMLDecoder(buffered, resources);
            return decoder.decodeAsString();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = buffered.read(buffer)) != -1) {
            if (out.size() + count > MAX_TEXT_DOCUMENT_BYTES) {
                throw new IOException(label + " exceeds the maximum comparable document size");
            }
            out.write(buffer, 0, count);
        }
        String text = new String(out.toByteArray(), StandardCharsets.UTF_8);
        String trimmed = text.trim();
        if (!trimmed.startsWith("<")) {
            throw new IOException(label + " is not binary XML and does not contain XML text");
        }
        return text;
    }

    private static boolean isBinaryXml(byte[] header) {
        return header.length >= 4
                && (header[0] & 0xFF) == 0x03
                && (header[1] & 0xFF) == 0x00
                && (header[2] & 0xFF) == 0x08
                && (header[3] & 0xFF) == 0x00;
    }

    private static String flatten(String path) {
        return path.replace('/', '_').replace('\\', '_');
    }

    private static String safePrefix(String name) {
        String base = displayName(name);
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        StringBuilder out = new StringBuilder(base.length());
        for (int i = 0; i < base.length(); i++) {
            char c = base.charAt(i);
            out.append(Character.isLetterOrDigit(c) || c == '-' || c == '_' ? c : '_');
        }
        return out.length() == 0 ? "xml" : out.toString();
    }

    private static String displayName(String path) {
        if (path == null || path.isEmpty()) return "";
        int slash = path.lastIndexOf('/');
        if (slash >= 0 && slash + 1 < path.length()) return path.substring(slash + 1);
        return path;
    }

    private static File writeTempDocument(File appCacheDir, String name, String xml) throws IOException {
        File base = appCacheDir != null ? appCacheDir : new File(".");
        File dir = new File(base, "axml_diff");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Cannot create cache directory");
        File out = new File(dir, name);
        try (FileOutputStream fos = new FileOutputStream(out)) {
            fos.write((xml == null ? "" : xml).getBytes(StandardCharsets.UTF_8));
        }
        return out;
    }

    private static final class SourceHandle implements AxmlSourceSession {
        private final AxmlTextSource delegate;

        SourceHandle(AxmlTextSource delegate) {
            this.delegate = delegate;
        }

        @Override
        public String read(String entryName) throws Exception {
            return delegate.read(entryName);
        }

        @Override
        public boolean isArscLib() {
            return delegate.isArscLib();
        }

        @Override
        public long entryCrc(String entryName) {
            return delegate.entryCrc(entryName);
        }

        @Override
        public void close() throws IOException {
            delegate.close();
        }
    }
}
