package io.github.abdurazaaqmohammed.domain.translation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import io.github.abdu.domain.translation.SavedDictionaryHelper;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import io.github.abdu.domain.reader.library.Quote;

public class SavedDictionaryHelperTest {

    @Test
    public void parseJsonHandlesObjectAndArrayFormatsAndSkipsEmpty() {
        String objJson = "{\n"
                + "  \"设置\": \"Settings\",\n"
                + "  \"空项\": \"\",\n"
                + "  \"保存\": \"Save\"\n"
                + "}";
        Map<String, String> parsedObj = SavedDictionaryHelper.parseJson(objJson);
        assertEquals(2, parsedObj.size());
        assertEquals("Settings", parsedObj.get("设置"));
        assertEquals("Save", parsedObj.get("保存"));
        assertFalse(parsedObj.containsKey("空项"));

        String arrJson = "[\n"
                + "  {\"id\":\"0x7f010001\",\"source\":\"取消\",\"target\":\"Cancel\"},\n"
                + "  {\"id\":\"0x7f010002\",\"source\":\"忽略\",\"target\":\"\"}\n"
                + "]";
        Map<String, String> parsedArr = SavedDictionaryHelper.parseJson(arrJson);
        assertEquals(1, parsedArr.size());
        assertEquals("Cancel", parsedArr.get("取消"));
    }

    @Test
    public void parseMtdHandlesEscapesAndEmptyBlocks() {
        String mtd = "{\n"
                + "\"Line \\\"1\\\"\\nTwo\"\n"
                + "\"Translated \\\"1\\\"\\nTwo\"\n"
                + "}\n"
                + "{\n"
                + "\"Untranslated\"\n"
                + "\"\"\n"
                + "}\n";
        Map<String, String> parsed = SavedDictionaryHelper.parseMtd(mtd);
        assertEquals(1, parsed.size());
        assertEquals("Translated \"1\"\nTwo", parsed.get("Line \"1\"\nTwo"));
    }

    @Test
    public void loadDictionariesSupportsSingleAndMergedWithLanguagePriority() throws Exception {
        File dir = Files.createTempDirectory("saved-dict-test-").toFile();
        try {
            writeUtf8(new File(dir, "base_ru.json"), "{\"Hello\":\"Привет\",\"OnlyRu\":\"Только\"}");
            writeUtf8(new File(dir, "app_en.json"), "{\"Hello\":\"Hi\",\"Save\":\"Save\"}");
            writeUtf8(new File(dir, "extra.mtd"), "{\n\"Exit\"\n\"Quit\"\n}\n");
            writeUtf8(new File(dir, "notes.txt"), "ignored");

            List<File> list = SavedDictionaryHelper.listAllDictionaries(dir);
            assertEquals(3, list.size());

            List<File> prioritized = SavedDictionaryHelper.listAllDictionariesPrioritized(dir, "base");
            assertEquals(3, prioritized.size());
            assertEquals("base_ru.json", prioritized.get(0).getName());

            File roundTripMtd = new File(dir, "generated_test.mtd");
            Map<String, String> sampleOut = new java.util.LinkedHashMap<>();
            sampleOut.put("Line1\nLine2", "سطر1\nسطر2");
            sampleOut.put("\"Quote\"", "\"اقتباس\"");
            SavedDictionaryHelper.writeMtdFile(roundTripMtd, sampleOut);
            Map<String, String> reloadedMtd = SavedDictionaryHelper.parseFile(roundTripMtd);
            assertEquals(sampleOut, reloadedMtd);

            Map<String, String> single = SavedDictionaryHelper.loadDictionaries(dir, "extra.mtd", "en");
            assertEquals(1, single.size());
            assertEquals("Quit", single.get("Exit"));

            Map<String, String> mergedEn = SavedDictionaryHelper.loadDictionaries(
                    dir, SavedDictionaryHelper.ALL_DICTIONARIES, "en");
            assertEquals("Hi", mergedEn.get("Hello"));
            assertEquals("Только", mergedEn.get("OnlyRu"));
            assertEquals("Quit", mergedEn.get("Exit"));
            assertEquals("Save", mergedEn.get("Save"));
        } finally {
            File[] children = dir.listFiles();
            if (children != null) {
                for (File child : children) child.delete();
            }
            dir.delete();
        }
    }

    @Test
    public void matchTargetsReturnsOnlyMatchedNonEmptyEntries() {
        Map<String, String> dict = SavedDictionaryHelper.parseJson(
                "{\"Apple\":\"تفاحة\",\"\": \"x\"}");
        Map<String, String> matched = SavedDictionaryHelper.matchTargets(
                dict, Arrays.asList("Apple", "Orange"));
        assertEquals(1, matched.size());
        assertEquals("تفاحة", matched.get("Apple"));
        assertFalse(matched.containsKey("Orange"));
    }

    @Test
    public void loadDictionariesPrioritizesRegionalLanguageTagAndParseMtdRecoversStrayBrace() throws Exception {
        String corruptedThenValid = "{ malformed unquoted brace\n"
                + "{\n\"NextKey\"\n\"NextVal\"\n}\n";
        Map<String, String> parsed = SavedDictionaryHelper.parseMtd(corruptedThenValid);
        assertEquals("NextVal", parsed.get("NextKey"));

        File dir = Files.createTempDirectory("saved-dict-region-").toFile();
        try {
            writeUtf8(new File(dir, "app_en.json"), "{\"Save\":\"SaveEn\"}");
            writeUtf8(new File(dir, "app_ar-rSA.mtd"), "{\n\"Save\"\n\"حفظ السعودية\"\n}\n");
            Map<String, String> mergedAr = SavedDictionaryHelper.loadDictionaries(
                    dir, SavedDictionaryHelper.ALL_DICTIONARIES, "ar");
            assertEquals("حفظ السعودية", mergedAr.get("Save"));
        } finally {
            File[] children = dir.listFiles();
            if (children != null) {
                for (File child : children) child.delete();
            }
            dir.delete();
        }
    }

    private static void writeUtf8(File file, String content) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }
}
