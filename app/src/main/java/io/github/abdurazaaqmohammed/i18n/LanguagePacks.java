package io.github.abdurazaaqmohammed.i18n;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.Looper;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import io.github.abdurazaaqmohammed.MPManager.BuildConfig;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Loads and downloads data-only language packs from the project repository.
 *
 * <p>The APK contains English resources only. A selected non-English locale
 * uses a JSON pack stored in app-private storage. The pack URL uses HTTPS and
 * fixed hosts. Pack data never runs as code.
 */
public final class LanguagePacks {

    public static final String PACK_BASE_URL =
            "https://raw.githubusercontent.com/AbdurazaaqMohammed/MP-Manager/main/language-packs/";
    private static final String FALLBACK_BASE_URL =
            "https://cdn.jsdelivr.net/gh/AbdurazaaqMohammed/MP-Manager@main/language-packs/";
    private static final String FASTLY_FALLBACK_BASE_URL =
            "https://fastly.jsdelivr.net/gh/AbdurazaaqMohammed/MP-Manager@main/language-packs/";
    private static final long MAX_PACK_BYTES = 2L * 1024L * 1024L;
    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 15000;
    private static final long AUTO_RETRY_COOLDOWN_MS = 15000L;
    /** How often an installed pack is checked against the published file. */
    private static final long PACK_REFRESH_INTERVAL_MS = 24L * 60L * 60L * 1000L;
    private static final String PREFS_NAME = "language_packs";
    private static final String PREF_CHECKED_AT = "checked_at_";
    private static final String PREF_ETAG = "etag_";

    private static final Map<String, String> TAG_TO_PACK = new HashMap<>();
    private static final String[] PACK_LOCALES = {
            "ar", "de", "es", "fa", "fr", "hi", "in", "it", "ja", "ko", "pt",
            "ru", "th", "tr", "vi", "zh-rCN"
    };

    static {
        TAG_TO_PACK.put("ar", "ar");
        TAG_TO_PACK.put("de", "de");
        TAG_TO_PACK.put("es", "es");
        TAG_TO_PACK.put("fa", "fa");
        TAG_TO_PACK.put("fr", "fr");
        TAG_TO_PACK.put("hi", "hi");
        TAG_TO_PACK.put("id", "in");
        TAG_TO_PACK.put("it", "it");
        TAG_TO_PACK.put("ja", "ja");
        TAG_TO_PACK.put("ko", "ko");
        TAG_TO_PACK.put("pt", "pt");
        TAG_TO_PACK.put("ru", "ru");
        TAG_TO_PACK.put("th", "th");
        TAG_TO_PACK.put("tr", "tr");
        TAG_TO_PACK.put("vi", "vi");
        // Every zh tag normalizes to zh-CN, including Traditional Chinese,
        // which uses the Simplified Chinese pack.
        TAG_TO_PACK.put("zh-CN", "zh-rCN");
    }

    public interface DownloadCallback {
        void onResult(boolean success);
    }

    /** One pack fetch: {@code data} is null when the server said not modified. */
    private static final class Fetched {
        final byte[] data;
        final String etag;

        Fetched(byte[] data, String etag) {
            this.data = data;
            this.etag = etag;
        }
    }

    private static final class CachedPack {
        final long length;
        final long modified;
        final LanguagePack pack;

        CachedPack(long length, long modified, LanguagePack pack) {
            this.length = length;
            this.modified = modified;
            this.pack = pack;
        }
    }

    private static final Map<String, CachedPack> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, List<DownloadCallback>> IN_FLIGHT = new HashMap<>();
    private static final Object DOWNLOAD_LOCK = new Object();

    private static volatile LanguagePack activePack;
    private static volatile String activeTag;
    private static volatile String activePackName;
    private static volatile Locale activeLocale = Locale.ENGLISH;
    private static volatile int generation;
    private static long lastAutoAttemptMs;
    private static volatile WeakReference<Activity> foregroundActivity;

    private LanguagePacks() {
    }

    /** Normalize a language tag to the app's supported tag, or null for English. */
    public static String normalizeTag(String raw) {
        if (raw == null) return null;
        String tag = raw.trim().replace('_', '-');
        if (tag.isEmpty()) return null;
        String lower = tag.toLowerCase(Locale.ROOT);
        int dash = lower.indexOf('-');
        String primary = dash < 0 ? lower : lower.substring(0, dash);
        if ("zh".equals(primary)) {
            // Traditional Chinese tags use the Simplified Chinese pack.
            return "zh-CN";
        }
        if (lower.equals("in") || lower.startsWith("in-")
                || lower.equals("id") || lower.startsWith("id-")) {
            return "id";
        }
        if ("en".equals(primary)) return null;
        return TAG_TO_PACK.containsKey(primary) ? primary : null;
    }

