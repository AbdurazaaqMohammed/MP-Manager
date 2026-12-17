package io.github.abdurazaaqmohammed.util.misc;

import static android.content.Context.DOWNLOAD_SERVICE;

import android.app.DownloadManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.DisplayMetrics;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textview.MaterialTextView;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.noties.markwon.Markwon;

public class UpdateUtil {

    public static final String PREF_LAST_VER_CHECKED = "lastVerChecked";
    public static final String PREF_DOWNLOAD_ID = "downloadId";
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    /** Tag that names an app version: "1.0.9" or "v1.0.9". */
    private static final Pattern VERSION_TAG =
            Pattern.compile("^v?(\\d+(?:\\.\\d+)*)$");

    /** The app's own APK asset, e.g. MP-Manager.1.0.9.apk. */
    private static final String APP_APK_PREFIX = "mp-manager.";

    /** An MP-Manager release: newest first, tag, APK asset and changelog. */
    private static final class AppRelease {
        String version;
        String apkName;
        String apkUrl;
        String changelog;
    }

    private static void feedback(android.app.Activity activity, CharSequence message) {
        if (activity == null || message == null) return;
        Runnable show = () -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            show.run();
        } else {
            MAIN_HANDLER.post(show);
        }
    }

    private static void feedback(android.app.Activity activity,
                                 @androidx.annotation.StringRes int resId) {
        if (activity == null) return;
        Runnable show = () -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            MpFeedback.show(activity, activity.getString(resId), activity.findViewById(R.id.bottomBar));
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            show.run();
        } else {
            MAIN_HANDLER.post(show);
        }
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    public static void checkForUpdates(boolean toast, AppCompatActivity context) {
        Resources rss = context.getResources();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String lastVerChecked = prefs.getString(PREF_LAST_VER_CHECKED, null);
        AppExecutors.io().execute(() -> {
            try {
                String json = read(getHttpURLConnection());
                String currentVer;
                try {
                    currentVer = (context).getPackageManager().getPackageInfo((context).getPackageName(), 0).versionName;
                } catch (Exception e) {
                    currentVer = null;
                }
                AppRelease release = latestAppRelease(json);
                if (release == null) {
                    if (toast) feedback(context, R.string.no_update_found);
                    return;
                }
                boolean newVer = isNewerVersion(currentVer, release.version);
                if (!newVer) {
                    if (toast) feedback(context, R.string.no_update_found);
                    return;
                }
                if (!toast && !TextUtils.isEmpty(lastVerChecked) && lastVerChecked.equals(release.version)) {
                    return;
                }
                String filename = release.apkName;
                String link = release.apkUrl;
                String changelog = release.changelog != null ? release.changelog : "";

                MAIN_HANDLER.post(() -> {
                    if (context.isFinishing() || context.isDestroyed()) return;
                    DisplayMetrics dm = rss.getDisplayMetrics();
                    MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
                    MaterialTextView tv = new MaterialTextView(builder.getContext());
                    tv.setMaxHeight(dm.heightPixels / 2);
                    Markwon markwon = Markwon.create(context);
                    markwon.setMarkdown(tv, changelog);
                    int p = (int) (16 * dm.density + 0.5f);
                    tv.setPadding(p, p, p, p);

                    AlertDialog alertDialog = builder
                            .setTitle(rss.getString(R.string.new_ver, release.version)).setView(tv)
                            .setPositiveButton(rss.getString(R.string.download), (dialog, which) -> {
                                DownloadManager.Request request = new DownloadManager.Request(
                                        Uri.parse(link))
                                        .setTitle(filename).setDescription(filename)
                                        .setMimeType("application/vnd.android.package-archive")
                                        .setDestinationInExternalPublicDir(
                                                Environment.DIRECTORY_DOWNLOADS, filename)
                                        .setNotificationVisibility(
                                                DownloadManager.Request.VISIBILITY_VISIBLE
                                                        | DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                                DownloadManager dmSvc = (DownloadManager) context.getSystemService(DOWNLOAD_SERVICE);
                                if (dmSvc != null) {
                                    long downloadId = dmSvc.enqueue(request);
                                    prefs.edit().putLong(PREF_DOWNLOAD_ID, downloadId).apply();
                                }
                            })
                            .setNegativeButton("Go to GitHub Release", (dialog, which) -> context
                                    .startActivity(new Intent(Intent.ACTION_VIEW).setData(Uri.parse(
                                            "https://github.com/AbdurazaaqMohammed/MP-Manager/releases/tag/" + release.version))))
                            .setNeutralButton(rss.getString(android.R.string.cancel), null).create();
                    alertDialog.setOnDismissListener(dialog -> prefs.edit()
                            .putString(PREF_LAST_VER_CHECKED, release.version).apply());
                    alertDialog.show();
                    DialogUtil.keepButtonsHorizontal(alertDialog);
                    applyDialogChrome(alertDialog);
                    android.widget.Button positive = alertDialog.getButton(DialogInterface.BUTTON_POSITIVE);
                    if (positive != null) {
                        positive.setOnLongClickListener(v -> {
                            feedback(context, link);
                            return false;
                        });
                    }
                });
            } catch (Exception e) {
                if (toast) feedback(context, R.string.failed_to_check_for_update);
            }
        });
    }

    /**
     * Newest release that is actually the app: a version tag plus an
     * MP-Manager.*.apk asset. The repo also hosts distribution releases
     * (tool-packs, native-tools) that share this API but are not app
     * updates, so they must not be offered as one.
     */
    private static AppRelease latestAppRelease(String json) throws Exception {
        JSONArray releases = new JSONArray(json);
        for (int i = 0; i < releases.length(); i++) {
            JSONObject release = releases.optJSONObject(i);
            if (release == null) continue;
            String tag = release.optString("tag_name", "").trim();
            Matcher tagMatcher = VERSION_TAG.matcher(tag);
            if (!tagMatcher.find()) continue;
            JSONArray assets = release.optJSONArray("assets");
            if (assets == null) continue;
            for (int j = 0; j < assets.length(); j++) {
                JSONObject asset = assets.optJSONObject(j);
                if (asset == null) continue;
                String name = asset.optString("name", "");
                String url = asset.optString("browser_download_url", "");
                if (!name.toLowerCase().startsWith(APP_APK_PREFIX) || url.isEmpty()) continue;
                AppRelease out = new AppRelease();
                out.version = tagMatcher.group(1);
                out.apkName = name;
                out.apkUrl = url;
                out.changelog = release.optString("body", "");
                return out;
            }
        }
        return null;
    }

    static boolean isNewerVersion(String currentVer, String latestVer) {
        if (latestVer == null || latestVer.trim().isEmpty()) return false;
        String baseCurr = (currentVer == null || currentVer.trim().isEmpty()) ? "1.0.9" : currentVer;
        long[] curr = parseVersionParts(baseCurr);
        long[] latest = parseVersionParts(latestVer);
        int maxLength = Math.max(curr.length, latest.length);
        for (int i = 0; i < maxLength; i++) {
            long c = i < curr.length ? curr[i] : 0L;
            long l = i < latest.length ? latest[i] : 0L;
            if (l > c) return true;
            if (l < c) return false;
        }
        return false;
    }

    private static long[] parseVersionParts(String raw) {
        String s = raw == null ? "" : raw.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        String[] parts = s.split("\\.");
        long[] out = new long[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i].trim();
            int end = 0;
            while (end < part.length() && Character.isDigit(part.charAt(end))) end++;
            if (end == 0) {
                out[i] = 0L;
            } else {
                try {
                    out[i] = Long.parseLong(part.substring(0, end));
                } catch (NumberFormatException ignored) {
                    out[i] = 0L;
                }
            }
        }
        return out;
    }

    private static String read(HttpURLConnection conn) throws IOException {
        try (InputStream inputStream = conn.getInputStream();
             InputStreamReader in = new InputStreamReader(inputStream);
             BufferedReader reader = new BufferedReader(in)) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            return sb.toString();
        }
    }

    @NonNull
    private static HttpURLConnection getHttpURLConnection() throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL("https://api.github.com/repos/AbdurazaaqMohammed/MP-Manager/releases").openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(15_000);
        conn.setReadTimeout(15_000);
        conn.setRequestProperty("User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36 Edg/128.0.0.0");
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        return conn;
    }
}