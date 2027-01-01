package io.github.abdurazaaqmohammed.ui.files;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Packs section operations for the settings screen (part 1: rows + helpers). */
final class SettingsPacksOps {

    private SettingsPacksOps() {
    }

    static View buildPackHeaderView(BaseActivity activity, PackRow row, int padV) {
        return SettingsPrefDialogHelper.buildPackHeaderView(activity, row.name, padV);
    }

    static View buildPackRowView(BaseActivity activity, PackRow row, int padV) {
        return SettingsPrefDialogHelper.buildPackRowView(activity, row.name, row.description,
                row.installed, row.size, row.downloadSize, padV,
                row.downloadAction, row.deleteAction);
    }

    static final class PackRow {
        final String name;
        final String description;
        final boolean installed;
        final long size;
        final long downloadSize;
        final boolean isHeader;
        final Runnable downloadAction;
        final Runnable deleteAction;

        PackRow(String name, String description, boolean installed, long size, long downloadSize,
                Runnable downloadAction, Runnable deleteAction) {
            this.name = name;
            this.description = description;
            this.installed = installed;
            this.size = size;
            this.downloadSize = downloadSize;
            this.isHeader = false;
            this.downloadAction = downloadAction;
            this.deleteAction = deleteAction;
        }

        static PackRow header(String name) {
            PackRow r = new PackRow(name, "", false, 0L, -1L, null, null);
            return new PackRow(name, "", false, 0L, -1L, null, null, true);
        }

        private PackRow(String name, String description, boolean installed, long size, long downloadSize,
                Runnable downloadAction, Runnable deleteAction, boolean isHeader) {
            this.name = name;
            this.description = description;
            this.installed = installed;
            this.size = size;
            this.downloadSize = downloadSize;
            this.isHeader = isHeader;
            this.downloadAction = downloadAction;
            this.deleteAction = deleteAction;
        }
    }

    static void confirmDeletePack(BaseActivity activity, String name, long size, Runnable onConfirm) {
        SettingsPrefDialogHelper.confirmDeletePack(activity, name, size, onConfirm);
    }

    static void showPackDeleted(BaseActivity activity, String name, boolean ok, Runnable refresh) {
        AppExecutors.runOnUiIfAlive(activity, () -> {
            MpFeedback.show(activity, activity.getString(ok ? R.string.packs_deleted_name : R.string.packs_delete_failed_name, name), null);
            refresh.run();
        });
    }

    private static long fileSize(java.io.File file) {
        if (file == null || !file.exists() || !file.isFile()) return 0L;
        return Math.max(0L, file.length());
    }

    private static long dirSize(java.io.File dir) {
        if (dir == null || !dir.exists()) return 0L;
        if (dir.isFile()) return Math.max(0L, dir.length());
        long total = 0L;
        java.io.File[] children = dir.listFiles();
        if (children == null) return 0L;
        for (java.io.File child : children) {
            total += child.isDirectory() ? dirSize(child) : Math.max(0L, child.length());
        }
        return total;
    }

