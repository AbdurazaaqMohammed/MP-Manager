package io.github.abdurazaaqmohammed.plugins.api;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Registry for {@link TranslationEnginePlugin} implementations.
 */
public final class TranslationPluginRegistry {

    private static final Map<String, TranslationEnginePlugin> ENGINES =
            Collections.synchronizedMap(new LinkedHashMap<>());

    private TranslationPluginRegistry() {
    }

    public static void register(@NonNull TranslationEnginePlugin plugin) {
        ENGINES.put(plugin.id(), plugin);
    }

    public static void unregister(@NonNull String id) {
        ENGINES.remove(id);
    }

    @Nullable
    public static TranslationEnginePlugin resolve(@Nullable String idOrNull) {
        // Exact match only. Never fall back to an arbitrary registered
        // plugin: callers pass the user's API key and texts to the
        // resolved engine, so a silent substitution would leak them
        // to the wrong endpoint.
        if (idOrNull == null || idOrNull.isEmpty()) return null;
        synchronized (ENGINES) {
            return ENGINES.get(idOrNull);
        }
    }

    @NonNull
    public static List<TranslationEnginePlugin> list() {
        synchronized (ENGINES) {
            return new ArrayList<>(ENGINES.values());
        }
    }
}
