package io.github.abdurazaaqmohammed.domain.compare.axml;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.domain.compare.core.FilePair;

/** AXML comparison port: archive entry listing, text verification, decoding, and XML diffs. */
public interface AxmlComparePort {

    AxmlArchiveResult compareArchives(File leftArchive, File rightArchive) throws IOException;

    AxmlArchiveResult refineArchive(AxmlArchiveResult base, Set<String> textIdentical);

    String archiveReport(AxmlArchiveResult result, String name1, String name2);

    void warmUpSources();

    AxmlSourceSession openSource(File apk) throws IOException;

    /** Decodes MODIFIED entries on both open sources and returns text-identical paths. */
    Set<String> verifyModifiedEntries(AxmlSourceSession left, AxmlSourceSession right,
                                      List<AxmlFileChange> changes,
                                      BooleanSupplier cancelled);

    default Set<String> verifyModifiedEntries(AxmlSourceSession left, AxmlSourceSession right,
                                              List<AxmlFileChange> changes,
                                              BooleanSupplier cancelled,
                                              java.util.function.IntConsumer progress) {
        return verifyModifiedEntries(left, right, changes, cancelled);
    }

    AxmlDecodedTexts decodeEntry(AxmlSourceSession left, AxmlSourceSession right,
                                 AxmlFileChange change) throws Exception;

    /** Decodes one entry on both sides and writes a cache pair for the text comparator. */
    FilePair decodeEntryToTempFiles(File appCacheDir, AxmlSourceSession left,
                                    AxmlSourceSession right, AxmlFileChange change,
                                    String name1, String name2) throws Exception;

    FilePair writeTempPair(File appCacheDir, String name1, String name2, String suffix,
                           String leftXml, String rightXml) throws IOException;

    String loadDocument(String path, boolean isZipEntry, String zipPath) throws Exception;

    AxmlDiffResult diffXml(String xml1, String xml2) throws Exception;

    AxmlDocumentDiff compareDocuments(String path1, boolean isZip1, String zip1Path,
                                      String path2, boolean isZip2, String zip2Path) throws Exception;

    String diffReport(AxmlDiffResult result, String name1, String name2);

    boolean isCandidate(String name);

    boolean isArchive(String path);

    boolean shouldUseFileList(String mode, boolean isZip1, boolean isZip2,
                              String file1, String file2);
}
