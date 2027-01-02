package io.github.abdurazaaqmohammed.domain.editor.text;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.editor.text.TranslationEntriesCodec;
import io.github.abdu.domain.editor.text.TranslationEntriesMatcher;

/** Round-trip and matching tests for {@link TranslationEntriesCodec} and {@link TranslationEntriesMatcher}. */
public class TranslationEntriesCodecTest {

    @Test(timeout = 1000)
    public void malformedJsonClosingDelimiterTerminates() {
        assertTrue(TranslationEntriesCodec.decodeJson("[}").isEmpty());
        assertTrue(TranslationEntriesCodec.decodeJson("[,,}}").isEmpty());
    }

    @Test
    public void explicitEmptyTranslationIsNotUntranslated() {
        List<TranslationEntriesCodec.Entry> entries = Arrays.asList(
                new TranslationEntriesCodec.Entry("1", "Clear", "", "modified"),
                new TranslationEntriesCodec.Entry("2", "Missing", "", "untranslated"));
        assertEquals("Clear", TranslationEntriesMatcher.filterForExport(entries, false, false).get(0).source);
        assertEquals("Missing", TranslationEntriesMatcher.filterForExport(entries, true, true).get(0).source);
    }

    @Test
    public void fillEmptyUsesLatestValuesAtMatchingTime() {
        Map<String, String> current = new HashMap<>();
        current.put("Hello", "New edit");
        TranslationEntriesMatcher.ImportResult result = TranslationEntriesMatcher.matchEntriesWithStats(
                Collections.singletonList("Hello"), current,
                Collections.singletonList(new TranslationEntriesCodec.Entry("1", "Hello", "Imported", "translated")),
                new TranslationEntriesMatcher.ImportOptions(false, true));
        assertTrue(result.updates.isEmpty());
        assertEquals(1, result.skippedCount);
    }

    private static List<TranslationEntriesCodec.Entry> sampleEntries() {
        return Arrays.asList(
                new TranslationEntriesCodec.Entry("1", "Hello, \"world\"\nLine 2", "مرحبا، \"العالم\"\nسطر 2",
                        TranslationEntriesCodec.STATUS_MODIFIED),
                new TranslationEntriesCodec.Entry("2", "Save\\Exit\tNow", "",
                        TranslationEntriesCodec.STATUS_UNTRANSLATED),
                new TranslationEntriesCodec.Entry("3", "Settings [v2]", "الإعدادات [v2]",
                        TranslationEntriesCodec.STATUS_TRANSLATED)
        );
    }

    @Test
    public void jsonArrayRoundTripPreservesAllFields() {
        String encoded = TranslationEntriesCodec.encodeJson(sampleEntries());
        List<TranslationEntriesCodec.Entry> decoded = TranslationEntriesCodec.decodeJson(encoded);
        assertEquals(3, decoded.size());
        assertEquals("1", decoded.get(0).key);
        assertEquals("Hello, \"world\"\nLine 2", decoded.get(0).source);
        assertEquals("مرحبا، \"العالم\"\nسطر 2", decoded.get(0).translation);
        assertEquals(TranslationEntriesCodec.STATUS_MODIFIED, decoded.get(0).status);
        assertEquals("", decoded.get(1).translation);
        assertEquals(TranslationEntriesCodec.STATUS_UNTRANSLATED, decoded.get(1).status);
        assertEquals("Settings [v2]", decoded.get(2).source);
    }

    @Test
    public void jsonFlatObjectImportsSourceToTranslation() {
        String json = "{\"Open\": \"فتح\", \"Close\": \"إغلاق\"}";
        List<TranslationEntriesCodec.Entry> decoded = TranslationEntriesCodec.decodeJson(json);
        assertEquals(2, decoded.size());
        assertEquals("Open", decoded.get(0).source);
        assertEquals("فتح", decoded.get(0).translation);
        assertEquals(TranslationEntriesCodec.Format.JSON,
                TranslationEntriesCodec.detectFormat("dict.dat", json));
    }

    @Test
    public void csvRoundTripHandlesBomCommasQuotesAndNewlines() {
        String encoded = TranslationEntriesCodec.encodeCsv(sampleEntries());
        assertTrue(encoded.startsWith("\uFEFFkey,source,translation,status\n"));
        List<TranslationEntriesCodec.Entry> decoded = TranslationEntriesCodec.decodeCsv(
                encoded.replace("\n", "\r\n"));
        assertEquals(3, decoded.size());
        assertEquals("Hello, \"world\"\nLine 2", decoded.get(0).source);
        assertEquals("مرحبا، \"العالم\"\nسطر 2", decoded.get(0).translation);
        assertEquals("", decoded.get(1).translation);
        assertEquals(TranslationEntriesCodec.STATUS_TRANSLATED, decoded.get(2).status);
    }

    @Test
    public void txtRoundTripHandlesMultilineEscapesAndBrackets() {
        String encoded = TranslationEntriesCodec.encodeTxt(sampleEntries());
        List<TranslationEntriesCodec.Entry> decoded = TranslationEntriesCodec.decodeTxt(encoded);
        assertEquals(3, decoded.size());
        assertEquals("Hello, \"world\"\nLine 2", decoded.get(0).source);
        assertEquals("مرحبا، \"العالم\"\nسطر 2", decoded.get(0).translation);
        assertEquals("Save\\Exit\tNow", decoded.get(1).source);
        assertEquals("", decoded.get(1).translation);
        assertEquals("Settings [v2]", decoded.get(2).source);
        assertEquals(TranslationEntriesCodec.Format.TXT,
                TranslationEntriesCodec.detectFormat(null, encoded));
    }