    private static void deleteFileOrDir(java.io.File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            java.io.File[] children = file.listFiles();
            if (children != null) {
                for (java.io.File child : children) deleteFileOrDir(child);
            }
        }
        try { file.delete(); } catch (Exception ignored) {}
    }

    private static void deleteAapt2(Context app) {
        java.io.File bin = io.github.abdurazaaqmohammed.feature.apk.Aapt2BinaryManager.binary(app);
        if (bin != null) {
            deleteFileOrDir(bin.getParentFile());
        } else {
            // Fallback: remove the whole aapt2 cache dir.
            deleteFileOrDir(io.github.abdurazaaqmohammed.feature.apk.Aapt2BinaryManager.baseDir(app));
        }
    }

    private static boolean deleteLanguagePack(Context app, String packName) {
        java.io.File file = io.github.abdurazaaqmohammed.i18n.LanguagePacks.packFile(app, packName);
        boolean deleted = !file.exists() || file.delete();
        try {
            // Clear in-memory cache by reloading active pack; simplest safe nudge.
            io.github.abdurazaaqmohammed.i18n.LanguagePacks.clearCache(packName);
        } catch (Throwable ignored) {
            // If no clearCache method, ignore; file deletion is the source of truth.
        }
        return deleted;
    }

    private static String languagePackLabel(String packName) {
        String tag = io.github.abdurazaaqmohammed.i18n.LanguagePacks.tagForPackName(packName);
        if (tag == null) return packName;
        java.util.Locale locale = java.util.Locale.forLanguageTag(tag);
        String name = locale.getDisplayName(java.util.Locale.getDefault());
        if (name == null || name.isEmpty() || name.equalsIgnoreCase(tag)) {
            name = locale.getDisplayName(java.util.Locale.ENGLISH);
        }
        if (name == null || name.isEmpty()) return tag;
        return name + " (" + tag + ")";
    }
    static void setupPacksSection(BaseActivity activity, SettingsController.ViewFinder root) {
        // The section header owns the collapse toggle now. The content ids
        // stay stable inside the section content group.
        View content = root.findViewById(R.id.packsContent);
        LinearLayout list = (LinearLayout) root.findViewById(R.id.packsListContainer);
        View downloadAll = root.findViewById(R.id.btnDownloadAllMissingPacks);
        if (content == null || list == null) return;

        Runnable refresh = new Runnable() {
            @Override
            public void run() {
                renderPacksList(activity, list, downloadAll, this);
            }
        };

        if (downloadAll != null) {
            downloadAll.setOnClickListener(v -> {
                io.github.abdurazaaqmohammed.plugins.packs.PackDownloadHelper.showDownloadSelector(activity, () -> refresh.run());
            });
        }
        refresh.run();
    }

    static void renderPacksList(BaseActivity activity, LinearLayout container, View downloadAllButton, Runnable refresh) {
        final Context app = activity.getApplicationContext();
        AppExecutors.io().execute(() -> {
            java.util.ArrayList<PackRow> rows = new java.util.ArrayList<>();

            // Tool packs from catalog.
            java.util.HashSet<String> hiddenToolPacks = new java.util.HashSet<>(
                    java.util.Arrays.asList("media", "device", "network", "math", "text", "notes", "random"));
            for (io.github.abdurazaaqmohammed.plugins.packs.PackDescriptor pack
                    : io.github.abdurazaaqmohammed.plugins.packs.PackCatalog.load(app)) {
                if (pack == null || !pack.supportsDevice()) continue;
                if (pack.id != null && hiddenToolPacks.contains(pack.id)) continue;
                boolean installed = io.github.abdurazaaqmohammed.plugins.packs.PackManager.isInstalled(app, pack.id);
                long size = installed ? fileSize(io.github.abdurazaaqmohammed.plugins.packs.PackManager.packFile(app, pack.id)) : 0L;
                String name = (pack.title != null && !pack.title.isEmpty()) ? pack.title : pack.id;
                rows.add(new PackRow(name, pack.description, installed, size, -1L, () -> {
                    io.github.abdurazaaqmohammed.plugins.packs.PackDownloadHelper.downloadSingleToolPack(activity, pack, refresh);
                }, () -> {
                    confirmDeletePack(activity, name, size, () -> {
                        io.github.abdurazaaqmohammed.plugins.packs.PackManager.uninstallPack(app, pack.id);
                        showPackDeleted(activity, name, true, refresh);
                    });
                }));
            }

            // MuPDF reader pack.
            boolean mupdfInstalled = io.github.abdurazaaqmohammed.feature.reader.MupdfPack.isInstalled(app);
            long mupdfSize = mupdfInstalled ? fileSize(io.github.abdurazaaqmohammed.feature.reader.MupdfPack.libraryFile(app)) : 0L;
            rows.add(new PackRow(activity.getString(R.string.packs_item_mupdf),
                    "",
                    mupdfInstalled, mupdfSize, io.github.abdurazaaqmohammed.feature.reader.MupdfPack.AAR_SIZE,
                    () -> io.github.abdurazaaqmohammed.plugins.packs.PackDownloadHelper.downloadSingleMupdf(activity, refresh),
                    () -> confirmDeletePack(activity, activity.getString(R.string.packs_item_mupdf), mupdfSize, () -> {
                        deleteFileOrDir(io.github.abdurazaaqmohammed.feature.reader.MupdfPack.libraryFile(app).getParentFile());
                        showPackDeleted(activity, activity.getString(R.string.packs_item_mupdf), true, refresh);
                    })));

            // AAPT2 binary.
            boolean aapt2Installed = io.github.abdurazaaqmohammed.feature.apk.Aapt2BinaryManager.isDownloaded(app);
            java.io.File aapt2File = io.github.abdurazaaqmohammed.feature.apk.Aapt2BinaryManager.binary(app);
            long aapt2Size = aapt2File != null ? fileSize(aapt2File) : 0L;
            rows.add(new PackRow(activity.getString(R.string.packs_item_aapt2),
                    activity.getString(R.string.build_res_engine_aapt2),
                    aapt2Installed, aapt2Size, -1L,
                    () -> io.github.abdurazaaqmohammed.plugins.packs.PackDownloadHelper.downloadSingleAapt2(activity, refresh),
                    () -> confirmDeletePack(activity, activity.getString(R.string.packs_item_aapt2), aapt2Size, () -> {
                        deleteAapt2(app);
                        showPackDeleted(activity, activity.getString(R.string.packs_item_aapt2), true, refresh);
                    })));

            // Video codec pack.
            boolean codecInstalled = io.github.abdurazaaqmohammed.ui.viewer.CodecPackManager.isInstalled(app);
            long codecSize = codecInstalled ? dirSize(io.github.abdurazaaqmohammed.ui.viewer.CodecPackManager.directory(app)) : 0L;
            rows.add(new PackRow(activity.getString(R.string.packs_item_codec),
                    "",
                    codecInstalled, codecSize, io.github.abdurazaaqmohammed.ui.viewer.CodecPackManager.archiveBytes(),
                    () -> io.github.abdurazaaqmohammed.plugins.packs.PackDownloadHelper.downloadSingleCodec(activity, refresh),
                    () -> confirmDeletePack(activity, activity.getString(R.string.packs_item_codec), codecSize, () -> {
                        deleteFileOrDir(io.github.abdurazaaqmohammed.ui.viewer.CodecPackManager.directory(app));
                        showPackDeleted(activity, activity.getString(R.string.packs_item_codec), true, refresh);
                    })));
            SettingsExtraPacksHelper.addInstalledExtras(activity, UiPortsPrefs.installedExtraPacks(), refresh, (n, s, o) -> confirmDeletePack(activity, n, s, o), (n, o, r) -> showPackDeleted(activity, n, o, r), (n, s, d) -> rows.add(new PackRow(n, "", true, s, -1L, () -> {}, d)));
            // Language packs.
            rows.add(PackRow.header(activity.getString(R.string.packs_section_languages)));
            for (String packName : io.github.abdurazaaqmohammed.i18n.LanguagePacks.availablePackNames()) {
                boolean installed = io.github.abdurazaaqmohammed.i18n.LanguagePacks.isInstalled(app, packName);
                java.io.File lf = io.github.abdurazaaqmohammed.i18n.LanguagePacks.packFile(app, packName);
                long size = installed ? fileSize(lf) : 0L;
                String label = languagePackLabel(packName);
                rows.add(new PackRow(label, "", installed, size, -1L,
                        () -> io.github.abdurazaaqmohammed.plugins.packs.PackDownloadHelper.downloadSingleLanguage(activity, packName, refresh),
                        () -> confirmDeletePack(activity, label, size, () -> {
                            boolean ok = deleteLanguagePack(app, packName);
                            showPackDeleted(activity, label, ok, refresh);
                        })));
            }

            AppExecutors.runOnUiIfAlive(activity, () -> {
                container.removeAllViews();
                int padV = io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dp(activity, 6);
                for (PackRow row : rows) {
                    if (row.isHeader) {
                        container.addView(buildPackHeaderView(activity, row, padV));
                    } else {
                        container.addView(buildPackRowView(activity, row, padV));
                    }
                }
                if (downloadAllButton != null) {
                    boolean anyMissing = false;
                    for (PackRow row : rows) { if (!row.isHeader && !row.installed) { anyMissing = true; break; } }
                    downloadAllButton.setEnabled(anyMissing);
                }
            });
        });
    }

}
