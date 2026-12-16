package io.github.abdurazaaqmohammed.plugins.api;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;

/**
 * Plugin contract for custom translation engines usable by Auto-Translation.
 */
public interface TranslationEnginePlugin {

    /** Unique plugin engine identifier (e.g. "custom_deepl_mirror"). */
    @NonNull
    String id();

    /** Human-readable engine name shown in the translation provider UI. */
    @NonNull
    String displayName();

    /** Translates {@code texts} into {@code targetLanguage} in order. */
    @NonNull
    List<String> translate(@NonNull String targetLanguage,
                           @NonNull List<String> texts,
                           @Nullable String endpoint,
                           @Nullable String apiKey,
                           @Nullable String model) throws Exception;
}
