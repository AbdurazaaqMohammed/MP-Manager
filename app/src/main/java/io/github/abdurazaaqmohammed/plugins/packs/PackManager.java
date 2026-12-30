package io.github.abdurazaaqmohammed.plugins.packs;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Process;
import android.system.Os;

import dalvik.system.DexClassLoader;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.plugins.api.PluginRegistry;
import io.github.abdurazaaqmohammed.plugins.api.ToolPack;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;
import io.github.abdurazaaqmohammed.plugins.ext.AppExtension;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.res.PackRes;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.AddonsDir;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Installs, verifies, loads and removes downloadable tool packs.
 *
 * <p>Trust model: packs run in the host process with host permissions.
 * Catalog entries SHOULD carry a SHA-256; files with a known checksum are
 * rejected on mismatch. Entries without a checksum install only after the
 * user confirms in ToolsHub (sideload path, e.g. local test builds).
 */
public final class PackManager {

    private static final String PREFS = "tool_packs";
    private static final String KEY_PREFIX = "pack_";

    /** packId -> loaded tool ids, for unregister on remove/update. */
    private static final Map<String, List<String>> LOADED = new HashMap<>();

    /** packId -> version reported by the loaded pack APK itself. */
    private static final Map<String, Integer> PACK_VERSIONS = new HashMap<>();

    /** packId -> loaded extensions, for unregister on remove/update. */
    private static final Map<String, List<AppExtension>> LOADED_EXT = new HashMap<>();

    /** Set when loadPack throws; consumed by installDownloadedPack. */
    private static String sLoadError;

    private PackManager() {
    }

    public static File packsDir(Context context) {
        return AddonsDir.ensureDir(AddonsDir.migrateDir(
                context, "tools", new File(context.getFilesDir(), "packs")));
    }

