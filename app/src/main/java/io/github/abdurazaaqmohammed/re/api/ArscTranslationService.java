package io.github.abdurazaaqmohammed.re.api;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;

import androidx.annotation.Nullable;

/**
 * Operation-level API over the {@code resources.arsc} translation engine.
 *
 * <p>Screen code obtains one instance through {@link ReGateway} and calls
 * these methods instead of the translation engine classes.
 * The engine stays inside the re domain. Method signatures expose only plain
 * data: strings, numbers, files, and the result types defined here.
 *
 * <p>The first parameter of each table method is an opaque handle for the
 * live ARSC table. Obtain the handle from {@code ArscDataPort.table()}.
 * Pass the handle back without reading it. Implementations cast the handle
 * to the engine table type.
 *
 * <p>NOTE: the engine raises no engine-specific checked exception on these
 * methods. {@link #generateDictionaryFile} raises {@link IOException}
 * directly. Implementations keep the engine message and cause unchanged.
 */
public interface ArscTranslationService {

    /** Dictionary format tag for {@code .mtd} files. */
    String FORMAT_MTD = "mtd";

    /** Dictionary format tag for {@code .json} files. */
    String FORMAT_JSON = "json";

    /** One {@code string} resource configuration in {@code resources.arsc}. */
    final class ConfigEntry {
        /** Name of the package that owns the string resources. */
        public final String packageName;
        /** Raw REAndroid qualifiers, for example {@code ""} or {@code "-ar-rSA"}. */
        public final String qualifiers;
        /** MT-style label, for example {@code "[DEFAULT]"} or {@code "ar-rSA"}. */
        public final String displayLabel;
        /** Display label with package prefix when several packages define strings. */
        public final String listTitle;
        /** String entries translated in this configuration. */
        public final int translatedCount;
        /** String entries in the matching default configuration. */
        public final int totalDefaultCount;

        public ConfigEntry(String packageName, String qualifiers, String displayLabel,
                    String listTitle, int translatedCount, int totalDefaultCount) {
            this.packageName = packageName;
            this.qualifiers = qualifiers;
            this.displayLabel = displayLabel;
            this.listTitle = listTitle;
            this.translatedCount = translatedCount;
            this.totalDefaultCount = totalDefaultCount;
        }
    }

    /** Aligned rows for two-column translation of one string configuration. */
    final class ConfigStrings {
        /** Source strings from the default configuration, in entry order. */
        public final List<String> sources;
        /** Existing translations keyed by source string. */
        public final Map<String, String> existingTranslations;

        public ConfigStrings(List<String> sources, Map<String, String> existingTranslations) {
            this.sources = sources;
            this.existingTranslations = existingTranslations;
        }
    }

    /** Result of creating or finding a language configuration block. */
    final class AddConfigResult {
        public final boolean success;
        public final boolean alreadyExisted;
        /** Raw REAndroid qualifiers of the found or created block. */
        public final String qualifiers;
        /** MT-style label of the found or created block. */
        public final String displayLabel;
        /** Failure reason. Null on success. */
        @Nullable
        public final String errorMessage;

        public AddConfigResult(boolean success, boolean alreadyExisted, String qualifiers,
                        String displayLabel, @Nullable String errorMessage) {
            this.success = success;
            this.alreadyExisted = alreadyExisted;
            this.qualifiers = qualifiers;
            this.displayLabel = displayLabel;
            this.errorMessage = errorMessage;
        }
    }

    /** Lists all string configurations. {@code [DEFAULT]} comes first, then sorted labels. */
    List<ConfigEntry> listStringConfigs(Object table);

    /** Loads the rows for one configuration. See {@link ConfigStrings}. */
    ConfigStrings loadStringsForConfig(Object table, @Nullable String packageName,
                                       @Nullable String rawQualifiers);

    /**
     * Applies user-edited translations to one configuration.
     *
     * @return the number of string entries updated, created, or cleared.
     */
    int applyTranslations(Object table, @Nullable String packageName,
                          @Nullable String rawQualifiers, Map<String, String> changes);

    /** Creates an empty string configuration when the qualifiers are valid and absent. */
    AddConfigResult createConfig(Object table, @Nullable String packageName, String rawQualifiers);

    /**
     * Builds a dictionary from the selected configurations and writes it to
     * {@code outputDir}.
     *
     * @throws IOException when the directory is unavailable or no strings
     *                     match the selected configurations
     */
    File generateDictionaryFile(Object table, String packageName, String baseName,
                                List<String> selectedRawQualifiers,
                                @Nullable String sourceQualifiersOverride,
                                File outputDir, String format) throws IOException;

    /** Maps ARSC qualifiers to an ISO translation language code. Returns {@code "en"} for the default configuration. */
    String toTranslationLanguageCode(@Nullable String qualifiers);

    /** Normalizes qualifier comparison so {@code "-ar"} and {@code "ar"} match. Returns the empty string for the default configuration. */
    String normalizeRawQualifiers(@Nullable String qualifiers);
}
