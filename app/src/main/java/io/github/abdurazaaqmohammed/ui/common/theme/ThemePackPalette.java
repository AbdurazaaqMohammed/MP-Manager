package io.github.abdurazaaqmohammed.ui.common.theme;

import android.app.Activity;
import android.content.Context;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.content.res.loader.ResourcesLoader;
import android.os.Build;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import com.google.android.material.color.ThemePackColorLoaderBridge;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.i18n.LocalizedResources;

/** Owns one host-generated exact-color loader per registered base Resources (Android 11+). */
public final class ThemePackPalette {
    private record Slot(String token, int color, int style) {}

    private static final Slot[] SLOTS = {
            new Slot("colorPrimary", R.color.theme_pack_primary, R.style.ThemePackPrimary),
            new Slot("colorOnPrimary", R.color.theme_pack_on_primary, R.style.ThemePackOnPrimary),
            new Slot("colorPrimaryContainer", R.color.theme_pack_primary_container, R.style.ThemePackPrimaryContainer),
            new Slot("colorOnPrimaryContainer", R.color.theme_pack_on_primary_container, R.style.ThemePackOnPrimaryContainer),
            new Slot("colorSecondary", R.color.theme_pack_secondary, R.style.ThemePackSecondary),
            new Slot("colorOnSecondary", R.color.theme_pack_on_secondary, R.style.ThemePackOnSecondary),
            new Slot("colorSecondaryContainer", R.color.theme_pack_secondary_container, R.style.ThemePackSecondaryContainer),
            new Slot("colorOnSecondaryContainer", R.color.theme_pack_on_secondary_container, R.style.ThemePackOnSecondaryContainer),
            new Slot("colorTertiary", R.color.theme_pack_tertiary, R.style.ThemePackTertiary),
            new Slot("colorOnTertiary", R.color.theme_pack_on_tertiary, R.style.ThemePackOnTertiary),
            new Slot("colorTertiaryContainer", R.color.theme_pack_tertiary_container, R.style.ThemePackTertiaryContainer),
            new Slot("colorOnTertiaryContainer", R.color.theme_pack_on_tertiary_container, R.style.ThemePackOnTertiaryContainer),
            new Slot("colorErrorContainer", R.color.theme_pack_error_container, R.style.ThemePackErrorContainer),
            new Slot("colorOnErrorContainer", R.color.theme_pack_on_error_container, R.style.ThemePackOnErrorContainer),
            new Slot("colorSurfaceInverse", R.color.theme_pack_surface_inverse, R.style.ThemePackSurfaceInverse),
            new Slot("colorOnSurfaceInverse", R.color.theme_pack_on_surface_inverse, R.style.ThemePackOnSurfaceInverse),
            new Slot("colorPrimaryInverse", R.color.theme_pack_primary_inverse, R.style.ThemePackPrimaryInverse),
            new Slot("colorSurfaceDim", R.color.theme_pack_surface_dim, R.style.ThemePackSurfaceDim),
            new Slot("colorSurfaceBright", R.color.theme_pack_surface_bright, R.style.ThemePackSurfaceBright),
            new Slot("colorSurface", R.color.theme_pack_surface, R.style.ThemePackSurface),
            new Slot("colorOnSurface", R.color.theme_pack_on_surface, R.style.ThemePackOnSurface),
            new Slot("colorSurfaceVariant", R.color.theme_pack_surface_variant, R.style.ThemePackSurfaceVariant),
            new Slot("colorOnSurfaceVariant", R.color.theme_pack_on_surface_variant, R.style.ThemePackOnSurfaceVariant),
            new Slot("colorSurfaceContainerLowest", R.color.theme_pack_surface_container_lowest, R.style.ThemePackSurfaceContainerLowest),
            new Slot("colorSurfaceContainerLow", R.color.theme_pack_surface_container_low, R.style.ThemePackSurfaceContainerLow),
            new Slot("colorSurfaceContainer", R.color.theme_pack_surface_container, R.style.ThemePackSurfaceContainer),
            new Slot("colorSurfaceContainerHigh", R.color.theme_pack_surface_container_high, R.style.ThemePackSurfaceContainerHigh),
            new Slot("colorSurfaceContainerHighest", R.color.theme_pack_surface_container_highest, R.style.ThemePackSurfaceContainerHighest),
            new Slot("colorOutline", R.color.theme_pack_outline, R.style.ThemePackOutline),
            new Slot("colorOutlineVariant", R.color.theme_pack_outline_variant, R.style.ThemePackOutlineVariant),
            new Slot("colorError", R.color.theme_pack_error, R.style.ThemePackError),
            new Slot("colorOnError", R.color.theme_pack_on_error, R.style.ThemePackOnError),
            new Slot("colorAccent", R.color.theme_pack_accent, R.style.ThemePackAccent),
    };

    /** Per-Resources ownership state (pure, JVM-tested). Package-private so
     *  instrumented lifecycle tests can assert loader bookkeeping. */
    static final ThemePackPaletteState STATE = new ThemePackPaletteState();

    /** Bumped whenever a loader is added to or removed from any base Resources. */
    private static final AtomicInteger LOADER_GENERATION = new AtomicInteger();

    private ThemePackPalette() {}