    public static File codeCacheDir(Context context) {
        File dir = new File(context.getCodeCacheDir(), "packs");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    // ---------- install state ----------

    public static boolean isInstalled(Context context, String packId) {
        return installedVersion(context, packId) > 0 && packFile(context, packId).exists();
    }

    public static int installedVersion(Context context, String packId) {
        try {
            return prefs(context).getInt(KEY_PREFIX + packId + "_version", 0);
        } catch (Exception e) {
            return 0;
        }
    }

    public static String installedEntry(Context context, String packId) {
        try {
            return prefs(context).getString(KEY_PREFIX + packId + "_entry", "");
        } catch (Exception e) {
            return "";
        }
    }

    public static File packFile(Context context, String packId) {
        return new File(packsDir(context), packId + ".apk");
    }

    // ---------- loading ----------

    /** Load every installed pack. Called once from Application.onCreate. */
    public static void loadInstalledPacks(Context context) {
        boolean any = false;
        for (PackDescriptor p : PackCatalog.load(context)) {
            if (isInstalled(context, p.id)) {
                any |= !loadPack(context, packFile(context, p.id), p.entryClass, p.id).isEmpty();
            }
        }
        // Packs load on a background thread and usually finish AFTER the first
        // sidebar render, so poke any live activity to rebind the drawer.
        if (any) notifySidebar();
    }

    /** Ask the foreground activity to rebuild the sidebar with loaded packs. */
    public static void notifySidebar() {
        AppExecutors.mainHandler().postDelayed(() -> {
            try {
                MainActivity activity =
                        MainActivity.current();
                if (activity != null) {
                    activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
                }
            } catch (Exception ignored) {
            }
        }, 600L);
    }

    /**
     * Load one pack APK and register its tools. Returns the tool ids loaded.
     */
    public static synchronized List<String> loadPack(Context context, File apk, String entryClass, String packId) {
        List<String> loaded = new ArrayList<>();
        if (apk == null || !apk.exists() || entryClass == null || entryClass.isEmpty()) return loaded;
        if (packId != null && LOADED.containsKey(packId)) {
            return new ArrayList<>(LOADED.get(packId));
        }
        // Same-signer gate: in-process code inherits every host permission
        // (root, Shizuku, all files, network), so only first-party packs may
        // load here. Third-party code must ship as an external plugin.
        // Debuggable builds skip the gate for local pack development.
        if (!PackSignatures.isDebuggable(context)
                && !PackSignatures.isSameSignerAsHost(context, apk)) {
            PackSignatures.refuse("Pack is not signed by the app developer;"
                    + " in-process packs must be first-party."
                    + " Third-party plugins must be installed as separate apps.");
            return loaded;
        }
        try {
            if (packId != null && !packId.isEmpty()) {
                // Load the pack's own resources.arsc so its strings.xml is
                // available to the tools for translation. Failure is tolerated:
                // tools fall back to their inline English literals.
                PackRes.register(packId, PackRes.load(context, apk.getAbsolutePath()));
            }
            DexClassLoader loader = new DexClassLoader(
                    apk.getAbsolutePath(),
                    codeCacheDir(context).getAbsolutePath(),
                    nativeLibraryPath(context, apk),
                    context.getClassLoader());
            Class<?> clazz = Class.forName(entryClass, true, loader);
            Object instance = clazz.getDeclaredConstructor().newInstance();
            if (!(instance instanceof ToolPack)) return loaded;
            ToolPack pack = (ToolPack) instance;
            if (packId != null && !packId.isEmpty() && !packId.equals(pack.packId())) return loaded;
            if (packId != null && !packId.isEmpty()) {
                PACK_VERSIONS.put(packId, pack.version());
            }
            for (ToolPlugin tool : pack.tools()) {
                try {
                    if (tool == null || tool.id() == null) continue;
                    PluginRegistry.register(tool, packId);
                    loaded.add(tool.id());
                } catch (Exception ignored) {
                }
            }
            List<AppExtension> extensions = new ArrayList<>();
            try {
                List<AppExtension> contributed = pack.extensions();
                if (contributed != null) {
                    for (AppExtension ext : contributed) {
                        if (ext == null) continue;
                        ExtensionRegistry.register(ext);
                        extensions.add(ext);
                    }
                }
            } catch (Throwable ignored) {
                // ToolPack.extensions() is a default interface method. R8 can
                // strip its body from the host dex (packs compile against the
                // SDK with compileOnly, so nothing here keeps it alive) and
                // leave the method abstract, in which case invoking it on a
                // pack throws AbstractMethodError. Treat that like the default
                // implementation's empty list instead of failing the pack.
            }
            if (packId != null && !packId.isEmpty()) {
                LOADED.put(packId, loaded);
                LOADED_EXT.put(packId, extensions);
            }
        } catch (Throwable t) {
            sLoadError = Exceptions.briefMessage(t);
        }
        return loaded;
    }

    /**
     * Native packs store page-aligned, uncompressed libraries in their signed APK.
     * ART/linker can load these directly, without another copy in the host APK or
     * writable extracted .so files. Restrict the search to the current process ABI.
     */
    private static String nativeLibraryPath(Context context, File apk) {
        StringBuilder paths = new StringBuilder();
        boolean is64Bit = Process.is64Bit();
        for (String abi : Build.SUPPORTED_ABIS) {
            boolean abi64 = abi.contains("64");
            if (abi64 != is64Bit) continue;
            if (paths.length() > 0) paths.append(File.pathSeparator);
            paths.append(apk.getAbsolutePath()).append("!/lib/").append(abi);
        }
        String hostLibraries = context.getApplicationInfo().nativeLibraryDir;
        if (hostLibraries != null) paths.append(File.pathSeparator).append(hostLibraries);
        return paths.toString();
    }

    /** Why the last loadPack failed; consumed by the installer for its error. */
    static synchronized String takeLoadError() {
        String r = sLoadError;
        sLoadError = null;
        return r;
    }

    // ---------- download / install / remove ----------

    /** Receives download byte progress on the worker thread. */
    public interface ProgressListener {
        void onProgress(long done, long total);
    }

    /**
     * Download a pack APK directly into internal cache via HTTPS (following redirects).
     * Returns the completed APK file in {@code cacheDir/pack-downloads/}, or null on failure/cancel.
     */
    public static File downloadToCacheBlocking(Context context, PackDescriptor pack,
                                               BooleanSupplier isCancelled,
                                               ProgressListener progress) {
        if (pack == null || pack.download().url().isEmpty()) return null;
        if (isCancelled != null && isCancelled.getAsBoolean()) return null;
        File out = downloadOutput(context, pack.id);
        File dir = out.getParentFile();
        if (dir == null || (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory())) {
            return null;
        }
        File part = new File(dir, out.getName() + ".part");
        // Clear any stale previous file before starting an explicit download.
        out.delete();
        part.delete();
        HttpURLConnection conn = null;
        try {
            String currentUrl = pack.download().url();
            int code = -1;
            for (int redirects = 0; redirects < 6; redirects++) {
                if (isCancelled != null && isCancelled.getAsBoolean()) return null;
                URL url = new URL(currentUrl);
                if (!"https".equalsIgnoreCase(url.getProtocol())) return null;
                conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(15_000);
                conn.setReadTimeout(30_000);
                conn.setRequestProperty("User-Agent", "MP-Manager-packs");
                code = conn.getResponseCode();
                if (code == HttpURLConnection.HTTP_MOVED_PERM
                        || code == HttpURLConnection.HTTP_MOVED_TEMP
                        || code == HttpURLConnection.HTTP_SEE_OTHER
                        || code == 307 || code == 308) {
                    String location = conn.getHeaderField("Location");
                    conn.disconnect();
                    conn = null;
                    if (location == null || location.isEmpty()) return null;
                    currentUrl = new URL(url, location).toString();
                    continue;
                }
                break;
            }
            if (conn == null || code != HttpURLConnection.HTTP_OK) return null;
            long total = -1L;
            String contentLength = conn.getHeaderField("Content-Length");
            if (contentLength != null) {
                try {
                    total = Long.parseLong(contentLength.trim());
                } catch (NumberFormatException ignored) {
                }
            }
            long written = 0L;
            byte[] buf = new byte[16 * 1024];
            try (InputStream in = conn.getInputStream();
                 OutputStream fos = new FileOutputStream(part)) {
                int n;
                while ((n = in.read(buf)) >= 0) {
                    if ((isCancelled != null && isCancelled.getAsBoolean())
                            || Thread.currentThread().isInterrupted()) {
                        part.delete();
                        return null;
                    }
                    if (n == 0) continue;
                    fos.write(buf, 0, n);
                    written += n;
                    if (progress != null) progress.onProgress(written, total);
                }
            }
            if (!part.renameTo(out)) {
                throw new IOException("Cannot finalize downloaded pack");
            }
            return out;
        } catch (Exception ignored) {
            part.delete();
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static File downloadOutput(Context context, String packId) {
        return new File(new File(context.getCacheDir(), "pack-downloads"),
                "pack-" + packId + ".apk");
    }

    /**
     * Verify (checksum when known) and install a downloaded APK file.
     * Returns null on success, otherwise an error message.
     */
    public static synchronized String installDownloadedPack(Context context, PackDescriptor pack, File downloaded) {
        return installDownloadedPack(context, pack, downloaded, true);
    }

    /**
     * @param requireChecksum when true, packs without a catalog checksum are
     *                        rejected. Download path always requires it;
     *                        sideload relaxes it on debuggable builds only.
     *
     * <p>The previous APK is backed up first; if the new build fails to
     * load, reports a different version than the catalog, or is missing
     * tools the catalog lists, the previous APK is restored so a bad
     * update can never leave a pack half-installed.
     */
    public static synchronized String installDownloadedPack(Context context, PackDescriptor pack, File downloaded, boolean requireChecksum) {
        if (pack == null || downloaded == null || !downloaded.exists()) {
            return "Downloaded file is missing";
        }
        if (!pack.supportsDevice()) return "This pack requires Android API " + pack.minSdk() + " or newer";
        if (requireChecksum && !pack.hasChecksum()) {
            return "Pack has no checksum; refusing install."
                    + " The catalog entry must pin a SHA-256.";
        }
        if (pack.hasChecksum()) {
            String actual = sha256(downloaded);
            // The universal APK remains supported for local sideloads; remote
            // installs normally carry the smaller, separately pinned ABI APK.
            String variantHash = pack.download().sha256();
            if (actual == null || !actual.equalsIgnoreCase(pack.sha256.trim())
                    && !actual.equalsIgnoreCase(variantHash.trim())) {
                return "Checksum mismatch, pack rejected";
            }
        }
        File dest = packFile(context, pack.id);
        File backup = new File(dest.getParentFile(), pack.id + ".apk.bak");
        File replacement = null;
        boolean hadPrevious = dest.exists();
        int previousVersion = installedVersion(context, pack.id);
        String previousEntry = installedEntry(context, pack.id);
        try {
            if (hadPrevious) {
                long mtime = dest.lastModified();
                backup.delete();
                copy(dest, backup);
                if (mtime > 0) backup.setLastModified(mtime);
            }
            // Never truncate an APK whose JNI libraries may still be mmap'ed
            // by ART. Atomic replacement preserves the old inode for running
            // code, and leaves the new dex immutable before loading it.
            replacement = File.createTempFile(pack.id + "-", ".apk", dest.getParentFile());
            copy(downloaded, replacement);
            if (!replacement.setWritable(false)) throw new IllegalStateException("Cannot make pack code read-only");
            replacement.setReadable(true, true);
            Os.rename(replacement.getAbsolutePath(), dest.getAbsolutePath());
            prefs(context).edit()
                    .putInt(KEY_PREFIX + pack.id + "_version", pack.version)
                    .putString(KEY_PREFIX + pack.id + "_entry", pack.entryClass)
                    .apply();
            unloadPack(pack.id);
            loadPack(context, dest, pack.entryClass, pack.id);
            String refusal = PackSignatures.takeRefusal();
            if (refusal != null) {
                throw new IllegalStateException(refusal);
            }
            Integer loadedVersion = PACK_VERSIONS.get(pack.id);
            if (loadedVersion == null) {
                String why = takeLoadError();
                throw new IllegalStateException(why != null
                        ? "The pack APK failed to load: " + why
                        : "The pack APK failed to load (entry class "
                                + pack.entryClass + " not found).");
            }
            if (loadedVersion != pack.version) {
                throw new IllegalStateException("The pack APK is version "
                        + loadedVersion + " but the catalog expects " + pack.version
                        + ". The hosted APK is outdated — upload the latest build to the pack URL.");
            }
            List<String> missing = new ArrayList<>();
            for (PackDescriptor.ToolMeta tool : pack.tools) {
                if (PluginRegistry.findCustom(tool.id) == null) missing.add(tool.id);
            }
            if (!missing.isEmpty()) {
                throw new IllegalStateException("The pack build is missing tools: "
                        + missing + ". The hosted APK does not match the catalog.");
            }
            backup.delete();
            notifySidebar();
            try {
                downloaded.delete();
            } catch (Exception ignored) {
            }
            return null;
        } catch (Exception e) {
            try {
                dest.delete();
            } catch (Exception ignored) {
            }
            if (hadPrevious && backup.exists()) {
                try {
                    File rollback = File.createTempFile(pack.id + "-rollback-", ".apk", dest.getParentFile());
                    try {
                        copy(backup, rollback);
                        rollback.setWritable(false);
                        Os.rename(rollback.getAbsolutePath(), dest.getAbsolutePath());
                    } finally {
                        rollback.delete();
                    }
                    prefs(context).edit()
                            .putInt(KEY_PREFIX + pack.id + "_version", previousVersion)
                            .putString(KEY_PREFIX + pack.id + "_entry", previousEntry)
                            .apply();
                    unloadPack(pack.id);
                    loadPack(context, dest, previousEntry, pack.id);
                } catch (Exception ignored) {
                }
            } else {
                try {
                    prefs(context).edit()
                            .remove(KEY_PREFIX + pack.id + "_version")
                            .remove(KEY_PREFIX + pack.id + "_entry")
                            .apply();
                } catch (Exception ignored) {
                }
                unloadPack(pack.id);
            }
            try {
                backup.delete();
            } catch (Exception ignored) {
            }
            return Exceptions.briefMessage(e);
        } finally {
            if (replacement != null) replacement.delete();
        }
    }

    /**
     * Sideload path: install a user-picked APK file for a catalog pack.
     * Release builds require a catalog checksum like downloads; debuggable
     * builds may sideload local test builds without one.
     */
    public static String installFromFile(Context context, PackDescriptor pack, File picked) {
        boolean requireChecksum = !PackSignatures.isDebuggable(context);
        File staging = null;
        try {
            // installDownloadedPack consumes its input on success. Never delete
            // a user-selected APK: use a private staging copy for sideloads.
            staging = File.createTempFile("pack-sideload-", ".apk", codeCacheDir(context));
            copy(picked, staging);
            return installDownloadedPack(context, pack, staging, requireChecksum);
        } catch (Exception error) {
            return Exceptions.briefMessage(error);
        } finally {
            if (staging != null) staging.delete();
        }
    }

    public static synchronized void uninstallPack(Context context, String packId) {
        unloadPack(packId);
        try {
            packFile(context, packId).delete();
        } catch (Exception ignored) {
        }
        try {
            prefs(context).edit()
                    .remove(KEY_PREFIX + packId + "_version")
                    .remove(KEY_PREFIX + packId + "_entry")
                    .apply();
        } catch (Exception ignored) {
        }
        notifySidebar();
    }

    public static synchronized void unloadPack(String packId) {
        PackRes.unregister(packId);
        PACK_VERSIONS.remove(packId);
        List<String> ids = LOADED.remove(packId);
        if (ids != null) {
            for (String id : ids) {
                try {
                    PluginRegistry.unregister(id);
                } catch (Exception ignored) {
                }
            }
        }
        List<AppExtension> extensions = LOADED_EXT.remove(packId);
        if (extensions != null) {
            for (AppExtension ext : extensions) {
                try {
                    ExtensionRegistry.unregister(ext);
                } catch (Exception ignored) {
                }
            }
        }
    }

    public static PackDescriptor packForTool(List<PackDescriptor> catalog, String toolId) {
        return PackCatalog.packForTool(catalog, toolId);
    }

    // ---------- helpers ----------

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String sha256(File file) {
        try (InputStream is = new FileInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) != -1) digest.update(buf, 0, n);
            byte[] hash = digest.digest();
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                String h = Integer.toHexString(0xFF & b);
                if (h.length() == 1) sb.append('0');
                sb.append(h);
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private static void copy(File from, File to) throws Exception {
        try (InputStream in = new FileInputStream(from);
             OutputStream out = new FileOutputStream(to)) {
            FileUtils.copyFile(in, out);
        }
    }
}
