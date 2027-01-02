package io.github.abdu.i18n;

// Split from LanguagePacks.java. Download, install, and refresh logic for language packs.

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Looper;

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
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.github.abdu.util.misc.AppExecutors;

import static io.github.abdu.i18n.LanguagePacks.CACHE;
import static io.github.abdu.i18n.LanguagePacks.MAX_PACK_BYTES;
import static io.github.abdu.i18n.LanguagePacks.PACK_REFRESH_INTERVAL_MS;
import static io.github.abdu.i18n.LanguagePacks.isCustomPack;
import static io.github.abdu.i18n.LanguagePacks.isRefreshDue;
import static io.github.abdu.i18n.LanguagePacks.packFile;
import static io.github.abdu.i18n.LanguagePacks.packNameForTag;
import static io.github.abdu.i18n.LanguagePacks.packsDir;
import static io.github.abdu.i18n.LanguagePacks.sync;

import io.github.abdu.i18n.LanguagePacks.DownloadCallback;

final class LanguagePacksDownloadOps {

    public static final String PACK_BASE_URL =
            "https://raw.githubusercontent.com/AbdurazaaqMohammed/MP-Manager/main/language-packs/";
    private static final String FALLBACK_BASE_URL =
            "https://cdn.jsdelivr.net/gh/AbdurazaaqMohammed/MP-Manager@main/language-packs/";
    private static final String FASTLY_FALLBACK_BASE_URL =
            "https://fastly.jsdelivr.net/gh/AbdurazaaqMohammed/MP-Manager@main/language-packs/";
    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 15000;
    private static final String PREFS_NAME = "language_packs";
    private static final String PREF_CHECKED_AT = "checked_at_";
    private static final String PREF_ETAG = "etag_";

    /** One pack fetch: {@code data} is null when the server said not modified. */
    private static final class Fetched {
        final byte[] data;
        final String etag;

        Fetched(byte[] data, String etag) {
            this.data = data;
            this.etag = etag;
        }
    }

    private static final Map<String, List<DownloadCallback>> IN_FLIGHT = new HashMap<>();
    private static final Object DOWNLOAD_LOCK = new Object();
    private static volatile WeakReference<Activity> foregroundActivity;

    private LanguagePacksDownloadOps() {
    }

    public static File customMarker(Context context, String packName) {
        return new File(packsDir(context), packName + ".custom");
    }

    public static void setCustomPack(Context context, String packName, boolean custom) {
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

    public static void maybeRefreshPack(Context app, String packName) {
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

    public static void recreateForeground() {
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

    public static void installPack(Context context, String packName, byte[] data) throws IOException {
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
}