    public static String packNameForTag(String raw) {
        String tag = normalizeTag(raw);
        return tag == null ? null : TAG_TO_PACK.get(tag);
    }

    /** Map a pack locale or alias to its canonical pack name, or null when unsupported. */
    public static String normalizePackName(String raw) {
        if (raw == null) return null;
        String value = raw.trim().replace('_', '-');
        if (value.isEmpty()) return null;
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.equals("zh-cn") || lower.equals("zh-rcn") || lower.equals("zh-hans")
                || lower.equals("zh-hans-cn")) {
            return "zh-rCN";
        }
        if (lower.equals("id") || lower.equals("in")) return "in";
        for (String pack : PACK_LOCALES) {
            if (pack.equalsIgnoreCase(value)) return pack;
        }
        return null;
    }

    public static String tagForPackName(String packName) {
        if (packName == null) return null;
        if ("zh-rCN".equals(packName)) return "zh-CN";
        for (Map.Entry<String, String> entry : TAG_TO_PACK.entrySet()) {
            if (entry.getValue().equals(packName)) return entry.getKey();
        }
        return null;
    }

    private static File customMarker(Context context, String packName) {
        return new File(packsDir(context), packName + ".custom");
    }

    public static boolean isCustomPack(Context context, String packName) {
        if (context == null || packName == null) return false;
        return customMarker(context, packName).isFile();
    }

    private static void setCustomPack(Context context, String packName, boolean custom) {
        File marker = customMarker(context, packName);
        if (custom) {
            try {
                if (!marker.exists()) marker.createNewFile();
            } catch (IOException ignored) {
            }
        } else if (marker.exists()) {
            //noinspection ResultOfMethodCallIgnored
            marker.delete();
        }
    }

    /** Canonical pack name when the given tag has a user-imported pack, or null. */
    public static String customPackForTag(Context context, String rawTag) {
        String tag = normalizeTag(rawTag);
        if (tag == null) return null;
        String pack = TAG_TO_PACK.get(tag);
        return pack != null && isCustomPack(context, pack) ? pack : null;
    }

    public static boolean isEnglish(String raw) {
        if (raw == null) return true;
        String tag = raw.trim().toLowerCase(Locale.ROOT);
        return tag.equals("en") || tag.startsWith("en-") || tag.startsWith("en_");
    }

    public static String systemLocaleTag() {
        try {
            Configuration cfg = Resources.getSystem().getConfiguration();
            Locale locale = cfg.getLocales().isEmpty()
                    ? Locale.getDefault() : cfg.getLocales().get(0);
            return locale.toLanguageTag();
        } catch (RuntimeException e) {
            return Locale.getDefault().toLanguageTag();
        }
    }

    /** Active app locale tag, or null for English. */
    public static String activeTag(Context context) {
        try {
            LocaleListCompat locales = AppCompatDelegate.getApplicationLocales();
            if (!locales.isEmpty()) {
                String first = locales.toLanguageTags().split(",")[0];
                if (isEnglish(first)) return null;
                return normalizeTag(first);
            }
        } catch (RuntimeException ignored) {
        }
        return normalizeTag(systemLocaleTag());
    }

    public static File packsDir(Context context) {
        File dir = io.github.abdurazaaqmohammed.util.misc.AddonsDir.migrateDir(context, "languages", new File(context.getFilesDir(), "language-packs"));
        if (!dir.isDirectory()) dir.mkdirs();
        return dir;
    }

    public static File packFile(Context context, String packName) {
        return new File(packsDir(context), packName + ".json");
    }

    /** Pack names of every locale pack that can be downloaded. */
    public static List<String> availablePackNames() {
        return List.of(PACK_LOCALES);
    }

    public static boolean isInstalled(Context context, String packName) {
        if (packName == null) return false;
        File file = packFile(context, packName);
        return file.isFile() && file.length() > 0;
    }

    public static boolean isPackReady(Context context, String packName) {
        return isInstalled(context, packName) && loadCached(context.getApplicationContext(), packName) != null;
    }

    public static boolean needsPack(Context context, String appTag) {
        String pack = packNameForTag(appTag);
        return pack != null && !isInstalled(context, pack);
    }

    /** Reload the active pack from storage when the locale or pack changed. */
    public static synchronized void sync(Context context) {
        Context app = context.getApplicationContext();
        String tag = activeTag(app);
        String packName = packNameForTag(tag);
        LanguagePack pack = null;
        if (packName != null) {
            CachedPack cached = loadCached(app, packName);
            if (cached != null) pack = cached.pack;
        }
        boolean packChanged = !Objects.equals(activePackName, packName);
        boolean changed = packChanged
                || activePack != pack
                || !Objects.equals(activeTag, tag);
        if (!changed) return;
        if (packChanged) {
            synchronized (LanguagePacks.class) {
                lastAutoAttemptMs = 0L;
            }
        }
        activePack = pack;
        activePackName = packName;
        activeTag = tag;
        activeLocale = tag == null ? Locale.ENGLISH : Locale.forLanguageTag(tag);
        generation++;
    }

    private static CachedPack loadCached(Context context, String packName) {
        File file = packFile(context, packName);
        if (!file.isFile() || file.length() <= 0 || file.length() > MAX_PACK_BYTES) {
            CACHE.remove(packName);
            return null;
        }
        long length = file.length();
        long modified = file.lastModified();
        CachedPack existing = CACHE.get(packName);
        if (existing != null && existing.length == length && existing.modified == modified) {
            return existing;
        }
        try {
            String json = readFile(file);
            LanguagePack pack = LanguagePack.parse(json);
            if (!packName.equals(normalizePackName(pack.locale()))) {
                CACHE.remove(packName);
                return null;
            }
            CachedPack fresh = new CachedPack(length, modified, pack);
            CACHE.put(packName, fresh);
            return fresh;
        } catch (Exception e) {
            CACHE.remove(packName);
            return null;
        }
    }

    private static String readFile(File file) throws IOException {
        try (InputStream input = new java.io.FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    public static LanguagePack activePack() {
        return activePack;
    }

    public static String activeLocaleTag() {
        return activeTag;
    }

    public static Locale activeLocale() {
        return activeLocale;
    }

    public static int generation() {
        return generation;
    }

    public static String translateString(String key) {
        LanguagePack pack = activePack;
        return pack == null ? null : pack.string(key);
    }

    public static String translatePlural(String key, int quantity) {
        LanguagePack pack = activePack;
        if (pack == null) return null;
        Map<String, String> forms = pack.pluralForms(key);
        if (forms == null || forms.isEmpty()) return null;
        String category = pluralCategory(activeLocale, quantity);
        String text = forms.get(category);
        if (text == null) text = forms.get("other");
        if (text == null) text = forms.get("one");
        return text;
    }

    private static String pluralCategory(Locale locale, int quantity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                return android.icu.text.PluralRules.forLocale(locale).select(quantity);
            } catch (RuntimeException ignored) {
            }
        }
        return quantity == 1 ? "one" : "other";
    }

    public static List<String> translateArray(String key) {
        LanguagePack pack = activePack;
        return pack == null ? null : pack.array(key);
    }

    /** Start a background pack download when the active locale needs one. */
    public static void ensureInitialized(Context context) {
        Context app = context.getApplicationContext();
        sync(app);
        String packName = activePackName;
        if (packName == null) return;
        // Never overwrite a user-imported pack with the published pack.
        if (isCustomPack(app, packName)) return;
        LanguagePack pack = activePack;
        boolean installed = isInstalled(app, packName);
        boolean stale = installed && (pack == null || pack.appVersionCode() < BuildConfig.VERSION_CODE);
        if (!installed || stale) {
            synchronized (LanguagePacks.class) {
                long now = android.os.SystemClock.elapsedRealtime();
                if (lastAutoAttemptMs != 0 && now - lastAutoAttemptMs < AUTO_RETRY_COOLDOWN_MS) return;
                lastAutoAttemptMs = now;
            }
            String tag = activeTag;
            downloadPack(app, tag, success -> {
                if (success) {
                    synchronized (LanguagePacks.class) {
                        lastAutoAttemptMs = 0L;
                    }
                    sync(app);
                    recreateForeground();
                }
            });
        } else {
            maybeRefreshPack(app, packName);
        }
    }

    /**
     * Check an installed pack against the published file at most once a day.
     * A pack update can ship without a new app version, so the app version
     * check alone would keep the old strings forever.
     */
    private static void maybeRefreshPack(Context app, String packName) {
        SharedPreferences prefs = prefs(app);
        long now = System.currentTimeMillis();
        if (!isRefreshDue(prefs.getLong(PREF_CHECKED_AT + packName, 0L), now)) return;
        prefs.edit().putLong(PREF_CHECKED_AT + packName, now).apply();
        String etag = prefs.getString(PREF_ETAG + packName, null);
        AppExecutors.io().execute(() -> {
            try {
                synchronized (DOWNLOAD_LOCK) {
                    if (IN_FLIGHT.containsKey(packName)) return;
                }
                Fetched fetched = fetchPack(packName, etag);
                rememberEtag(app, packName, fetched.etag);
                if (fetched.data == null) return;
                if (isCustomPack(app, packName)) return;
                File target = packFile(app, packName);
                if (target.isFile() && target.length() == fetched.data.length
                        && Arrays.equals(readBytes(target), fetched.data)) {
                    return;
                }
                installPack(app, packName, fetched.data);
                sync(app);
                recreateForeground();
            } catch (IOException | RuntimeException ignored) {
            }
        });
    }

    static boolean isRefreshDue(long checkedAtMs, long nowMs) {
        return checkedAtMs <= 0L || nowMs - checkedAtMs >= PACK_REFRESH_INTERVAL_MS;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static void rememberEtag(Context context, String packName, String etag) {
        if (etag == null) return;
        prefs(context).edit().putString(PREF_ETAG + packName, etag).apply();
    }

    private static byte[] readBytes(File file) throws IOException {
        try (InputStream input = new java.io.FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            return output.toByteArray();
        }
    }

    public static void registerActivity(Activity activity) {
        if (activity != null) foregroundActivity = new WeakReference<>(activity);
    }

    public static void unregisterActivity(Activity activity) {
        WeakReference<Activity> ref = foregroundActivity;
        if (ref != null && ref.get() == activity) foregroundActivity = null;
    }

    private static void recreateForeground() {
        AppExecutors.mainHandler().post(() -> {
            WeakReference<Activity> ref = foregroundActivity;
            Activity activity = ref == null ? null : ref.get();
            if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
                activity.recreate();
            }
        });
    }

    /** Download and install a pack. The callback runs on the main thread. */
    public static void downloadPack(Context context, String appTag, DownloadCallback callback) {
        Context app = context.getApplicationContext();
        String packName = packNameForTag(appTag);
        if (packName == null) {
            if (callback != null) AppExecutors.mainHandler().post(() -> callback.onResult(true));
            return;
        }
        boolean start = false;
        synchronized (DOWNLOAD_LOCK) {
            List<DownloadCallback> waiting = IN_FLIGHT.get(packName);
            if (waiting != null) {
                if (callback != null) waiting.add(callback);
                return;
            }
            waiting = new ArrayList<>();
            if (callback != null) waiting.add(callback);
            IN_FLIGHT.put(packName, waiting);
            start = true;
        }
        if (!start) return;
        AppExecutors.io().execute(() -> {
            boolean success = false;
            try {
                Fetched fetched = fetchPack(packName, null);
                installPack(app, packName, fetched.data);
                rememberEtag(app, packName, fetched.etag);
                setCustomPack(app, packName, false);
                sync(app);
                success = true;
            } catch (Exception ignored) {
            }
            List<DownloadCallback> waiting;
            synchronized (DOWNLOAD_LOCK) {
                waiting = IN_FLIGHT.remove(packName);
            }
            final boolean ok = success;
            Runnable notify = () -> {
                if (waiting != null) {
                    for (DownloadCallback cb : waiting) {
                        try {
                            cb.onResult(ok);
                        } catch (RuntimeException ignored) {
                        }
                    }
                }
            };
            if (Looper.myLooper() == Looper.getMainLooper()) notify.run();
            else AppExecutors.mainHandler().post(notify);
        });
    }

    private static Fetched fetchPack(String packName, String ifNoneMatch) throws IOException {
        IOException last = null;
        for (String base : new String[]{PACK_BASE_URL, FALLBACK_BASE_URL, FASTLY_FALLBACK_BASE_URL}) {
            try {
                Fetched fetched = fetchBytes(base + packName + ".json", ifNoneMatch);
                if (fetched.data == null) return fetched;
                LanguagePack pack = LanguagePack.parse(
                        new String(fetched.data, StandardCharsets.UTF_8));
                if (!packName.equals(pack.locale())) {
                    throw new IOException("Pack locale mismatch");
                }
                return fetched;
            } catch (IOException | RuntimeException e) {
                last = e instanceof IOException io ? io : new IOException(e.getMessage(), e);
                // A validator from one host is meaningless on another.
                ifNoneMatch = null;
            }
        }
        throw last == null ? new IOException("Language pack download failed") : last;
    }

    private static Fetched fetchBytes(String urlText, String ifNoneMatch) throws IOException {
        URL url = new URL(urlText);
        HttpURLConnection connection = null;
        try {
            for (int redirect = 0; redirect <= 5; redirect++) {
                if (!"https".equals(url.getProtocol())) {
                    throw new IOException("Language pack download requires HTTPS");
                }
                connection = (HttpURLConnection) url.openConnection();
                connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
                connection.setReadTimeout(READ_TIMEOUT_MS);
                connection.setInstanceFollowRedirects(false);
                connection.setUseCaches(false);
                connection.setRequestProperty("Accept-Encoding", "identity");
                if (ifNoneMatch != null) {
                    connection.setRequestProperty("If-None-Match", ifNoneMatch);
                }
                int status = connection.getResponseCode();
                if (status == HttpURLConnection.HTTP_NOT_MODIFIED) {
                    return new Fetched(null, connection.getHeaderField("ETag"));
                }
                if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                    String location = connection.getHeaderField("Location");
                    connection.disconnect();
                    if (location == null || redirect == 5) {
                        throw new IOException("Too many language pack redirects");
                    }
                    url = new URL(url, location);
                    continue;
                }
                if (status != 200) {
                    throw new IOException("Language pack server returned HTTP " + status);
                }
                break;
            }
            long declared = connection.getContentLength();
            if (declared > MAX_PACK_BYTES) {
                throw new IOException("Language pack is too large");
            }
            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[16384];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                    if (output.size() > MAX_PACK_BYTES) {
                        throw new IOException("Language pack is too large");
                    }
                }
                return new Fetched(output.toByteArray(), connection.getHeaderField("ETag"));
            }
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static void installPack(Context context, String packName, byte[] data) throws IOException {
        File dir = packsDir(context);
        File temp = new File(dir, packName + ".json.part");
        File target = new File(dir, packName + ".json");
        try (FileOutputStream output = new FileOutputStream(temp)) {
            output.write(data);
        }
        if (!temp.renameTo(target)) {
            if (target.exists() && !target.delete()) {
                temp.delete();
                throw new IOException("Cannot replace language pack");
            }
            if (!temp.renameTo(target)) {
                temp.delete();
                throw new IOException("Cannot install language pack");
            }
        }
        CACHE.remove(packName);
    }

    /**
     * Import a user-supplied pack file. The file must be a valid format 1
     * pack for a supported locale. The app marks the pack as custom so an
     * automatic update does not replace the user translations.
     */
    public static String importPack(Context context, File file) throws IOException {
        if (context == null) throw new IOException("No context");
        if (file == null || !file.isFile()) throw new IOException("Language pack file not found");
        if (file.length() > MAX_PACK_BYTES) throw new IOException("Language pack is larger than 2 MB");
        byte[] data;
        try (InputStream input = new java.io.FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
                if (output.size() > MAX_PACK_BYTES) {
                    throw new IOException("Language pack is larger than 2 MB");
                }
            }
            data = output.toByteArray();
        }
        return importPack(context, data);
    }

    public static String importPack(Context context, byte[] data) throws IOException {
        if (context == null) throw new IOException("No context");
        if (data == null || data.length == 0) throw new IOException("Language pack file is empty");
        if (data.length > MAX_PACK_BYTES) throw new IOException("Language pack is larger than 2 MB");
        String json = new String(data, StandardCharsets.UTF_8);
        if (!json.isEmpty() && json.charAt(0) == '\uFEFF') json = json.substring(1);
        LanguagePack pack;
        try {
            pack = LanguagePack.parse(json);
        } catch (RuntimeException e) {
            throw new IOException("Invalid language pack: " + e.getMessage(), e);
        }
        String packName = normalizePackName(pack.locale());
        if (packName == null) {
            throw new IOException("Unsupported language pack locale: " + pack.locale());
        }
        if (pack.entryCount() == 0) {
            throw new IOException("Language pack has no translations");
        }
        Context app = context.getApplicationContext();
        installPack(app, packName, data);
        setCustomPack(app, packName, true);
        sync(app);
        return packName;
    }

    public static void clearCache(String packName) {
        if (packName == null) return;
        CACHE.remove(packName);
    }

    /** Remove a user-imported pack and fall back to official or bundled text. */
    public static boolean removeCustomPack(Context context, String packName) {
        if (context == null || packName == null) return false;
        Context app = context.getApplicationContext();
        if (!isCustomPack(app, packName)) return false;
        File file = packFile(app, packName);
        boolean deleted = !file.exists() || file.delete();
        setCustomPack(app, packName, false);
        CACHE.remove(packName);
        sync(app);
        return deleted;
    }
}
