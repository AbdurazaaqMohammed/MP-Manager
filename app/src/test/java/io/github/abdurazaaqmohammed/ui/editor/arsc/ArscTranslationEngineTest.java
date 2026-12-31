package io.github.abdurazaaqmohammed.ui.editor.arsc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.value.Entry;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.re.apk.ArscData;
import io.github.abdurazaaqmohammed.re.translation.ArscTranslationEngine.ConfigEntry;
import io.github.abdurazaaqmohammed.re.translation.ArscTranslationEngine.ConfigStrings;
import io.github.abdurazaaqmohammed.domain.translation.SavedDictionaryHelper;
import io.github.abdurazaaqmohammed.re.translation.ArscTranslationEngine;

/**
 * JVM tests for {@link ArscTranslationEngine} against real REAndroid {@link TableBlock} structures.
 */
public class ArscTranslationEngineTest {

    private static TableBlock buildSampleTable() {
        TableBlock table = new TableBlock();
        PackageBlock pkg = table.newPackage(0x7F, "com.example.demo");

        pkg.getOrCreate("", "string", "app_name").setValueAsString("Settings");
        pkg.getOrCreate("", "string", "save_btn").setValueAsString("Save");
        pkg.getOrCreate("", "string", "cancel_btn").setValueAsString("Cancel");

        pkg.getOrCreate("-zh-rCN", "string", "app_name").setValueAsString("设置");
        pkg.getOrCreate("-zh-rCN", "string", "save_btn").setValueAsString("保存");

        pkg.getOrCreate("-ar", "string", "app_name").setValueAsString("الإعدادات");
        return table;
    }

    @Test
    public void listConfigsOrdersDefaultFirstThenSorted() {
        TableBlock table = buildSampleTable();
        List<ConfigEntry> configs = ArscTranslationEngine.listStringConfigs(table);
        assertEquals(3, configs.size());
        assertEquals("[DEFAULT]", configs.get(0).displayLabel);
        assertEquals(3, configs.get(0).translatedCount);
        assertEquals("ar", configs.get(1).displayLabel);
        assertEquals(1, configs.get(1).translatedCount);
        assertEquals("zh-rCN", configs.get(2).displayLabel);
        assertEquals(2, configs.get(2).translatedCount);
    }

    @Test
    public void loadAndApplyTranslationsCreatesMissingLocaleEntriesAndSavesCleanly() throws Exception {
        TableBlock table = buildSampleTable();

        ConfigStrings defaultRows = ArscTranslationEngine.loadStringsForConfig(table, null, "");
        assertEquals(Arrays.asList("Settings", "Save", "Cancel"), defaultRows.sources);
        assertTrue(defaultRows.existingTranslations.isEmpty());

        ConfigStrings zhRows = ArscTranslationEngine.loadStringsForConfig(table, null, "-zh-rCN");
        assertEquals("设置", zhRows.existingTranslations.get("Settings"));
        assertEquals("保存", zhRows.existingTranslations.get("Save"));
        assertFalse(zhRows.existingTranslations.containsKey("Cancel"));

        Map<String, String> edits = new LinkedHashMap<>();
        edits.put("Cancel", "取消");
        int applied = ArscTranslationEngine.applyTranslations(table, null, "-zh-rCN", edits);
        assertEquals(1, applied);

        File dir = Files.createTempDirectory("arsc_tr_save_").toFile();
        try {
            File arscFile = new File(dir, "resources.arsc");
            ArscData data = new ArscData();
            data.table = table;
            data.arscFile = arscFile;
            data.save();

            TableBlock reloaded = TableBlock.load(new ByteArrayInputStream(Files.readAllBytes(arscFile.toPath())));
            TypeBlock zhBlock = reloaded.listPackages().iterator().next()
                    .getSpecTypePair("string").getTypeBlock("-zh-rCN");
            assertNotNull(zhBlock);
            Entry cancel = zhBlock.getEntry("cancel_btn");
            assertNotNull(cancel);
            assertEquals("取消", cancel.getValueAsString());
        } finally {
            File[] files = dir.listFiles();
            if (files != null) for (File f : files) f.delete();
            dir.delete();
        }
    }

