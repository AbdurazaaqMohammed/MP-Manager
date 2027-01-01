package io.github.abdurazaaqmohammed.ui.common.theme;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;

import androidx.core.os.ConfigurationCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginTheme;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePackContracts;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;

import androidx.appcompat.app.AppCompatDelegate;

import io.github.abdurazaaqmohammed.MPManager.R;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import com.google.android.material.color.MaterialColors;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Central registry for ThemePlugins. BaseActivity calls applySaved()
 * so switching themes only touches this registry + prefs.
 *
 * <p>Live application: {@link #currentEpoch()} is a shared revision bumped
 * on every successful relevant theme change (built-in selection, pack
 * import/deactivate/update refresh, accent change via {@link #invalidate()}).
 * Activities compare the epoch around resume (AppFont pattern) and can also
 * register a listener that fires immediately while foregrounded, so a
 * theme change never needs a process kill. {@link #applyPluginThemeExtras}
 * publishes the active palette to plugin activities as bounded primitives.
 */
public final class ThemeRegistry {

    public static final String PREF_KEY = "theme_plugin_id";

    private static final Map<String, ThemePlugin> PLUGINS = new LinkedHashMap<>();
    private static boolean builtInsLoaded;

    /** Shared theme revision; compare across resume to detect changes. */
    private static volatile int sEpoch;

    /** Single parent-attached bridge (PluginEvents); null when none. */
    private static volatile Runnable sParentListener;

    /** Per-activity listeners, weakly held; activities unregister at destroy. */
    private static final List<WeakReference<Runnable>> ACTIVITY_LISTENERS =
            new ArrayList<>();
    private static final Handler MAIN_HANDLER = AppExecutors.mainHandler();

    /**
     * Effective theme state this registry last saw: the active pack snapshot
     * PLUS the user theme/accent prefs. Bumps and notifications fire only
     * when this composite changes, so accent-pref changes and built-in
     * choices (where the pack snapshot stays the same or null) still count,
     * while no-op reloads stay silent.
     */
    private static final class EffectiveState {
        final ThemePacks.Snapshot pack;
        final String themeId;
        final String accentMode;
        final String monetStyle;
        final Integer accentCustom;
        final int systemNight;

        EffectiveState(ThemePacks.Snapshot pack, String themeId,
                       String accentMode, String monetStyle,
                       Integer accentCustom, int systemNight) {
            this.pack = pack;
            this.themeId = themeId;
            this.accentMode = accentMode;
            this.monetStyle = monetStyle;
            this.accentCustom = accentCustom;
            this.systemNight = systemNight;
        }

        boolean sameAs(EffectiveState other) {
            if (other == null) return false;
            boolean packSame = pack == null ? other.pack == null
                    : pack.sameState(other.pack);
            return packSame
                    && eq(themeId, other.themeId)
                    && eq(accentMode, other.accentMode)
                    && eq(monetStyle, other.monetStyle)
                    && eq(accentCustom, other.accentCustom)
                    && systemNight == other.systemNight;
        }

        private static boolean eq(Object a, Object b) {
            return a == null ? b == null : a.equals(b);
        }
    }

    private static volatile EffectiveState sLastSeen;
    /** Application context captured on first use so the ThemePacks listener
     *  can rebuild the composite without a Context parameter. */
    private static volatile Context sAppContext;
    private static volatile boolean sLauncherIconSynced;
    /** Host action that applies a pack's launcher-icon request; wired once
     *  by the shell so this registry stays free of ui.main imports. */
    private static volatile LauncherIconApplier sLauncherIconApplier;

    static {
        // Bridge ThemePacks transitions into epoch bumps + UI notifications.
        // ThemePacks notifies outside its locks on real transitions only.
        try {
            ThemePacks.addListener(ThemeRegistry::onPackState);
        } catch (Throwable ignored) {
        }
    }

    private ThemeRegistry() {
    }

    // ---------- live revision ----------

    /** Monotonic revision of the applied theme state. Activities capture it
     *  after applying and re-check on resume / via listeners. */
    public static int currentEpoch() {
        return sEpoch;
    }

    private static synchronized void bumpEpoch() {
        sEpoch++;
    }

    private static EffectiveState captureState(Context context) {
        try {
            ThemePacks.Snapshot pack = ThemePacks.active(context);
            String themeId = getCurrentId(context);
            AppSettingsPrefsPort prefs = ServiceLocator.get().appSettingsPrefs();
            String accentMode = prefs.getString(ACCENT_PREF_KEY, null);
            String monetStyle = ThemePackPalette.supportsDynamicPalette()
                    ? MonetPalette.normalizeStyle(
                            prefs.getString(ACCENT_STYLE_PREF_KEY, MonetPalette.STYLE_TONAL))
                    : MonetPalette.STYLE_TONAL;
            Integer accentCustom = prefs.contains(ACCENT_CUSTOM_PREF_KEY)
                    ? prefs.getInt(ACCENT_CUSTOM_PREF_KEY, 0) : null;
            int systemNight = context.getApplicationContext().getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK;
            return new EffectiveState(pack, themeId, accentMode, monetStyle, accentCustom, systemNight);
        } catch (Exception e) {
            return null;
        }
    }

    /** Single dedupe point: bump + notify only when the composite changed. */
    private static void applyState(EffectiveState now) {
        synchronized (ThemeRegistry.class) {
            if (now == null ? sLastSeen == null : now.sameAs(sLastSeen)) return;
            sLastSeen = now;
            bumpEpoch();
        }
        clearWallpaperCache();
        Context context = sAppContext;
        if (context != null) syncLauncherIcon(context, now == null ? null : now.pack);
        notifyThemeChanged();
    }

    /**
     * Syncs the launcher alias to the pack request. Always runs on the main
     * thread: ThemePacks notifies from its background refresh executor, and
     * {@code LauncherIcons.sync} mutates global PackageManager component
     * state that user-driven settings changes also touch on main — posting
     * keeps those writes serialized instead of racing.
     */
    private static void syncLauncherIcon(Context context, ThemePacks.Snapshot pack) {
        try {
            final LauncherIconApplier applier = sLauncherIconApplier;
            if (applier == null) return;
            final Context app = context.getApplicationContext();
            final String icon = pack == null ? null : pack.launcherIcon;
            final Runnable sync = () -> {
                try {
                    applier.sync(app, icon);
                    sLauncherIconSynced = true;
                } catch (Exception ignored) {
                }
            };
            if (Looper.myLooper() == Looper.getMainLooper()) {
                sync.run();
            } else {
                MAIN_HANDLER.post(sync);
            }
        } catch (Exception ignored) {
        }
    }

    private static void onPackState(ThemePacks.Snapshot snapshot) {
        clearWallpaperCache();
        Context context = sAppContext;
        if (context == null) {
            // Registry not used yet: nothing to compare; advance + notify.
            bumpEpoch();
            notifyThemeChanged();
            return;
        }
        // Selecting a theme replaces the whole current palette with that
        // theme's own table. A previously picked accent lived in the old table
        // and disappears with it, so the theme shows through exactly.
        savePalette(context, themePalette(context));
        // The accent pref is now only a UI marker (which swatch to highlight);
        // clear it so the chooser and settings row follow the new theme. Keep
        // the custom color as the starting point for the next custom pick.
        clearAccentPref(context);
        applyState(captureState(context));
    }

    /** Clears the accent UI marker after a theme change. Rendered colors live
     *  in the persisted palette, which was just rewritten from the theme. */
    private static void clearAccentPref(Context context) {
        try {
            ServiceLocator.get().appSettingsPrefs().remove(ACCENT_PREF_KEY);
        } catch (Exception ignored) {
        }
    }

    /**
     * Re-reads the effective theme state (active pack + theme id + accent
     * prefs) and bumps the epoch / notifies listeners ONLY when something
     * actually changed. This is the parent's one-stop hook after settings
     * changes: it covers accent-pref changes and built-in theme choices
     * even when no pack snapshot is active, and no-ops when a reload finds
     * the same state (no duplicate loops with setCurrentId/import
     * notifications).
     */
    public static void reload(Context context) {
        try {
            ThemePacks.invalidateCachedSnapshot();
            if (context == null) {
                bumpEpoch();
                notifyThemeChanged();
                return;
            }
            if (sAppContext == null) sAppContext = context.getApplicationContext();
            applyState(captureState(sAppContext));
        } catch (Exception ignored) {
        }
    }

    /**
     * Forces an epoch bump + listener notification for a caller-driven theme
     * change. Callers must only invoke it after the change actually
     * happened. The remembered composite is refreshed so a subsequent
     * {@link #reload(Context)} stays deduplicated.
     */
    public static void invalidate() {
        bumpEpoch();
        notifyThemeChanged();
        Context context = sAppContext;
        if (context != null) sLastSeen = captureState(context);
    }

    /** Single bridge the parent attaches (e.g. to PluginEvents). Fires on
     *  successful relevant changes, outside any lock, on the main thread. */
    public static void setOnThemeChangedListener(Runnable listener) {
        sParentListener = listener;
    }

    /** Applies a theme pack's launcher-icon request. The shell wires this
     *  once (e.g. {@code LauncherIcons::sync}) so this registry stays free
     *  of ui.main imports. */
    public interface LauncherIconApplier {
        void sync(Context app, String launcherIconId);
    }

    /** Wires the launcher-icon applier; null clears it. */
    public static void setLauncherIconApplier(LauncherIconApplier applier) {
        sLauncherIconApplier = applier;
    }

    public static void clearOnThemeChangedListener() {
        sParentListener = null;
    }

    /**
     * Registers a per-activity listener (weakly held). Returns the runnable
     * to pass to {@link #removeActivityListener(Runnable)} at destroy time.
     * Only fires while it matters: callers are expected to refresh
     * immediately when foregrounded and to compare {@link #currentEpoch()}
     * around resume for changes that happened while backgrounded.
     */
    public static Runnable addActivityListener(Runnable listener) {
        if (listener != null) {
            synchronized (ACTIVITY_LISTENERS) {
                purgeActivityListeners();
                ACTIVITY_LISTENERS.add(new WeakReference<>(listener));
            }
        }
        return listener;
    }

    public static void removeActivityListener(Runnable listener) {
        if (listener == null) return;
        synchronized (ACTIVITY_LISTENERS) {
            for (int i = ACTIVITY_LISTENERS.size() - 1; i >= 0; i--) {
                Runnable r = ACTIVITY_LISTENERS.get(i).get();
                if (r == null || r == listener) ACTIVITY_LISTENERS.remove(i);
            }
        }
    }

    private static void purgeActivityListeners() {
        ACTIVITY_LISTENERS.removeIf(ref -> ref.get() == null);
    }

    /** Notifies the parent bridge then the per-activity listeners, always
     *  on the main thread and never under any lock. */
    private static void notifyThemeChanged() {
        Runnable post = () -> {
            Runnable parent = sParentListener;
            if (parent != null) {
                try {
                    parent.run();
                } catch (Exception ignored) {
                }
            }
            List<Runnable> targets = new ArrayList<>();
            synchronized (ACTIVITY_LISTENERS) {
                purgeActivityListeners();
                for (WeakReference<Runnable> ref : ACTIVITY_LISTENERS) {
                    Runnable r = ref.get();
                    if (r != null) targets.add(r);
                }
            }
            for (Runnable target : targets) {
                try {
                    target.run();
                } catch (Exception ignored) {
                }
            }
        };
        MAIN_HANDLER.post(post);
    }

    // ---------- registration ----------

    public static synchronized void register(ThemePlugin plugin) {
        if (plugin == null || plugin.id() == null) return;
        PLUGINS.put(plugin.id(), plugin);
    }

    public static synchronized void unregister(String id) {
        PLUGINS.remove(id);
    }

    public static synchronized List<ThemePlugin> getAll() {
        ensureBuiltIns();
        return new ArrayList<>(PLUGINS.values());
    }

    public static synchronized ThemePlugin get(String id) {
        ensureBuiltIns();
        return PLUGINS.get(id);
    }

    public static String getCurrentId(Context context) {
        try {
            AppSettingsPrefsPort prefs = ServiceLocator.get().appSettingsPrefs();
            String id = prefs.getString(PREF_KEY, null);
            if (id != null) return id;
            // One-way bridge from the legacy int "theme" pref (style res id)
            // still written by MainActivity, so migrated activities stay
            // consistent until MainActivity moves to ThemeRegistry.
            if (prefs.contains("theme")) {
                try {
                    int legacy = prefs.getInt("theme", 0);
                    if (legacy == io.github.abdurazaaqmohammed.MPManager.R.style.Theme_MyApp_Light)
                        return BuiltInThemes.LIGHT_ID;
                    if (legacy == io.github.abdurazaaqmohammed.MPManager.R.style.Theme_MyApp_Dark)
                        return BuiltInThemes.DARK_ID;
                    if (legacy == io.github.abdurazaaqmohammed.MPManager.R.style.Theme_MyApp_Black)
                        return BuiltInThemes.BLACK_ID;
                } catch (Exception ignored) {
                }
            }
            return BuiltInThemes.SYSTEM_DEFAULT_ID;
        } catch (Exception e) {
            return BuiltInThemes.SYSTEM_DEFAULT_ID;
        }
    }

    public static void setCurrentId(Context context, String id) {
        try {
            ServiceLocator.get().appSettingsPrefs().putString(PREF_KEY, id);
        } catch (Exception ignored) {
        }
        // Deliberately NOT calling AppCompatDelegate.setDefaultNightMode:
        // that flips a process-global mode and auto-recreates every
        // AppCompat activity (including editors with unsaved state that
        // override onThemeChanged for in-place refresh). Night mode is
        // applied per-activity in applySaved() instead; recreation for an
        // id change flows through the single deduplicated notification so
        // editors get their overridable hook and default screens recreate
        // exactly once.
        try {
            if (sAppContext == null && context != null) {
                sAppContext = context.getApplicationContext();
            }
            applyState(captureState(sAppContext));
        } catch (Exception e) {
            bumpEpoch();
            notifyThemeChanged();
        }
    }

    public static int modeFor(Context context, String id) {
        ThemePlugin plugin = get(id);
        if (plugin != null) return plugin.nightMode();
        return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    }

    /**
     * Style res of the currently applied plugin. Lets legacy int-theme
     * readers (status-bar tinting, icon colors) stay correct after migration.
     */
    public static int currentStyleRes(Context context) {
        ThemePlugin plugin = get(appliedBaseId(context));
        if (plugin != null) {
            try {
                return plugin.styleRes();
            } catch (Exception ignored) {
            }
        }
        return com.google.android.material.R.style.Theme_Material3_DayNight_NoActionBar;
    }

    /** Accent selection marker for UI state (which swatch is highlighted,
     *  which label to show) and for regenerating accent roles after a day/night
     *  change. Null/follow = theme's own color. */
    public static final String ACCENT_PREF_KEY = "accent_color";
    public static final String ACCENT_CUSTOM_PREF_KEY = "accent_custom_color";
    public static final String ACCENT_STYLE_PREF_KEY = "accent_monet_style";
    public static final String ACCENT_MONOCHROME = "monochrome";

    /** Returns the normalized Monet style ({@code soft}, {@code tonal}, or {@code vibrant}). */
    public static String getMonetStyle(Context context) {
        if (!ThemePackPalette.supportsDynamicPalette()) return MonetPalette.STYLE_TONAL;
        try {
            String raw = ServiceLocator.get().appSettingsPrefs()
                    .getString(ACCENT_STYLE_PREF_KEY, MonetPalette.STYLE_TONAL);
            return MonetPalette.normalizeStyle(raw);
        } catch (Exception ignored) {
            return MonetPalette.STYLE_TONAL;
        }
    }

    /** Persisted effective palette: the single source of truth for rendered
     *  colors. Applying a theme rewrites it wholesale; picking an accent
     *  rewrites only the primary/secondary roles inside it. Every consumer
     *  reads this table. */
    static final String PALETTE_PREF_KEY = "current_palette_v2";

    /** Five Material 3 seed colors. Each resolves to a complete static M3
     *  overlay (light + dark) defined in styles.xml. The seed only feeds the
     *  nearest-preset matching; rendered colors always come from the
     *  precomputed overlay, so pick == display exactly. Order matches
     *  {@link AccentOverlays#RES}. "Automatic" is not a seed here — it means
     *  no overlay at all and keeps the base theme's own colors. */
    public static final String[][] ACCENT_PRESETS = {
            {"Teal", "#FF00808B"},
            {"Blue", "#FF0B57D0"},
            {"Purple", "#FF6750A4"},
            {"Magenta", "#FF9C1F6E"},
            {"Red", "#FFB3261E"},
    };

    /** Localized label of the currently selected color scheme. "Automatic"
     *  means no overlay is applied and the base theme's own colors show. */
    public static String currentAccentLabel(Context context) {
        String current = null;
        try {
            current = ServiceLocator.get().appSettingsPrefs()
                    .getString(ACCENT_PREF_KEY, null);
        } catch (Exception ignored) {
        }
        if (current == null || current.isEmpty() || "follow".equals(current)) {
            return context.getString(R.string.accent_follow_system);
        }
        if (ACCENT_MONOCHROME.equalsIgnoreCase(current)) {
            return context.getString(R.string.accent_monochrome);
        }
        if ("custom".equalsIgnoreCase(current)) {
            int custom = 0;
            try {
                custom = ServiceLocator.get().appSettingsPrefs()
                        .getInt(ACCENT_CUSTOM_PREF_KEY, 0);
            } catch (Exception ignored) {
            }
            if (!ThemePackPalette.supportsDynamicPalette()) {
                if (custom != 0) {
                    return accentPresetLabel(context, ACCENT_PRESETS[closestPresetIndex(custom)][0]);
                }
                return context.getString(R.string.accent_follow_system);
            }
            if (custom != 0) {
                String hex = String.format(Locale.US, "#%06X", custom & 0xFFFFFF);
                return context.getString(R.string.accent_custom_value, hex);
            }
            return context.getString(R.string.accent_custom);
        }
        String name = current.startsWith("preset:")
                ? current.substring("preset:".length()) : current;
        return accentPresetLabel(context, name);
    }

    /** Localized display label for a preset key. Returns the key if unknown. */
    public static String accentPresetLabel(Context context, String name) {
        if (name == null) return "";
        if (context == null) return name;
        int res;
        switch (name.toLowerCase(Locale.ROOT)) {
            case "purple":
                res = R.string.accent_preset_purple;
                break;
            case "blue":
                res = R.string.accent_preset_blue;
                break;
            case "teal":
                res = R.string.accent_preset_teal;
                break;
            case "magenta":
                res = R.string.accent_preset_magenta;
                break;
            case "green":
                res = R.string.accent_preset_green;
                break;
            case "amber":
                res = R.string.accent_preset_amber;
                break;
            case "orange":
                res = R.string.accent_preset_orange;
                break;
            case "red":
                res = R.string.accent_preset_red;
                break;
            case "pink":
                res = R.string.accent_preset_pink;
                break;
            default:
                return name;
        }
        return context.getString(res);
    }

    /** ARGB for a preset name, or 0 if unknown. */
    private static int presetArgb(String name) {
        for (String[] preset : ACCENT_PRESETS) {
            if (preset[0].equalsIgnoreCase(name)) {
                // "#FFRRGGBB": skip only the '#', keep the FF alpha
                // (substring(2) dropped the leading F and produced a
                // transparent, color-shifted ARGB).
                return (int) Long.parseLong(preset[1].substring(1), 16);
            }
        }
        return 0;
    }

    /** Finds the nearest preset overlay index in {@link AccentOverlays#RES} using
     *  perceptual weighted RGB distance (used pre-API 30 and as a fallback). */
    static int closestPresetIndex(int argb) {
        int r1 = (argb >> 16) & 0xFF;
        int g1 = (argb >> 8) & 0xFF;
        int b1 = argb & 0xFF;
        int bestIdx = 0;
        long bestDist = Long.MAX_VALUE;
        for (int i = 0; i < ACCENT_PRESETS.length; i++) {
            int preset = (int) Long.parseLong(ACCENT_PRESETS[i][1].substring(1), 16);
            int r2 = (preset >> 16) & 0xFF;
            int g2 = (preset >> 8) & 0xFF;
            int b2 = preset & 0xFF;
            long rMean = (r1 + r2) >> 1;
            long dr = r1 - r2;
            long dg = g1 - g2;
            long db = b1 - b2;
            long dist = (((512 + rMean) * dr * dr) >> 8)
                    + (4 * dg * dg)
                    + (((767 - rMean) * db * db) >> 8);
            if (dist < bestDist) {
                bestDist = dist;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    private static int effectiveSeedForApi(int seed) {
        if (seed == 0 || ThemePackPalette.supportsDynamicPalette()) return seed;
        return presetArgb(ACCENT_PRESETS[closestPresetIndex(seed)][0]);
    }

    /** Pref key: most-recently-used custom accent colors (JSON int array). */
    public static final String ACCENT_HISTORY_PREF_KEY = "accent_history";
    private static final int ACCENT_HISTORY_MAX = 5;

    /** Moves the color to the front of the recent-accents history (max 5). */
    public static void pushAccentHistory(Context context, int argb) {
        try {
            AppSettingsPrefsPort prefs = ServiceLocator.get().appSettingsPrefs();
            List<Integer> history = new ArrayList<>();
            try {
                String json = prefs.getString(ACCENT_HISTORY_PREF_KEY, "[]");
                for (int value : new Gson().fromJson(json, int[].class)) {
                    history.add(value);
                }
            } catch (Exception ignored) {
            }
            history.remove(Integer.valueOf(argb));
            history.add(0, argb);
            while (history.size() > ACCENT_HISTORY_MAX) history.remove(history.size() - 1);
            int[] arr = new int[history.size()];
            for (int i = 0; i < arr.length; i++) arr[i] = history.get(i);
            prefs.putString(ACCENT_HISTORY_PREF_KEY, new Gson().toJson(arr));
        } catch (Exception ignored) {
        }
    }

    /** @return the most recently used custom accent colors (front = newest). */
    public static List<Integer> getAccentHistory(Context context) {
        List<Integer> out = new ArrayList<>();
        try {
            String json = ServiceLocator.get().appSettingsPrefs()
                    .getString(ACCENT_HISTORY_PREF_KEY, "[]");
            for (int value : new Gson().fromJson(json, int[].class)) {
                out.add(value);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /**
     * The single palette this registry paints. It is a persisted table: picking
     * a theme writes the theme's whole table here; picking an accent rewrites
     * only the primary/secondary slots. Rendering just reads this table, with
     * no second accent layer merged on top and nothing to roll back.
     */
    private static Map<String, Integer> effectivePalette(Context context) {
        Map<String, Integer> saved = loadPalette(context);
        boolean hadSaved = saved != null && !saved.isEmpty();
        if (!hadSaved) {
            // First run or a theme change: seed the table from the active
            // theme and persist it.
            saved = themePalette(context);
        }
        boolean changed = !hadSaved;
        Map<String, Integer> roles = null;
        if (isMonochromeAccent(context)) {
            roles = MonetPalette.generateMonochrome(isDarkTheme(context));
        } else {
            int seed = effectiveSeedForApi(resolveUserAccent(context));
            if (seed != 0) {
                roles = MonetPalette.generate(seed, isDarkTheme(context), getMonetStyle(context));
            }
        }
        if (roles != null) {
            if (!changed) {
                for (Map.Entry<String, Integer> entry : roles.entrySet()) {
                    if (!entry.getValue().equals(saved.get(entry.getKey()))) {
                        changed = true;
                        break;
                    }
                }
            }
            saved.putAll(roles);
        }
        // Pure Black keeps its surfaces black: the accent recolors the primary,
        // secondary and tertiary roles but never the background layers.
        if (isPureBlackTheme(context)) {
            changed |= forcePureBlackSurfaces(saved);
        }
        if (changed && !saved.isEmpty()) {
            savePalette(context, saved);
        }
        return saved;
    }

    /** Surface and background roles that stay black in the Pure Black theme. */
    private static final String[] PURE_BLACK_SURFACE_TOKENS = {
            "colorSurface", "colorSurfaceDim", "colorSurfaceBright",
            "colorSurfaceContainerLowest", "colorSurfaceContainerLow",
            "colorSurfaceContainer", "colorSurfaceContainerHigh",
            "colorSurfaceContainerHighest", "colorSurfaceVariant",
    };

    /**
     * Forces the surface and background roles to pure black.
     * Returns true when at least one value changed.
     */
    private static boolean forcePureBlackSurfaces(Map<String, Integer> colors) {
        boolean changed = false;
        for (String token : PURE_BLACK_SURFACE_TOKENS) {
            Integer previous = colors.put(token, Color.BLACK);
            if (!Integer.valueOf(Color.BLACK).equals(previous)) changed = true;
        }
        return changed;
    }

    /** Base table supplied by the active theme, before any accent. */
    private static Map<String, Integer> themePalette(Context context) {
        Map<String, Integer> colors = new HashMap<>();
        ThemePacks.Snapshot pack = ThemePacks.active(context);
        if (pack != null) {
            colors.putAll(pack.colors);
            if (!colors.containsKey("colorPrimary") && pack.accent != null) {
                colors.put("colorPrimary", pack.accent);
            }
        }
        return colors;
    }

        private static Map<String, Integer> loadPalette(Context context) {
        try {
            String json = ServiceLocator.get().appSettingsPrefs()
                    .getString(PALETTE_PREF_KEY, null);
            if (json == null || json.isEmpty()) return null;
            Map<String, Integer> map = new Gson().fromJson(json,
                    new TypeToken<Map<String, Integer>>() {
                    }.getType());
            return map;
        } catch (Exception e) {
            return null;
        }
    }

    private static void savePalette(Context context, Map<String, Integer> colors) {
        try {
            ServiceLocator.get().appSettingsPrefs()
                    .putString(PALETTE_PREF_KEY, new Gson().toJson(colors));
        } catch (Exception ignored) {
        }
    }

    /** True when the active base theme is Pure AMOLED Black (detached from Monet). */
    public static boolean isPureBlackTheme(Context context) {
        return BuiltInThemes.BLACK_ID.equals(appliedBaseId(context));
    }

    /** True when the user selected the achromatic Monochrome color scheme. */
    public static boolean isMonochromeAccent(Context context) {
        try {
            String mode = ServiceLocator.get().appSettingsPrefs()
                    .getString(ACCENT_PREF_KEY, null);
            return ACCENT_MONOCHROME.equalsIgnoreCase(mode);
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * Applies Pure AMOLED Black (clearing any Monet loader), the achromatic
     * {@link MonetPalette#generateMonochrome(boolean)} scheme, or a full
     * Material 3 Monet palette generated from the selected seed color. Clears
     * any owned loader on Automatic/System so platform dynamic colors show.
     */
    public static void applyAccent(Activity activity) {
        boolean dark = isDarkTheme(activity);
        boolean pureBlack = isPureBlackTheme(activity);
        if (isMonochromeAccent(activity)) {
            Map<String, Integer> mono = MonetPalette.generateMonochrome(dark);
            if (pureBlack) forcePureBlackSurfaces(mono);
            if (!ThemePackPalette.apply(activity, mono, null)) {
                Resources.Theme theme = activity.getTheme();
                if (theme != null) {
                    theme.applyStyle(dark ? AccentOverlays.MONOCHROME_DARK
                            : AccentOverlays.MONOCHROME_LIGHT, true);
                    applyPureBlackSurfaces(theme, pureBlack);
                }
            }
            return;
        }
        int seed = resolveUserAccent(activity);
        if (seed == 0) {
            try {
                ThemePackPalette.clear(activity);
            } catch (RuntimeException ignored) {
            }
            return;
        }
        Map<String, Integer> monet = MonetPalette.generate(seed, dark, getMonetStyle(activity));
        if (pureBlack) forcePureBlackSurfaces(monet);
        if (!ThemePackPalette.apply(activity, monet, seed)) {
            applyClosestAccent(activity, seed, pureBlack);
        }
    }

    private static void applyClosestAccent(Activity activity, int argb, boolean pureBlack) {
        int idx = closestPresetIndex(argb);
        boolean dark = isDarkTheme(activity);
        int overlay = AccentOverlays.RES[idx][dark ? 1 : 0];
        Resources.Theme theme = activity.getTheme();
        if (overlay != 0 && theme != null) theme.applyStyle(overlay, true);
        applyPureBlackSurfaces(theme, pureBlack);
    }

    /**
     * Restacks the pure-black surface overlay after a static accent overlay.
     * The static overlays repaint every surface with tinted darks; Pure Black
     * requires the window, surfaces and containers to stay pure black while
     * only icons, text and accent roles change.
     */
    private static void applyPureBlackSurfaces(Resources.Theme theme, boolean pureBlack) {
        if (!pureBlack || theme == null) return;
        if (AccentOverlays.PURE_BLACK_SURFACES != 0) {
            theme.applyStyle(AccentOverlays.PURE_BLACK_SURFACES, true);
        }
    }

    public static String appliedBaseId(Context context) {
        ThemePacks.Snapshot pack = ThemePacks.active(context);
        if (pack != null && pack.dark != null) {
            return pack.dark ? BuiltInThemes.DARK_ID : BuiltInThemes.LIGHT_ID;
        }
        return getCurrentId(context);
    }

    public static int packColor(Context context, String token, int fallback) {
        Integer color = packColorOrNull(context, token);
        return color == null ? fallback : color;
    }

    /** Returns the pack-supplied color token, or {@code null} when no active pack defines it. */
    public static Integer packColorOrNull(Context context, String token) {
        if (context == null) return null;
        ThemePacks.Snapshot pack = ThemePacks.active(context);
        return pack == null ? null : pack.colors.get(token);
    }

    public static CharSequence packLabel(Context context, String token, CharSequence fallback) {
        ThemePacks.Snapshot pack = ThemePacks.active(context);
        if (pack == null) return fallback;
        Locale locale = ConfigurationCompat.getLocales(context.getResources().getConfiguration()).get(0);
        String label = pack.label(token, locale == null ? Locale.getDefault() : locale);
        return label == null ? fallback : label;
    }

    /**
     * Active pack's canonical editor syntax colors ({@code comment},
     * {@code keyword}, {@code string}, {@code number}, {@code type},
     * {@code function}, {@code operator}, {@code variable} -> ARGB).
     * Unmodifiable; empty when no pack is active or it ships none. This is
     * exactly the map the editor consumes.
     */
    public static Map<String, Integer> editorSyntax(Context context) {
        ThemePacks.Snapshot pack = ThemePacks.active(context);
        return pack == null ? Collections.<String, Integer>emptyMap() : pack.editorSyntax;
    }

    // ---------- wallpaper application ----------

    private static final Object WALLPAPER_LOCK = new Object();
    private static volatile String sWallpaperKey;
    private static volatile Bitmap sWallpaperBitmap;

    public static void clearWallpaperCache() {
        synchronized (WALLPAPER_LOCK) {
            sWallpaperKey = null;
            sWallpaperBitmap = null;
        }
    }

    private static Bitmap peekCachedWallpaper(File wallpaperFile) {
        if (wallpaperFile == null || !wallpaperFile.isFile()) return null;
        String key = wallpaperFile.getAbsolutePath() + "|" + wallpaperFile.length() + "|" + wallpaperFile.lastModified();
        Bitmap bmp = sWallpaperBitmap;
        return bmp != null && !bmp.isRecycled() && key.equals(sWallpaperKey) ? bmp : null;
    }

    /** Decodes the stored wallpaper within the pane-safe sample cap, caching in memory by path/mtime/size. */
    private static Bitmap decodeWallpaper(String path) {
        if (path == null) return null;
        File f = new File(path);
        String key = f.getAbsolutePath() + "|" + f.length() + "|" + f.lastModified();
        Bitmap cached = sWallpaperBitmap;
        if (cached != null && !cached.isRecycled() && key.equals(sWallpaperKey)) {
            return cached;
        }
        synchronized (WALLPAPER_LOCK) {
            cached = sWallpaperBitmap;
            if (cached != null && !cached.isRecycled() && key.equals(sWallpaperKey)) {
                return cached;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, options);
            options.inJustDecodeBounds = false;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 2048) {
                options.inSampleSize *= 2;
            }
            Bitmap decoded = BitmapFactory.decodeFile(path, options);
            if (decoded != null) {
                sWallpaperKey = key;
                sWallpaperBitmap = decoded;
            }
            return decoded;
        }
    }

    /** Wallpaper + scrim stack shared by the pane and activity paths. */
    private static LayerDrawable wallpaperDrawable(View view, ThemePacks.Snapshot pack) {
        Bitmap bitmap = decodeWallpaper(pack.wallpaper.getAbsolutePath());
        if (bitmap == null) return null;
        BitmapDrawable wallpaper = new BitmapDrawable(view.getResources(), bitmap);
        wallpaper.setGravity(Gravity.FILL);
        wallpaper.setFilterBitmap(true);
        Integer scrim = pack.colors.get("wallpaper_scrim");
        if (scrim == null) scrim = pack.scrim;
        return new LayerDrawable(new android.graphics.drawable.Drawable[]{
                wallpaper, new ColorDrawable(scrim == null ? 0 : scrim)
        });
    }

    private static final int WALLPAPER_TAG = io.github.abdurazaaqmohammed.MPManager.R.id.theme_pack_wallpaper_state;

    private record WallpaperState(android.graphics.drawable.Drawable original) {}

    private static boolean setWallpaper(View view, ThemePacks.Snapshot pack, boolean enabled) {
        Object tag = view.getTag(WALLPAPER_TAG);
        if (!enabled) {
            if (tag instanceof WallpaperState) {
                view.setBackground(((WallpaperState) tag).original());
                view.setTag(WALLPAPER_TAG, null);
            }
            return false;
        }
        LayerDrawable drawable = wallpaperDrawable(view, pack);
        if (drawable == null) return false;
        if (!(tag instanceof WallpaperState)) {
            view.setTag(WALLPAPER_TAG, new WallpaperState(view.getBackground()));
        }
        view.setBackground(drawable);
        return true;
    }

    /** Applies a snapshot wallpaper to file panes and restores the base when removed. */
    public static boolean applyPaneWallpaper(View paneStack) {
        if (paneStack == null) return false;
        ThemePacks.Snapshot pack = ThemePacks.active(paneStack.getContext());
        return setWallpaper(paneStack, pack, pack != null && pack.wallpaper != null
                && !ThemePackContracts.WALLPAPER_SCOPE_NONE.equals(pack.wallpaperScope));
    }

    /**
     * Applies the pack wallpaper to the whole activity content ("all"
     * scope). No-op (returns false) when no pack is active, the pack ships
     * no wallpaper, or the pack's scope is "files"/"none" — the caller keeps
     * its plain background in those cases.
     */
    public static boolean applyActivityBackground(Activity activity) {
        try {
            ThemePacks.Snapshot pack = ThemePacks.active(activity);
            View content = activity.findViewById(android.R.id.content);
            if (content == null) return false;
            return setWallpaper(content, pack, pack != null && pack.wallpaper != null
                    && ThemePackContracts.WALLPAPER_SCOPE_ALL.equals(pack.wallpaperScope));
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Non-blocking variant for Activity cold-open: applies the wallpaper
     * synchronously if already cached in memory (or clears it when disabled);
     * on cache miss, decodes off-main-thread and refreshes when ready.
     */
    public static void applyActivityBackgroundSmart(Activity activity) {
        try {
            ThemePacks.Snapshot pack = ThemePacks.active(activity);
            View content = activity.findViewById(android.R.id.content);
            if (content == null) return;
            boolean enabled = pack != null && pack.wallpaper != null
                    && ThemePackContracts.WALLPAPER_SCOPE_ALL.equals(pack.wallpaperScope);
            if (!enabled || peekCachedWallpaper(pack.wallpaper) != null) {
                setWallpaper(content, pack, enabled);
                return;
            }
            final String path = pack.wallpaper.getAbsolutePath();
            io.github.abdurazaaqmohammed.util.misc.AppExecutors.io().execute(() -> {
                decodeWallpaper(path);
                io.github.abdurazaaqmohammed.util.misc.AppExecutors.runOnUiIfAlive(
                        activity, () -> applyActivityBackground(activity));
            });
        } catch (Exception ignored) {
        }
    }

    /** Hard traversal bound for the chrome helper (view-count cap). */
    private static final int MAX_CHROME_VIEWS = 4096;

    /**
     * Bounded in-place chrome refresh for screens that override
     * {@code onThemeChanged()} to avoid recreate (editors with unsaved
     * state). Re-applies system bars, the scoped activity background, and
     * restyles only host-known chrome classes found in the content
     * hierarchy — appcompat/widget Toolbars and Material TabLayouts:
     * backgrounds, toolbar title/subtitle colors and nav/overflow/menu icon
     * tints from onSurface, tab colors. Traversal is capped at
     * {@value #MAX_CHROME_VIEWS} views. No inflation, no reflection, no
     * third-party or arbitrary views touched; anything else re-resolves its
     * themed attributes on the next inflate. Returns true when at least one
     * chrome view was restyled. Pair with {@link #applyInPlace(Activity)}.
     */
    public static boolean applyEditorChrome(Activity activity) {
        boolean any = false;
        try {
            applySystemBars(activity);
        } catch (Exception ignored) {
        }
        try {
            applyActivityBackground(activity);
        } catch (Exception ignored) {
        }
        try {
            View content = activity.findViewById(android.R.id.content);
            if (content instanceof android.view.ViewGroup) {
                int[] visited = {0};
                any = applyChromeToChildren((android.view.ViewGroup) content,
                        activity, visited);
            }
        } catch (Exception ignored) {
        }
        return any;
    }

    private static boolean applyChromeToChildren(android.view.ViewGroup parent,
                                                 Activity activity, int[] visited) {
        boolean any = false;
        for (int i = 0; i < parent.getChildCount(); i++) {
            if (visited[0] >= MAX_CHROME_VIEWS) return any;
            visited[0]++;
            View child = parent.getChildAt(i);
            if (child instanceof android.view.ViewGroup) {
                any |= applyChromeToChildren((android.view.ViewGroup) child,
                        activity, visited);
            }
            if (child instanceof androidx.appcompat.widget.Toolbar) {
                try {
                    androidx.appcompat.widget.Toolbar toolbar =
                            (androidx.appcompat.widget.Toolbar) child;
                    toolbar.setBackground(new ColorDrawable(attrColor(activity,
                            com.google.android.material.R.attr.colorSurface)));
                    int onSurface = attrColor(activity,
                            com.google.android.material.R.attr.colorOnSurface);
                    int onSurfaceVariant = attrColor(activity,
                            com.google.android.material.R.attr.colorOnSurfaceVariant);
                    toolbar.setTitleTextColor(onSurface);
                    toolbar.setSubtitleTextColor(onSurfaceVariant);
                    tintIcon(toolbar.getNavigationIcon(), onSurface);
                    tintIcon(toolbar.getOverflowIcon(), onSurface);
                    android.view.Menu menu = toolbar.getMenu();
                    if (menu != null) {
                        for (int m = 0; m < menu.size() && m < MAX_CHROME_VIEWS; m++) {
                            tintIcon(menu.getItem(m).getIcon(), onSurface);
                        }
                    }
                    any = true;
                } catch (Throwable ignored) {
                }
            } else if (child instanceof android.widget.Toolbar) {
                try {
                    android.widget.Toolbar toolbar = (android.widget.Toolbar) child;
                    toolbar.setBackground(new ColorDrawable(attrColor(activity,
                            com.google.android.material.R.attr.colorSurface)));
                    toolbar.setTitleTextColor(attrColor(activity,
                            com.google.android.material.R.attr.colorOnSurface));
                    toolbar.setSubtitleTextColor(attrColor(activity,
                            com.google.android.material.R.attr.colorOnSurfaceVariant));
                    any = true;
                } catch (Throwable ignored) {
                }
            } else if (child instanceof com.google.android.material.tabs.TabLayout) {
                try {
                    com.google.android.material.tabs.TabLayout tabs =
                            (com.google.android.material.tabs.TabLayout) child;
                    tabs.setBackground(new ColorDrawable(attrColor(activity,
                            com.google.android.material.R.attr.colorSurface)));
                    int normal = attrColor(activity,
                            com.google.android.material.R.attr.colorOnSurfaceVariant);
                    int selected = attrColor(activity,
                            com.google.android.material.R.attr.colorPrimary);
                    tabs.setTabTextColors(normal, selected);
                    tabs.setSelectedTabIndicatorColor(selected);
                    any = true;
                } catch (Throwable ignored) {
                }
            }
        }
        return any;
    }

    /** Returns the highest elevated surface color available, falling back cleanly for night/day. */
    public static int elevatedSurfaceColor(Context context) {
        int color = attrColor(context, com.google.android.material.R.attr.colorSurfaceContainerHigh);
        if (color != Color.TRANSPARENT) return color;
        color = attrColor(context, com.google.android.material.R.attr.colorSurfaceContainer);
        if (color != Color.TRANSPARENT) return color;
        color = attrColor(context, com.google.android.material.R.attr.colorSurface);
        if (color != Color.TRANSPARENT) return color;
        return isSystemNightMode(context) ? 0xFF2B2930 : 0xFFFFFBFE;
    }

    /** Returns {@code colorOnSurface} with contrast fallback for headless or custom themes. */
    public static int onSurfaceColor(Context context, int surfaceColor) {
        int color = attrColor(context, com.google.android.material.R.attr.colorOnSurface);
        if (color != Color.TRANSPARENT
                && ThemePackEditorColors.isColorDark(color) != ThemePackEditorColors.isColorDark(surfaceColor)) {
            return color;
        }
        return ThemePackEditorColors.isColorDark(surfaceColor) ? 0xFFE6E1E5 : 0xFF1C1B1F;
    }

    /** Returns {@code true} when the context configuration is in UI night mode. */
    public static boolean isSystemNightMode(Context context) {
        if (context == null) return false;
        try {
            int uiMode = context.getResources().getConfiguration().uiMode;
            return (uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Tints every menu and submenu icon in {@code menu} using {@code colorOnSurface}. */
    public static void tintMenuIcons(Context context, android.view.Menu menu) {
        if (context == null || menu == null) return;
        int color = attrColor(context, com.google.android.material.R.attr.colorOnSurface);
        if (color == Color.TRANSPARENT) return;
        tintMenuRecursive(menu, color);
    }

    private static void tintMenuRecursive(android.view.Menu menu, int color) {
        for (int i = 0; i < menu.size(); i++) {
            android.view.MenuItem item = menu.getItem(i);
            if (item == null) continue;
            tintIcon(item.getIcon(), color);
            if (item.hasSubMenu()) {
                tintMenuRecursive(item.getSubMenu(), color);
            }
        }
    }

    /** Tints a chrome icon drawable in place (toolbar-owned icons). */
    private static void tintIcon(android.graphics.drawable.Drawable icon, int color) {
        if (icon == null) return;
        try {
            icon.mutate().setColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN);
        } catch (Exception ignored) {
        }
    }

    // ---------- system bars ----------

    private static final String TAG_STATUS_BAR_SCRIM = "mp_status_bar_scrim";
    private static final String TAG_NAV_BAR_SCRIM = "mp_nav_bar_scrim";

    /**
     * Tints the status/navigation bars from the active theme (pack tokens
     * {@code status_bar}/{@code nav_bar}, else {@code colorSurfaceContainer} to
     * match top and bottom bars) and flips light-icon appearance where the
     * platform supports it. Also paints edge-to-edge inset scrims on the decor
     * view so bars match on Android 15+ where window bar colors are ignored.
     * Pre-M light bars fall back to dark bar colors for icon contrast; the
     * nav bar falls back to onSurface between API 23 and 26 where dark nav
     * icons are not renderable. Pure runtime calls: no overlay APK/XML/dex.
     */
    public static void applySystemBars(Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return;
        try {
            String pluginId = appliedBaseId(activity);
            boolean lightBars = isLightBars(activity, pluginId);
            int fallbackSurface = MaterialColors.getColor(activity,
                    com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
            int barColor = MaterialColors.getColor(activity,
                    com.google.android.material.R.attr.colorSurfaceContainer, fallbackSurface);
            int statusBarColor = packColor(activity, "status_bar", barColor);
            // Light navigation icons are only renderable on API 26+ (flag) and
            // reliably on 27+; below that a surface-colored bar shows white
            // icons on white, so use a dark bar to keep the buttons visible.
            boolean lightNavSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1;
            int navBarColor = (lightBars && !lightNavSupported)
                    ? MaterialColors.getColor(activity,
                            com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
                    : packColor(activity, "nav_bar", barColor);
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M && lightBars) {
                // Old devices can't render dark status bar icons; use a dark
                // bar so icons stay visible.
                int darkBar = MaterialColors.getColor(activity,
                        android.R.attr.colorPrimary, barColor);
                statusBarColor = darkBar;
                navBarColor = darkBar;
            }
            android.view.Window window = activity.getWindow();
            window.setStatusBarColor(statusBarColor);
            window.setNavigationBarColor(navBarColor);
            applySystemBarScrimColors(window, statusBarColor, navBarColor);
            WindowInsetsControllerCompat controller =
                    WindowCompat.getInsetsController(window, window.getDecorView());
            controller.setAppearanceLightStatusBars(lightBars);
            controller.setAppearanceLightNavigationBars(lightBars && lightNavSupported);
        } catch (Exception ignored) {
        }
    }

    /**
     * Paints the window background with the active {@code colorSurface} so
     * runtime theme overlays and in-place refreshes do not leak a stale
     * dynamic wallpaper background behind views. Translucent windows are skipped.
     */
    public static void applyWindowBackground(Activity activity) {
        if (activity == null) return;
        android.view.Window window = activity.getWindow();
        if (window == null) return;
        android.content.res.TypedArray ta = activity.obtainStyledAttributes(
                new int[]{android.R.attr.windowIsTranslucent});
        try {
            if (ta.getBoolean(0, false)) return;
        } finally {
            ta.recycle();
        }
        try {
            int surface = MaterialColors.getColor(
                    activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
            if (surface != Color.TRANSPARENT) {
                window.setBackgroundDrawable(new ColorDrawable(surface));
            }
        } catch (Exception ignored) {
        }
    }

    /** Updates the height of edge-to-edge system bar scrims from current insets. */
    public static void updateSystemBarScrimInsets(Activity activity, int topPx, int bottomPx) {
        if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return;
        }
        try {
            android.view.Window window = activity.getWindow();
            if (window == null) return;
            android.view.ViewGroup decor = (android.view.ViewGroup) window.getDecorView();
            setScrimHeight(decor, TAG_STATUS_BAR_SCRIM, Gravity.TOP, topPx);
            setScrimHeight(decor, TAG_NAV_BAR_SCRIM, Gravity.BOTTOM, bottomPx);
        } catch (Exception ignored) {
        }
    }

    private static void applySystemBarScrimColors(android.view.Window window,
                                                  int statusBarColor, int navBarColor) {
        if (window == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return;
        }
        android.view.ViewGroup decor = (android.view.ViewGroup) window.getDecorView();
        ensureScrim(decor, TAG_STATUS_BAR_SCRIM, Gravity.TOP).setBackgroundColor(statusBarColor);
        ensureScrim(decor, TAG_NAV_BAR_SCRIM, Gravity.BOTTOM).setBackgroundColor(navBarColor);
    }

    private static View ensureScrim(android.view.ViewGroup decor, String tag, int gravity) {
        View existing = decor.findViewWithTag(tag);
        if (existing != null) return existing;
        View scrim = new View(decor.getContext());
        scrim.setTag(tag);
        scrim.setClickable(false);
        scrim.setFocusable(false);
        scrim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, gravity);
        decor.addView(scrim, lp);
        return scrim;
    }

    private static void setScrimHeight(android.view.ViewGroup decor, String tag,
                                       int gravity, int heightPx) {
        int clamped = Math.max(0, heightPx);
        View scrim = decor.findViewWithTag(tag);
        if (scrim == null) {
            if (clamped == 0) return;
            scrim = ensureScrim(decor, tag, gravity);
        }
        android.view.ViewGroup.LayoutParams lp = scrim.getLayoutParams();
        if (lp != null && lp.height != clamped) {
            lp.height = clamped;
            scrim.setLayoutParams(lp);
        }
        scrim.setVisibility(clamped > 0 ? View.VISIBLE : View.GONE);
    }

    /** Light system-bar icons only when the resolved base theme is light. */
    private static boolean isLightBars(Context context, String pluginId) {
        if (pluginId == null || BuiltInThemes.SYSTEM_DEFAULT_ID.equals(pluginId)) {
            return (context.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK)
                    != Configuration.UI_MODE_NIGHT_YES;
        }
        return BuiltInThemes.LIGHT_ID.equals(pluginId);
    }

    /** True when the resolved theme (including ThemePacks and System night mode) is dark or black. */
    public static boolean isDarkTheme(Context context) {
        if (context == null) return true;
        return !isLightBars(context, appliedBaseId(context));
    }

    // ---------- plugin theme extras ----------

    /** Material 3 attr per allowlisted M3 token (fallback resolution for
     *  built-ins and for tokens a pack did not specify). */
    private static final Map<String, Integer> M3_ATTRS = m3Attrs();

    private static Map<String, Integer> m3Attrs() {
        Map<String, Integer> attrs = new LinkedHashMap<>();
        attrs.put("colorPrimary", com.google.android.material.R.attr.colorPrimary);
        attrs.put("colorOnPrimary", com.google.android.material.R.attr.colorOnPrimary);
        attrs.put("colorPrimaryContainer", com.google.android.material.R.attr.colorPrimaryContainer);
        attrs.put("colorOnPrimaryContainer", com.google.android.material.R.attr.colorOnPrimaryContainer);
        attrs.put("colorSecondary", com.google.android.material.R.attr.colorSecondary);
        attrs.put("colorOnSecondary", com.google.android.material.R.attr.colorOnSecondary);
        attrs.put("colorSecondaryContainer", com.google.android.material.R.attr.colorSecondaryContainer);
        attrs.put("colorOnSecondaryContainer", com.google.android.material.R.attr.colorOnSecondaryContainer);
        attrs.put("colorTertiary", com.google.android.material.R.attr.colorTertiary);
        attrs.put("colorOnTertiary", com.google.android.material.R.attr.colorOnTertiary);
        attrs.put("colorTertiaryContainer", com.google.android.material.R.attr.colorTertiaryContainer);
        attrs.put("colorOnTertiaryContainer", com.google.android.material.R.attr.colorOnTertiaryContainer);
        attrs.put("colorErrorContainer", com.google.android.material.R.attr.colorErrorContainer);
        attrs.put("colorOnErrorContainer", com.google.android.material.R.attr.colorOnErrorContainer);
        attrs.put("colorSurfaceInverse", com.google.android.material.R.attr.colorSurfaceInverse);
        attrs.put("colorOnSurfaceInverse", com.google.android.material.R.attr.colorOnSurfaceInverse);
        attrs.put("colorPrimaryInverse", com.google.android.material.R.attr.colorPrimaryInverse);
        attrs.put("colorSurfaceDim", com.google.android.material.R.attr.colorSurfaceDim);
        attrs.put("colorSurfaceBright", com.google.android.material.R.attr.colorSurfaceBright);
        attrs.put("colorError", com.google.android.material.R.attr.colorError);
        attrs.put("colorOnError", com.google.android.material.R.attr.colorOnError);
        attrs.put("colorOutline", com.google.android.material.R.attr.colorOutline);
        attrs.put("colorOutlineVariant", com.google.android.material.R.attr.colorOutlineVariant);
        attrs.put("colorSurface", com.google.android.material.R.attr.colorSurface);
        attrs.put("colorOnSurface", com.google.android.material.R.attr.colorOnSurface);
        attrs.put("colorSurfaceVariant", com.google.android.material.R.attr.colorSurfaceVariant);
        attrs.put("colorOnSurfaceVariant", com.google.android.material.R.attr.colorOnSurfaceVariant);
        attrs.put("colorSurfaceContainerLowest", com.google.android.material.R.attr.colorSurfaceContainerLowest);
        attrs.put("colorSurfaceContainerLow", com.google.android.material.R.attr.colorSurfaceContainerLow);
        attrs.put("colorSurfaceContainer", com.google.android.material.R.attr.colorSurfaceContainer);
        attrs.put("colorSurfaceContainerHigh", com.google.android.material.R.attr.colorSurfaceContainerHigh);
        attrs.put("colorSurfaceContainerHighest", com.google.android.material.R.attr.colorSurfaceContainerHighest);
        return attrs;
    }

    /** Fallback resolution for app tokens the pack (or a built-in) omits. */
    private static Integer appTokenFallback(Context themed, String token) {
        switch (token) {
            case "wallpaper_scrim":
                return 0x66000000;
            case "folder_icon_bg":
            case "file_icon_bg":
                return attrColor(themed, com.google.android.material.R.attr.colorSecondaryContainer);
            case "list_highlight":
                return attrColor(themed, com.google.android.material.R.attr.colorSurfaceContainerHigh);
            case "nav_bar":
            case "status_bar":
            case "editor_background":
            case "editor_gutter":
                return attrColor(themed, com.google.android.material.R.attr.colorSurface);
            case "editor_text":
                return attrColor(themed, com.google.android.material.R.attr.colorOnSurface);
            case "editor_line_number":
            case "editor_line_number_current":
                return attrColor(themed, com.google.android.material.R.attr.colorOnSurfaceVariant);
            case "editor_selection":
                return attrColor(themed, com.google.android.material.R.attr.colorSecondaryContainer);
            case "editor_current_line":
                return attrColor(themed, com.google.android.material.R.attr.colorSurfaceContainerHigh);
            case "editor_match_highlight":
                return attrColor(themed, com.google.android.material.R.attr.colorPrimaryContainer);
            default:
                return null;
        }
    }

    private static int attrColor(Context context, int attr) {
        try {
            return MaterialColors.getColor(context, attr, Color.TRANSPARENT);
        } catch (Exception e) {
            return Color.TRANSPARENT;
        }
    }

    /**
     * Publishes the active theme to a plugin invocation as bounded
     * primitives only, attached via {@link PluginTheme#putThemeExtras} with
     * the {@link io.github.abdurazaaqmohammed.plugins.ipc.PluginContracts}
     * theme extras: theme id (resolved base id), dark flag, accent ARGB
     * (present when non-zero) and the palette Bundle — every allowlisted
     * {@link ThemePackContracts#COLOR_TOKENS} name resolved to an ARGB int
     * (pack token, else the caller's actual themed Material attrs for
     * built-ins, else a sensible token fallback). Editor syntax colors are
     * NOT in the palette (host editor consumes
     * {@link #editorSyntax(Context)}); no wallpaper/preview file paths, no
     * provider or package names cross this boundary.
     */
    public static void applyPluginThemeExtras(Context context, Intent intent) {
        if (intent == null) return;
        try {
            Context app = context == null ? null : context.getApplicationContext();
            if (app == null) return;
            if (sAppContext == null) sAppContext = app;
            ThemePacks.Snapshot pack = ThemePacks.active(app);
            String baseId = appliedBaseId(app);
            String id = pack == null ? baseId : pack.packageName + "/" + pack.id;
            boolean dark;
            if (pack != null && pack.dark != null) {
                dark = pack.dark;
            } else if (BuiltInThemes.DARK_ID.equals(baseId)
                    || BuiltInThemes.BLACK_ID.equals(baseId)) {
                dark = true;
            } else if (BuiltInThemes.LIGHT_ID.equals(baseId)) {
                dark = false;
            } else {
                dark = (app.getResources().getConfiguration().uiMode
                        & Configuration.UI_MODE_NIGHT_MASK)
                        == Configuration.UI_MODE_NIGHT_YES;
            }
            Map<String, Integer> effective = effectivePalette(app);
            Integer primary = effective.get("colorPrimary");
            if (primary == null) primary = effective.get("colorAccent");
            int accent = primary == null ? 0 : primary;

            Bundle palette = new Bundle();
            Context themed = resolvePaletteContext(app, context);
            for (String token : ThemePackContracts.COLOR_TOKENS) {
                Integer color = effective.get(token);
                if (color == null) {
                    Integer attr = M3_ATTRS.get(token);
                    if (attr != null) color = attrColor(themed, attr);
                    else color = appTokenFallback(themed, token);
                }
                if (color != null) palette.putInt(token, color);
            }
            PluginTheme.putThemeExtras(intent, id, dark, accent != 0, accent,
                    palette);
        } catch (Exception ignored) {
        }
    }

    /** Return a themed context for an overlay window. */
    public static Context overlayContext(Context caller) {
        if (caller == null) return null;
        Context app = caller.getApplicationContext();
        if (app == null) app = caller;
        return resolvePaletteContext(app, caller);
    }

    /**
     * Context whose Material attrs reflect the applied theme: the caller's
     * own (an Activity after applySaved/applyAccent already carries the
     * pack resource overrides), or a wrapper of the current base style that
     * applies the persisted pack palette and accent for non-activity
     * callers. The wrapper holds only the application context.
     */
    private static Context resolvePaletteContext(Context app, Context caller) {
        if (caller instanceof Activity) return caller;
        try {
            ContextThemeWrapper wrapper =
                    new ContextThemeWrapper(app, currentStyleRes(app));
            Map<String, Integer> palette = effectivePalette(app);
            Integer primary = palette.get("colorPrimary");
            if (primary == null) primary = palette.get("colorAccent");
            if (primary == null) {
                ThemePacks.Snapshot pack = ThemePacks.active(app);
                if (pack != null) primary = pack.accent;
            }
            if (ThemePackPalette.apply(wrapper, palette, primary)) {
                return wrapper;
            }
            if (primary != null && primary != 0) {
                int overlay = AccentOverlays.RES[closestPresetIndex(primary)][
                        isDarkTheme(app) ? 1 : 0];
                if (overlay != 0) wrapper.getTheme().applyStyle(overlay, true);
            }
            // Overlay windows and popups keep Pure Black surfaces too.
            if (isPureBlackTheme(app)
                    && AccentOverlays.PURE_BLACK_SURFACES != 0) {
                wrapper.getTheme().applyStyle(AccentOverlays.PURE_BLACK_SURFACES, true);
            }
            return wrapper;
        } catch (Exception e) {
            return app;
        }
    }

    /** The user's accent pref as ARGB, or 0 when following material color. */
    private static int resolveUserAccent(Context context) {
        try {
            String mode = ServiceLocator.get().appSettingsPrefs()
                    .getString(ACCENT_PREF_KEY, null);
            if (mode == null || mode.isEmpty() || "follow".equals(mode)
                    || ACCENT_MONOCHROME.equalsIgnoreCase(mode)) return 0;
            if (mode.startsWith("preset:")) return presetArgb(mode.substring("preset:".length()));
            if ("custom".equals(mode)) {
                return ServiceLocator.get().appSettingsPrefs()
                        .getInt(ACCENT_CUSTOM_PREF_KEY, 0);
            }
            return presetArgb(mode);
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Stores the accent selection and refreshes the UI.
     * Rebuilds the saved palette from the active pack before adding accent roles.
     * Follow restores the pack palette without stale accent roles.
     * Activities without a pack use the static accent overlay.
     */
    public static void applyAccentToPalette(Context context, String mode, int customArgb) {
        applyAccentToPalette(context, mode, customArgb, getMonetStyle(context));
    }

    /**
     * Stores the accent selection and Monet style, rebuilds the saved palette,
     * and notifies listeners so active screens and pinned shortcuts update.
     */
    public static void applyAccentToPalette(
            Context context, String mode, int customArgb, String monetStyle) {
        if (context == null) return;
        String normalized = (mode == null || mode.isEmpty() || "follow".equals(mode))
                ? null : mode;
        boolean dynamicSupported = ThemePackPalette.supportsDynamicPalette();
        String resolvedStyle = !dynamicSupported ? MonetPalette.STYLE_TONAL
                : (monetStyle == null ? getMonetStyle(context) : MonetPalette.normalizeStyle(monetStyle));
        try {
            AppSettingsPrefsPort prefs = ServiceLocator.get().appSettingsPrefs();
            if (normalized == null) {
                prefs.remove(ACCENT_PREF_KEY);
            } else {
                prefs.putString(ACCENT_PREF_KEY, normalized);
            }
            if (monetStyle != null && dynamicSupported) {
                prefs.putString(ACCENT_STYLE_PREF_KEY, resolvedStyle);
            }
            if ("custom".equals(normalized)) prefs.putInt(ACCENT_CUSTOM_PREF_KEY, customArgb);
        } catch (Exception ignored) {
        }
        Map<String, Integer> colors = themePalette(context);
        if (ACCENT_MONOCHROME.equalsIgnoreCase(normalized)) {
            colors.putAll(MonetPalette.generateMonochrome(isDarkTheme(context)));
        } else {
            int seed = effectiveSeedForApi("custom".equals(normalized) ? customArgb
                    : normalized == null ? 0 : presetArgb(normalized.startsWith("preset:")
                            ? normalized.substring("preset:".length()) : normalized));
            if (seed != 0) {
                colors.putAll(MonetPalette.generate(seed, isDarkTheme(context), resolvedStyle));
            }
        }
        // Pure Black recolors the accent roles only; surfaces stay black.
        if (isPureBlackTheme(context)) {
            forcePureBlackSurfaces(colors);
        }
        savePalette(context, colors);
        reload(context);
    }

    /**
     * Creation path, called by BaseActivity BEFORE super.onCreate(): base
     * style + per-activity night mode (delegate.setLocalNightMode, avoiding
     * the process-global setDefaultNightMode) + plugin hook.
     *
     * <p>Do NOT call this after the activity was created: delegate
     * setLocalNightMode performs AppCompat's day-night handling and WILL
     * recreate a live activity, bypassing any onThemeChanged() override.
     * For refreshes of a live screen use {@link #applyInPlace(Activity)}.
     */
    public static void applySaved(Activity activity) {
        if (sAppContext == null) {
            try {
                sAppContext = activity.getApplicationContext();
            } catch (Exception ignored) {
            }
        }
        if (!sLauncherIconSynced && sAppContext != null) {
            syncLauncherIcon(sAppContext, ThemePacks.active(sAppContext));
        }
        ensureBuiltIns();
        ThemePlugin plugin = resolvePlugin(activity);
        if (plugin == null) return;
        try {
            activity.setTheme(plugin.styleRes());
        } catch (Exception ignored) {
        }
        try {
            if (activity instanceof androidx.appcompat.app.AppCompatActivity) {
                ((androidx.appcompat.app.AppCompatActivity) activity).getDelegate()
                        .setLocalNightMode(plugin.nightMode());
            }
        } catch (Exception ignored) {
        }
        try {
            activity.getTheme().applyStyle(R.style.ThemeOverlay_MPManager_Defaults, false);
        } catch (Exception ignored) {
        }
        try {
            plugin.apply(activity);
        } catch (Exception ignored) {
        }
    }

    private static ThemePlugin resolvePlugin(Activity activity) {
        ensureBuiltIns();
        synchronized (ThemeRegistry.class) {
            ThemePlugin plugin = PLUGINS.get(appliedBaseId(activity));
            if (plugin == null && !PLUGINS.isEmpty()) {
                plugin = PLUGINS.values().iterator().next();
            }
            return plugin;
        }
    }

    /** Restyles a live editor without asking AppCompat to recreate its activity. */
    public static void applyInPlace(Activity activity) {
        try {
            if (sAppContext == null) sAppContext = activity.getApplicationContext();
        } catch (Exception ignored) {
        }
        applyNightModeInPlace(activity);
        ThemePlugin plugin = resolvePlugin(activity);
        if (plugin != null) {
            try {
                Resources.Theme base = activity.getResources().newTheme();
                base.applyStyle(plugin.styleRes(), true);
                activity.getTheme().setTo(base);
            } catch (Exception ignored) {
            }
            try {
                activity.getTheme().applyStyle(R.style.ThemeOverlay_MPManager_Defaults, false);
            } catch (Exception ignored) {
            }
            try {
                plugin.apply(activity);
            } catch (Exception ignored) {
            }
        }
        try {
            applyAccent(activity);
        } catch (Exception ignored) {
        }
        try {
            applySystemBars(activity);
        } catch (Exception ignored) {
        }
        try {
            applyWindowBackground(activity);
        } catch (Exception ignored) {
        }
        try {
            applyActivityBackground(activity);
        } catch (Exception ignored) {
        }
    }

    /** Update this activity's resources without delegate-driven recreation. */
    @SuppressWarnings("deprecation")
    private static void applyNightModeInPlace(Activity activity) {
        try {
            Resources res = activity.getResources();
            Configuration current = res.getConfiguration();
            int target;
            int mode = modeFor(activity, appliedBaseId(activity));
            ThemePacks.Snapshot pack = ThemePacks.active(activity);
            if (pack != null && pack.dark != null) {
                target = pack.dark ? Configuration.UI_MODE_NIGHT_YES
                        : Configuration.UI_MODE_NIGHT_NO;
            } else if (mode == AppCompatDelegate.MODE_NIGHT_YES) {
                target = Configuration.UI_MODE_NIGHT_YES;
            } else if (mode == AppCompatDelegate.MODE_NIGHT_NO) {
                target = Configuration.UI_MODE_NIGHT_NO;
            } else {
                // Follow system: read the app-level configuration.
                Context app = sAppContext != null
                        ? sAppContext : activity.getApplicationContext();
                target = app.getResources().getConfiguration().uiMode
                        & Configuration.UI_MODE_NIGHT_MASK;
            }
            if ((current.uiMode & Configuration.UI_MODE_NIGHT_MASK) == target) return;
            Configuration configuration = new Configuration(current);
            configuration.uiMode = (configuration.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                    | target;
            res.updateConfiguration(configuration, res.getDisplayMetrics());
        } catch (Exception ignored) {
        }
    }

    private static void ensureBuiltIns() {
        if (builtInsLoaded) return;
        builtInsLoaded = true;
        try {
            BuiltInThemes.registerAll();
        } catch (Exception ignored) {
        }
    }
}