    /** Monotonic revision of installed base {@link ResourcesLoader} instances. */
    public static int loaderGeneration() {
        return LOADER_GENERATION.get();
    }

    /** True when the platform supports runtime ResourcesLoader palettes (Android 11+). */
    public static boolean supportsDynamicPalette() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R;
    }

    /**
     * True when {@code colors} (plus the optional pack {@code accent})
     * would produce at least one slot replacement, i.e. a palette
     * {@link #apply} would install.
     */
    static boolean contributes(Map<String, Integer> colors, Integer accent) {
        if (accent != null) return true;
        for (Slot slot : SLOTS) {
            if (colors != null && colors.get(slot.token()) != null) return true;
        }
        return false;
    }

    /**
     * Installs (or refreshes) the pack color overrides on the registered base
     * Resources and re-applies the ThemePack* slot styles to its Theme.
     * The same palette on the same Resources re-applies styles WITHOUT
     * creating a new loader; a changed palette replaces the owned loader
     * (previous one uninstalled first); an empty palette uninstalls it.
     */
    static boolean apply(Context context, Map<String, Integer> colors, Integer accent) {
        if (context == null) return false;
        return apply(context, context.getResources(), context.getTheme(), colors, accent);
    }

    private static boolean apply(Context loaderContext, Resources resources,
                                 Resources.Theme theme, Map<String, Integer> colors,
                                 Integer accent) {
        Map<Integer, Integer> replacements = buildReplacements(colors, accent);
        Resources base = unwrapResources(resources);
        if (STATE.isCurrent(base, replacements)) {
            applySlotStyles(theme, replacements);
            return themeResolvesColor(theme, replacements);
        }
        if (!supportsDynamicPalette()) {
            return replacements.isEmpty();
        }
        if (uninstallStale(base, STATE.previous(base))) {
            LOADER_GENERATION.incrementAndGet();
        }
        if (replacements.isEmpty()) return true;
        ResourcesLoader loader = ThemePackColorLoaderBridge.create(loaderContext, replacements);
        if (loader == null) return false;
        try {
            base.addLoaders(loader);
        } catch (Throwable t) {
            return false;
        }
        LOADER_GENERATION.incrementAndGet();
        STATE.adopted(base, loader, replacements);
        applySlotStyles(theme, replacements);
        if (!themeResolvesColor(theme, replacements)) {
            if (uninstallStale(base, STATE.previous(base))) {
                LOADER_GENERATION.incrementAndGet();
            }
            return false;
        }
        return true;
    }

    /**
     * Removes the pack-owned override loader from this activity's base resources.
     * Loaders owned by anything else are never touched.
     */
    public static void clear(Activity activity) {
        if (activity == null || !supportsDynamicPalette()) return;
        Resources base = unwrapResources(activity.getResources());
        if (uninstallStale(base, STATE.previous(base))) {
            LOADER_GENERATION.incrementAndGet();
        }
    }

    private static Resources unwrapResources(Resources resources) {
        while (resources instanceof LocalizedResources lr) {
            resources = lr.getBase();
        }
        return resources;
    }

    @androidx.annotation.RequiresApi(30)
    private static boolean uninstallStale(Resources resources, Object stale) {
        if (stale instanceof ResourcesLoader) {
            Loaders.uninstall(resources, (ResourcesLoader) stale);
            return true;
        }
        return false;
    }

    private static boolean themeResolvesColor(Resources.Theme theme,
                                              Map<Integer, Integer> replacements) {
        if (theme == null || !replacements.containsKey(R.color.theme_pack_primary)) {
            return true;
        }
        Integer expected = replacements.get(R.color.theme_pack_primary);
        if (expected == null) {
            return true;
        }
        TypedArray ta = theme.obtainStyledAttributes(
                new int[]{com.google.android.material.R.attr.colorPrimary});
        try {
            int resolved = ta.getColor(0, ~expected);
            return resolved == expected;
        } finally {
            ta.recycle();
        }
    }

    private static Map<Integer, Integer> buildReplacements(Map<String, Integer> colors,
                                                           Integer accent) {
        Map<Integer, Integer> replacements = new HashMap<>();
        Map<String, Integer> safeColors = colors == null ? Map.of() : colors;
        for (Slot slot : SLOTS) {
            Integer color = safeColors.get(slot.token());
            if (color == null && "colorPrimary".equals(slot.token())) color = accent;
            if (color != null) replacements.put(slot.color(), color);
        }
        return replacements;
    }

    private static void applySlotStyles(Resources.Theme theme,
                                        Map<Integer, Integer> replacements) {
        if (theme == null) return;
        for (Slot slot : SLOTS) {
            if (replacements.containsKey(slot.color())) {
                theme.applyStyle(slot.style(), true);
            }
        }
    }

    /** All ResourcesLoader touchpoints, only invoked on API 30+. */
    @androidx.annotation.RequiresApi(30)
    private static final class Loaders {
        /** Unregisters the loader; provider FDs are released by GC
         *  finalization (never force-closed while possibly registered). */
        static void uninstall(Resources resources, ResourcesLoader loader) {
            try {
                resources.removeLoaders(loader);
            } catch (Throwable ignored) {
            }
        }
    }
}