    @Test
    public void generateDictionarySupportsDefaultAndBidirectionalPairs() throws Exception {
        TableBlock table = buildSampleTable();
        File dir = Files.createTempDirectory("arsc_gen_dict_").toFile();
        try {
            // [DEFAULT] + zh-rCN -> English to Chinese .mtd
            File mtdFile = ArscTranslationEngine.generateDictionaryFile(
                    table,
                    "com.example.demo",
                    "demo",
                    Arrays.asList("", "-zh-rCN"),
                    null,
                    dir,
                    ArscTranslationEngine.FORMAT_MTD);
            assertTrue(mtdFile.isFile());
            assertTrue(mtdFile.getName().endsWith(".mtd"));
            Map<String, String> mtdMap = SavedDictionaryHelper.parseFile(mtdFile);
            assertEquals("设置", mtdMap.get("Settings"));
            assertEquals("保存", mtdMap.get("Save"));

            // Reverse direction: zh-rCN -> ar in .json
            File jsonFile = ArscTranslationEngine.generateDictionaryFile(
                    table,
                    "com.example.demo",
                    "demo",
                    Arrays.asList("-zh-rCN", "-ar"),
                    "-zh-rCN",
                    dir,
                    ArscTranslationEngine.FORMAT_JSON);
            assertTrue(jsonFile.isFile());
            assertTrue(jsonFile.getName().endsWith(".json"));
            Map<String, String> jsonMap = SavedDictionaryHelper.parseFile(jsonFile);
            assertEquals("الإعدادات", jsonMap.get("设置"));

            // Single non-default config -> implicitly [DEFAULT] -> selected
            Map<String, String> singleMap = ArscTranslationEngine.buildDictionaryEntries(
                    table, null, Collections.singletonList("-ar"), null);
            assertEquals("الإعدادات", singleMap.get("Settings"));
        } finally {
            File[] files = dir.listFiles();
            if (files != null) for (File f : files) f.delete();
            dir.delete();
        }
    }

    @Test
    public void qualifierLanguageMappingCoversCommonPatterns() {
        assertEquals("en", ArscTranslationEngine.toTranslationLanguageCode(""));
        assertEquals("ar", ArscTranslationEngine.toTranslationLanguageCode("-ar-rSA"));
        assertEquals("zh-CN", ArscTranslationEngine.toTranslationLanguageCode("-zh-rCN"));
        assertEquals("zh-TW", ArscTranslationEngine.toTranslationLanguageCode("-zh-rTW"));
        assertEquals("es", ArscTranslationEngine.toTranslationLanguageCode("-b+es+419"));
    }

    @Test
    public void createNewConfigApplyTranslationsAndClearEntryRoundTripsCleanly() throws Exception {
        TableBlock table = buildSampleTable();
        ArscTranslationEngine.AddConfigResult created =
                ArscTranslationEngine.createConfig(table, "com.example.demo", "fr");
        assertTrue(created.success);
        assertFalse(created.alreadyExisted);
        assertEquals("fr", created.displayLabel);

        Map<String, String> frEdits = new LinkedHashMap<>();
        frEdits.put("Settings", "Paramètres");
        frEdits.put("Cancel", "Annuler");
        int appliedFr = ArscTranslationEngine.applyTranslations(table, "com.example.demo", "-fr", frEdits);
        assertEquals(2, appliedFr);

        // Clearing an existing non-default entry nulls that override cleanly
        Map<String, String> clearAr = new LinkedHashMap<>();
        clearAr.put("Settings", "");
        int cleared = ArscTranslationEngine.applyTranslations(table, "com.example.demo", "-ar", clearAr);
        assertEquals(1, cleared);

        File dir = Files.createTempDirectory("arsc_tr_newcfg_").toFile();
        try {
            File arscFile = new File(dir, "resources.arsc");
            ArscData data = new ArscData();
            data.table = table;
            data.arscFile = arscFile;
            data.save();

            TableBlock reloaded = TableBlock.load(new ByteArrayInputStream(Files.readAllBytes(arscFile.toPath())));
            PackageBlock pkg = reloaded.listPackages().iterator().next();
            TypeBlock frBlock = pkg.getSpecTypePair("string").getTypeBlock("-fr");
            assertNotNull(frBlock);
            Entry frAppName = frBlock.getEntry("app_name");
            assertNotNull(frAppName);
            assertEquals("app_name", frAppName.getName());
            assertEquals("Paramètres", frAppName.getValueAsString());
            Entry frCancel = frBlock.getEntry("cancel_btn");
            assertNotNull(frCancel);
            assertEquals("cancel_btn", frCancel.getName());
            assertEquals("Annuler", frCancel.getValueAsString());

            // Since -ar only contained "Settings", clearing it makes -ar empty so REAndroid removes it on save
            TypeBlock arBlock = pkg.getSpecTypePair("string").getTypeBlock("-ar");
            if (arBlock != null) {
                Entry clearedEntry = arBlock.getEntry("app_name");
                assertTrue(clearedEntry == null || clearedEntry.isNull());
            }
        } finally {
            File[] files = dir.listFiles();
            if (files != null) for (File f : files) f.delete();
            dir.delete();
        }
    }

