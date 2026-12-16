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
        synchronized (ENGINES) {
            if (ENGINES.isEmpty()) return null;
            if (idOrNull != null && !idOrNull.isEmpty()) {
                TranslationEnginePlugin exact = ENGINES.get(idOrNull);
                if (exact != null) return exact;
            }
            return ENGINES.values().iterator().next();
        }
    }

    @NonNull
    public static List<TranslationEnginePlugin> list() {
        synchronized (ENGINES) {
            return new ArrayList<>(ENGINES.values());
        }
    }
}