    @Test
    public void detectFormatDistinguishesMtdFromJson() {
        String mtd = "{\n\"Hello\"\n\"مرحبا\"\n}\n";
        assertEquals(TranslationEntriesCodec.Format.MTD,
                TranslationEntriesCodec.detectFormat("sample.unknown", mtd));
        assertEquals(TranslationEntriesCodec.Format.MTD,
                TranslationEntriesCodec.detectFormat("pack.mtd", ""));
        assertEquals(TranslationEntriesCodec.Format.CSV,
                TranslationEntriesCodec.detectFormat("pack.csv", ""));
    }

    @Test
    public void matchEntriesPrefersVerifiedKeyAndFallsBackToSource() {
        List<String> originals = Arrays.asList("First", "Second", "Third");
        Map<String, String> existing = new HashMap<>();
        existing.put("First", "أول");
        existing.put("Second", "");
        existing.put("Third", "");
        List<TranslationEntriesCodec.Entry> imported = Arrays.asList(
                new TranslationEntriesCodec.Entry("1", "First", "أول", "translated"),
                new TranslationEntriesCodec.Entry("2", "Second", "", "untranslated"),
                new TranslationEntriesCodec.Entry("2", "Third", "ثالث", "translated"),
                new TranslationEntriesCodec.Entry("2", "", "ثاني", "translated"),
                new TranslationEntriesCodec.Entry("99", "Missing", "مفقود", "translated")
        );
        Map<String, String> matched = TranslationEntriesMatcher.matchEntries(originals, existing, imported);
        assertEquals(2, matched.size());
        assertEquals("ثالث", matched.get("Third"));
        assertEquals("ثاني", matched.get("Second"));
        assertTrue(TranslationEntriesMatcher.matchEntries(originals, existing, Collections.emptyList()).isEmpty());
    }

    @Test
    public void filterForExportRespectsUntranslatedFlags() {
        List<TranslationEntriesCodec.Entry> all = sampleEntries();
        assertEquals(3, TranslationEntriesMatcher.filterForExport(all, true, false).size());
        assertEquals(2, TranslationEntriesMatcher.filterForExport(all, false, false).size());
        List<TranslationEntriesCodec.Entry> onlyEmpty =
                TranslationEntriesMatcher.filterForExport(all, false, true);
        assertEquals(1, onlyEmpty.size());
        assertEquals("2", onlyEmpty.get(0).key);
    }

    @Test
    public void matchEntriesWithStatsRespectsFillEmptyAndOverwriteOptions() {
        List<String> originals = Arrays.asList("First", "Second", "Third");
        Map<String, String> existing = new HashMap<>();
        existing.put("First", "قديم");
        existing.put("Second", "");
        existing.put("Third", "ثابت");
        List<TranslationEntriesCodec.Entry> imported = Arrays.asList(
                new TranslationEntriesCodec.Entry("1", "First", "جديد", "translated"),
                new TranslationEntriesCodec.Entry("2", "Second", "ثاني", "translated"),
                new TranslationEntriesCodec.Entry("3", "Third", "", "untranslated"),
                new TranslationEntriesCodec.Entry("4", "Missing", "مفقود", "translated")
        );

        TranslationEntriesMatcher.ImportResult fillOnly = TranslationEntriesMatcher.matchEntriesWithStats(
                originals, existing, imported, new TranslationEntriesMatcher.ImportOptions(false, true));
        assertEquals(2, fillOnly.matchedCount);
        assertEquals(1, fillOnly.updatedCount);
        assertEquals(3, fillOnly.skippedCount);
        assertEquals("ثاني", fillOnly.updates.get("Second"));

        TranslationEntriesMatcher.ImportResult overwriteAndAllowEmpty =
                TranslationEntriesMatcher.matchEntriesWithStats(
                        originals, existing, imported, new TranslationEntriesMatcher.ImportOptions(true, false));
        assertEquals(3, overwriteAndAllowEmpty.matchedCount);
        assertEquals(3, overwriteAndAllowEmpty.updatedCount);
        assertEquals(1, overwriteAndAllowEmpty.skippedCount);
        assertEquals("جديد", overwriteAndAllowEmpty.updates.get("First"));
        assertEquals("", overwriteAndAllowEmpty.updates.get("Third"));
    }

    @Test
    public void resolveExportPathHandlesFoldersQuotesRelativeAndExtensions() {
        String dir = "/storage/emulated/0/MP/dictionaries";
        assertEquals(dir + "/app_ar.mtd",
                TranslationEntriesMatcher.resolveExportPath("", dir, "app_ar",
                        TranslationEntriesCodec.Format.MTD, false));
        assertEquals("/storage/emulated/0/MT/app_ar.json",
                TranslationEntriesMatcher.resolveExportPath("  \"/storage/emulated/0/MT/\"  ", dir, "app_ar",
                        TranslationEntriesCodec.Format.JSON, false));
        assertEquals("/storage/emulated/0/MT/app_ar.csv",
                TranslationEntriesMatcher.resolveExportPath("/storage/emulated/0/MT", dir, "app_ar",
                        TranslationEntriesCodec.Format.CSV, true));
        assertEquals("/storage/emulated/0/MT/out.txt",
                TranslationEntriesMatcher.resolveExportPath("/storage/emulated/0/MT/out.mtd", dir, "app_ar",
                        TranslationEntriesCodec.Format.TXT, false));
        assertEquals("/storage/emulated/0/MT/app.v2.json",
                TranslationEntriesMatcher.resolveExportPath("/storage/emulated/0/MT/app.v2", dir, "app_ar",
                        TranslationEntriesCodec.Format.JSON, false));
        assertEquals(dir + "/custom.mtd",
                TranslationEntriesMatcher.resolveExportPath("custom", dir, "app_ar",
                        TranslationEntriesCodec.Format.MTD, false));
    }
}
