package io.github.abdurazaaqmohammed.re.impl;

import com.reandroid.arsc.chunk.TableBlock;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.re.api.ArscTranslationService;
import io.github.abdurazaaqmohammed.re.translation.ArscTranslationEngine;

/** Default {@link ArscTranslationService} backed by the re.translation engine. */
public final class ArscTranslationServiceImpl implements ArscTranslationService {

    private static TableBlock table(Object handle) {
        return (TableBlock) handle;
    }

    @Override
    public List<ConfigEntry> listStringConfigs(Object table) {
        List<ArscTranslationEngine.ConfigEntry> source =
                ArscTranslationEngine.listStringConfigs(table(table));
        List<ConfigEntry> out = new ArrayList<>(source.size());
        for (ArscTranslationEngine.ConfigEntry entry : source) {
            out.add(new ConfigEntry(entry.packageName, entry.qualifiers, entry.displayLabel,
                    entry.listTitle, entry.translatedCount, entry.totalDefaultCount));
        }
        return out;
    }

    @Override
    public ConfigStrings loadStringsForConfig(Object table, String packageName, String rawQualifiers) {
        ArscTranslationEngine.ConfigStrings source = ArscTranslationEngine.loadStringsForConfig(
                table(table), packageName, rawQualifiers);
        return new ConfigStrings(
                new ArrayList<>(source.sources),
                new LinkedHashMap<>(source.existingTranslations));
    }

    @Override
    public int applyTranslations(Object table, String packageName, String rawQualifiers,
                                 Map<String, String> changes) {
        return ArscTranslationEngine.applyTranslations(
                table(table), packageName, rawQualifiers, changes);
    }

    @Override
    public AddConfigResult createConfig(Object table, String packageName, String rawQualifiers) {
        ArscTranslationEngine.AddConfigResult source =
                ArscTranslationEngine.createConfig(table(table), packageName, rawQualifiers);
        return new AddConfigResult(source.success, source.alreadyExisted, source.qualifiers,
                source.displayLabel, source.errorMessage);
    }

    @Override
    public File generateDictionaryFile(Object table, String packageName, String baseName,
                                       List<String> selectedRawQualifiers,
                                       String sourceQualifiersOverride,
                                       File outputDir, String format) throws IOException {
        return ArscTranslationEngine.generateDictionaryFile(
                table(table), packageName, baseName, selectedRawQualifiers,
                sourceQualifiersOverride, outputDir, format);
    }

    @Override
    public String toTranslationLanguageCode(String qualifiers) {
        return ArscTranslationEngine.toTranslationLanguageCode(qualifiers);
    }

    @Override
    public String normalizeRawQualifiers(String qualifiers) {
        return ArscTranslationEngine.normalizeRawQualifiers(qualifiers);
    }
}