    @Test
    public void obfuscatedDuplicateResourceNamesWorkWithoutCollision() {
        TableBlock table = new TableBlock();
        PackageBlock pkg = table.newPackage(0x7F, "com.example.obf");
        Entry e1 = pkg.getOrCreate("", "string", "a");
        e1.setValueAsString("First string");
        TypeBlock defBlock = pkg.getSpecTypePair("string").getTypeBlock("");
        int secondId = e1.getId() + 1;
        Entry e2 = defBlock.getOrCreateEntry(secondId);
        e2.setValueAsString("Second string");
        e2.setSpecReference(e1.getSpecReference()); // exact duplicate name "a"

        ConfigStrings loaded = ArscTranslationEngine.loadStringsForConfig(table, "com.example.obf", "");
        assertEquals(Arrays.asList("First string", "Second string"), loaded.sources);

        Map<String, String> edits = new LinkedHashMap<>();
        edits.put("First string", "الأول");
        edits.put("Second string", "الثاني");
        int applied = ArscTranslationEngine.applyTranslations(table, "com.example.obf", "-ar", edits);
        assertEquals(2, applied);

        TypeBlock arBlock = pkg.getSpecTypePair("string").getTypeBlock("-ar");
        assertEquals("الأول", arBlock.getEntry(e1.getId()).getValueAsString());
        assertEquals("الثاني", arBlock.getEntry(secondId).getValueAsString());

        Map<String, String> dict = ArscTranslationEngine.buildDictionaryEntries(
                table, "com.example.obf", Collections.singletonList("-ar"), null);
        assertEquals("الأول", dict.get("First string"));
        assertEquals("الثاني", dict.get("Second string"));
    }

    @Test
    public void styledXmlStringsRoundTripThroughTableAndSparseHighIdsWork() throws Exception {
        TableBlock table = new TableBlock();
        PackageBlock pkg = table.newPackage(0x7F, "com.example.styled");
        Entry defStyled = pkg.getOrCreate("", "string", "welcome");
        com.reandroid.xml.StyleDocument welcomeDoc = new com.reandroid.xml.StyleDocument();
        welcomeDoc.parseString("Hello <b>World</b>");
        defStyled.setValueAsString(welcomeDoc);
        ArscTranslationEngine.createConfig(table, "com.example.styled", "ar");

        TypeBlock defBlock = pkg.getSpecTypePair("string").getTypeBlock("");
        Entry highEntry = defBlock.getOrCreateEntry(25);
        highEntry.setSpecReference(defStyled.getSpecReference());
        highEntry.setValueAsString("High Entry");

        ConfigStrings loadedDef = ArscTranslationEngine.loadStringsForConfig(table, "com.example.styled", "-ar");
        assertTrue(loadedDef.sources.contains("Hello <b>World</b>"));
        assertTrue(loadedDef.sources.contains("High Entry"));

        Map<String, String> arEdits = new LinkedHashMap<>();
        arEdits.put("Hello <b>World</b>", "مرحبا <b>بالعالم</b>");
        arEdits.put("High Entry", "عنصر مرتفع");
        int applied = ArscTranslationEngine.applyTranslations(table, "com.example.styled", "-ar", arEdits);
        assertEquals(2, applied);

        File dir = Files.createTempDirectory("arsc_tr_styled_").toFile();
        try {
            File arscFile = new File(dir, "resources.arsc");
            ArscData data = new ArscData();
            data.table = table;
            data.arscFile = arscFile;
            data.save();

            TableBlock reloaded = TableBlock.load(new ByteArrayInputStream(Files.readAllBytes(arscFile.toPath())));
            ConfigStrings reloadedAr = ArscTranslationEngine.loadStringsForConfig(reloaded, "com.example.styled", "-ar");
            assertEquals("مرحبا <b>بالعالم</b>", reloadedAr.existingTranslations.get("Hello <b>World</b>"));
            assertEquals("عنصر مرتفع", reloadedAr.existingTranslations.get("High Entry"));
        } finally {
            File[] files = dir.listFiles();
            if (files != null) for (File f : files) f.delete();
            dir.delete();
        }
    }
}
