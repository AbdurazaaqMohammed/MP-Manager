package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.DexWorkspaceStore;
import io.github.abdurazaaqmohammed.data.prefs.MinimizedEditors;
import io.github.abdurazaaqmohammed.feature.dex.DexTools;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.codehasan.colorpicker.extensions.Extensions;
import modder.hub.dexeditor.activity.DexEditorActivity;

/**
 * Coordinates fast, state-preserving switching between {@link DexEditorActivity}
 * and {@link ArscEditorPlusActivity} for the same APK or extracted directory.
 */
public final class ApkEditorSwitcher {

    private static final String ARSC_SWITCH_CACHE_PREFIX = "arsc_switch_";
    private static final long ARSC_CACHE_TTL_MS = TimeUnit.HOURS.toMillis(2);
    private static final Pattern DEX_ENTRY_PATTERN = Pattern.compile("^classes(\\d*)\\.dex$");
    private static final AtomicBoolean SWITCH_IN_FLIGHT = new AtomicBoolean(false);
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private ApkEditorSwitcher() {
    }

    public static final class DrawerSwitchRow {
        public final LinearLayout root;
        public final ImageView icon;
        public final TextView title;

        DrawerSwitchRow(LinearLayout root, ImageView icon, TextView title) {
            this.root = root;
            this.icon = icon;
            this.title = title;
        }
    }

    /** Builds a styled drawer navigation row matching MT Manager's companion switch items. */
    public static DrawerSwitchRow buildDrawerSwitchRow(Context context, int titleRes, int tintColor, int bgColor) {
        float density = context.getResources().getDisplayMetrics().density;
        int pad = (int) (12 * density + 0.5f);
        int iconSize = (int) (20 * density + 0.5f);

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(pad, pad, pad, pad);
        row.setMinimumHeight((int) (48 * density + 0.5f));
        row.setFocusable(true);
        row.setContentDescription(context.getString(titleRes));
        row.setBackgroundColor(bgColor);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            TypedValue out = new TypedValue();
            if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, out, true)
                    && out.resourceId != 0) {
                row.setForeground(ContextCompat.getDrawable(context, out.resourceId));
            }
        }

        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.baseline_home_24);
        icon.setImageTintList(ColorStateList.valueOf(tintColor));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
        iconLp.setMarginEnd(pad);
        row.addView(icon, iconLp);

        TextView title = new TextView(context);
        title.setText(titleRes);
        title.setTextColor(tintColor);
        AppFont.applyTo(title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return new DrawerSwitchRow(row, icon, title);
    }

    /** Resolves a canonical switch scope key for matching minimized companion editors. */
    public static String resolveScopeKeyFromIntent(Intent intent) {
        if (intent == null) return null;
        String explicit = intent.getStringExtra(MinimizedEditors.EXTRA_SWITCH_SCOPE_KEY);
        if (!TextUtils.isEmpty(explicit)) return explicit;

        String apk = intent.getStringExtra("apkPath");
        if (TextUtils.isEmpty(apk)) apk = intent.getStringExtra("zipFilePath");
        if (!TextUtils.isEmpty(apk)) {
            return "apk:" + canonicalPath(new File(apk));
        }

        ArrayList<String> dexList = intent.getStringArrayListExtra("SelectedDexFiles");
        String firstDex = (dexList != null && !dexList.isEmpty()) ? dexList.get(0) : null;
        if (!TextUtils.isEmpty(firstDex)) {
            File stagedArchive = DexTools.archiveForStagedFile(firstDex);
            if (stagedArchive != null) {
                return "apk:" + canonicalPath(stagedArchive);
            }
        }

        String singlePath = intent.getStringExtra("path");
        if (TextUtils.isEmpty(singlePath)) singlePath = firstDex;
        if (!TextUtils.isEmpty(singlePath)) {
            File parent = new File(singlePath).getParentFile();
            if (parent != null) {
                if ("dex".equals(parent.getName()) && parent.getParentFile() != null
                        && findLocalArscCandidate(parent.getParentFile()) != null) {
                    parent = parent.getParentFile();
                }
                return "dir:" + canonicalPath(parent);
            }
        }
        return null;
    }

    public static final class Target {
        public final File archiveFile;
        public final File directSiblingFile;
        public final List<String> dexEntryNames;
        public final String scopeKey;
        public final String displayName;

        Target(File archiveFile, File directSiblingFile, List<String> dexEntryNames,
               String scopeKey, String displayName) {
            this.archiveFile = archiveFile;
            this.directSiblingFile = directSiblingFile;
            this.dexEntryNames = Collections.unmodifiableList(new ArrayList<>(dexEntryNames));
            this.scopeKey = scopeKey;
            this.displayName = displayName;
        }
    }

    /**
     * Resolves a companion {@code resources.arsc} target for a {@link DexEditorActivity} launch intent,
     * or {@code null} when no companion resource table exists.
     */
    public static Target resolveArscFromDex(Intent dexIntent) {
        if (dexIntent == null) return null;
        ArrayList<String> dexPaths = dexIntent.getStringArrayListExtra("SelectedDexFiles");
        String firstDexPath = (dexPaths != null && !dexPaths.isEmpty()) ? dexPaths.get(0) : null;

        File archive = firstExistingFile(
                dexIntent.getStringExtra("zipFilePath"),
                dexIntent.getStringExtra("apkPath"));
        if (archive == null && !TextUtils.isEmpty(firstDexPath)) {
            archive = DexTools.archiveForStagedFile(firstDexPath);
        }
        if (archive != null && archive.isFile() && archive.canRead()) {
            try (ZipFile zf = new ZipFile(archive)) {
                if (zf.getEntry("resources.arsc") != null) {
                    return new Target(
                            archive,
                            null,
                            Collections.emptyList(),
                            "apk:" + canonicalPath(archive),
                            archive.getName());
                }
            } catch (Exception ignored) {
            }
            return null;
        }

        if (!TextUtils.isEmpty(firstDexPath)) {
            File dexFile = new File(firstDexPath);
            if (DexWorkspaceStore.workspaceFor(dexFile) != null) {
                return null;
            }
            File parent = dexFile.getParentFile();
            if (parent != null) {
                File arsc = findLocalArscCandidate(parent);
                if (arsc == null && "dex".equals(parent.getName()) && parent.getParentFile() != null) {
                    arsc = findLocalArscCandidate(parent.getParentFile());
                }
                if (arsc != null && arsc.getParentFile() != null) {
                    File scopeDir = arsc.getParentFile();
                    return new Target(
                            null,
                            arsc,
                            Collections.emptyList(),
                            "dir:" + canonicalPath(scopeDir),
                            scopeDir.getName());
                }
            }
        }
        return null;
    }

    /**
     * Resolves companion DEX entries/files for an {@link ArscEditorPlusActivity} session,
     * or {@code null} when no companion DEX files exist.
     */
    public static Target resolveDexFromArsc(Intent arscIntent, File arscFile, File apkFile) {
        File archive = apkFile;
        if (archive == null && arscIntent != null) {
            archive = firstExistingFile(
                    arscIntent.getStringExtra("apkPath"),
                    arscIntent.getStringExtra("zipFilePath"));
        }
        if (archive != null && archive.isFile() && archive.canRead()) {
            List<String> dexEntries = new ArrayList<>();
            try (ZipFile zf = new ZipFile(archive)) {
                Enumeration<? extends ZipEntry> entries = zf.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (entry.isDirectory()) continue;
                    String name = entry.getName();
                    if (DEX_ENTRY_PATTERN.matcher(name).matches()) {
                        dexEntries.add(name);
                    }
                }
            } catch (Exception ignored) {
                return null;
            }
            if (dexEntries.isEmpty()) return null;
            dexEntries.sort(Comparator.comparingInt(ApkEditorSwitcher::dexOrderIndex));
            return new Target(
                    archive,
                    null,
                    dexEntries,
                    "apk:" + canonicalPath(archive),
                    archive.getName());
        }

        if (arscFile != null && arscFile.getParentFile() != null) {
            File parent = arscFile.getParentFile();
            if (parent.getName().startsWith(ARSC_SWITCH_CACHE_PREFIX)) {
                return null;
            }
            List<File> localDex = new ArrayList<>();
            collectLocalDexFiles(parent, localDex);
            File dexSubdir = new File(parent, "dex");
            if (dexSubdir.isDirectory()) {
                collectLocalDexFiles(dexSubdir, localDex);
            }
            if (!localDex.isEmpty()) {
                localDex.sort(Comparator.comparingInt(f -> dexOrderIndex(f.getName())));
                List<String> dexPaths = new ArrayList<>(localDex.size());
                for (File f : localDex) {
                    dexPaths.add(f.getAbsolutePath());
                }
                return new Target(
                        null,
                        parent,
                        dexPaths,
                        "dir:" + canonicalPath(parent),
                        parent.getName());
            }
        }
        return null;
    }

    /** Switches from Dex Editor Plus to ARSC Editor Plus for {@code target}, preserving state. */
    public static void switchDexToArsc(BaseActivity dexActivity, Target target) {
        if (dexActivity == null || target == null
                || dexActivity.isFinishing() || dexActivity.isDestroyed()) {
            return;
        }
        if (!SWITCH_IN_FLIGHT.compareAndSet(false, true)) return;

        MinimizedEditors.CompanionRestore restore = MinimizedEditors.takeCompanionRestore(
                ArscEditorPlusActivity.class, target.scopeKey);
        if (restore != null) {
            try {
                performCompanionLaunch(dexActivity, restore.intent, target.scopeKey, restore, null);
            } finally {
                SWITCH_IN_FLIGHT.set(false);
            }
            return;
        }

        if (target.directSiblingFile != null) {
            try {
                Intent arscIntent = new Intent(dexActivity, ArscEditorPlusActivity.class)
                        .putExtra("path", target.directSiblingFile.getAbsolutePath())
                        .putExtra("arscMode", ArscEditorPlusActivity.MODE_PLUS)
                        .putExtra(MinimizedEditors.EXTRA_SWITCH_SCOPE_KEY, target.scopeKey);
                performCompanionLaunch(dexActivity, arscIntent, target.scopeKey, null, null);
            } finally {
                SWITCH_IN_FLIGHT.set(false);
            }
            return;
        }

        if (target.archiveFile == null) {
            SWITCH_IN_FLIGHT.set(false);
            return;
        }

        Extensions.showMessage(dexActivity, R.string.loading);
        AppExecutors.io().execute(() -> {
            boolean posted = false;
            try {
                cleanOldArscCache(dexActivity.getCacheDir());
                File outDir = new File(dexActivity.getCacheDir(),
                        ARSC_SWITCH_CACHE_PREFIX + System.currentTimeMillis());
                if (!outDir.exists() && !outDir.mkdirs()) {
                    throw new IOException("Cannot create cache dir: " + outDir);
                }
                File outFile = new File(outDir, "resources.arsc");
                extractEntry(target.archiveFile, "resources.arsc", outFile);

                posted = MAIN_HANDLER.post(() -> {
                    try {
                        if (dexActivity.isFinishing() || dexActivity.isDestroyed()) {
                            return;
                        }
                        Intent arscIntent = new Intent(dexActivity, ArscEditorPlusActivity.class)
                                .putExtra("path", outFile.getAbsolutePath())
                                .putExtra("apkPath", target.archiveFile.getAbsolutePath())
                                .putExtra("zipEntryPath", "resources.arsc")
                                .putExtra("arscMode", ArscEditorPlusActivity.MODE_PLUS)
                                .putExtra(MinimizedEditors.EXTRA_SWITCH_SCOPE_KEY, target.scopeKey);
                        performCompanionLaunch(dexActivity, arscIntent, target.scopeKey, null, null);
                    } finally {
                        SWITCH_IN_FLIGHT.set(false);
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(dexActivity, () ->
                        new ErrorUtil(dexActivity).showError(e));
            } finally {
                if (!posted) {
                    SWITCH_IN_FLIGHT.set(false);
                }
            }
        });
    }

    /** Switches from ARSC Editor Plus to Dex Editor Plus for {@code target}, preserving state. */
    public static void switchArscToDex(BaseActivity arscActivity, Target target) {
        if (arscActivity == null || target == null
                || arscActivity.isFinishing() || arscActivity.isDestroyed()) {
            return;
        }
        if (!SWITCH_IN_FLIGHT.compareAndSet(false, true)) return;

        MinimizedEditors.CompanionRestore restore = MinimizedEditors.takeCompanionRestore(
                DexEditorActivity.class, target.scopeKey);
        if (restore != null) {
            try {
                performCompanionLaunch(arscActivity, restore.intent, target.scopeKey, restore, null);
            } finally {
                SWITCH_IN_FLIGHT.set(false);
            }
            return;
        }

        List<String> entries = target.dexEntryNames;
        if (entries.isEmpty()) {
            SWITCH_IN_FLIGHT.set(false);
            return;
        }
        if (entries.size() == 1) {
            launchFreshDex(arscActivity, target, entries);
            return;
        }

        CharSequence[] labels = new CharSequence[entries.size()];
        boolean[] checked = new boolean[entries.size()];
        Arrays.fill(checked, true);
        for (int i = 0; i < entries.size(); i++) {
            labels[i] = target.archiveFile != null
                    ? entries.get(i)
                    : new File(entries.get(i)).getName();
        }

        final boolean[] launched = new boolean[1];
        MaterialAlertDialogBuilder builder = BaseDialog.builder(arscActivity)
                .setTitle(R.string.dex_editor_plus)
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setNeutralButton(R.string.menu_select_all, null)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, which) -> {
                    ArrayList<String> selected = new ArrayList<>();
                    for (int i = 0; i < entries.size(); i++) {
                        if (checked[i]) selected.add(entries.get(i));
                    }
                    if (selected.isEmpty()) {
                        SWITCH_IN_FLIGHT.set(false);
                        MpFeedback.show(arscActivity,
                                arscActivity.getString(R.string.translation_select_at_least_one), null);
                        return;
                    }
                    launched[0] = true;
                    launchFreshDex(arscActivity, target, selected);
                })
                .setOnDismissListener(d -> {
                    if (!launched[0]) {
                        SWITCH_IN_FLIGHT.set(false);
                    }
                });
        try {
            AlertDialog dialog = DialogUtil.showHorizontal(builder);
            Button selectAllBtn = dialog.getButton(DialogInterface.BUTTON_NEUTRAL);
            if (selectAllBtn != null) {
                selectAllBtn.setOnClickListener(v -> {
                    boolean allChecked = true;
                    for (boolean c : checked) {
                        if (!c) {
                            allChecked = false;
                            break;
                        }
                    }
                    boolean next = !allChecked;
                    ListView lv = dialog.getListView();
                    for (int i = 0; i < checked.length; i++) {
                        checked[i] = next;
                        if (lv != null) lv.setItemChecked(i, next);
                    }
                });
            }
        } catch (Exception e) {
            SWITCH_IN_FLIGHT.set(false);
            new ErrorUtil(arscActivity).showError(e);
        }
    }

    private static void launchFreshDex(BaseActivity arscActivity, Target target,
                                       List<String> selectedEntries) {
        if (target.archiveFile == null) {
            try {
                Intent dexIntent = new Intent(arscActivity, DexEditorActivity.class)
                        .putStringArrayListExtra("SelectedDexFiles", new ArrayList<>(selectedEntries))
                        .putExtra(MinimizedEditors.EXTRA_SWITCH_SCOPE_KEY, target.scopeKey);
                performCompanionLaunch(arscActivity, dexIntent, target.scopeKey, null, null);
            } finally {
                SWITCH_IN_FLIGHT.set(false);
            }
            return;
        }

        Extensions.showMessage(arscActivity, R.string.loading);
        AppExecutors.io().execute(() -> {
            ArrayList<String> leasedPaths = new ArrayList<>();
            boolean posted = false;
            try {
                DexTools.DexPreExtract pre = DexTools.preExtractAllDex(
                        arscActivity, target.archiveFile, false);
                pre.done.await();
                if (pre.error != null) {
                    throw new IOException(pre.error);
                }
                for (String entryName : selectedEntries) {
                    File f = new File(pre.outputDir, entryName);
                    if (!f.isFile()) {
                        extractEntry(target.archiveFile, entryName, f);
                    }
                    if (!f.isFile()) {
                        throw new IOException("Missing extracted DEX: " + entryName);
                    }
                    DexWorkspaceStore.keepForResult(f);
                    leasedPaths.add(f.getAbsolutePath());
                }

                posted = MAIN_HANDLER.post(() -> {
                    try {
                        if (arscActivity.isFinishing() || arscActivity.isDestroyed()) {
                            releaseDexLeases(leasedPaths);
                            return;
                        }
                        Intent dexIntent = new Intent(arscActivity, DexEditorActivity.class)
                                .putStringArrayListExtra("SelectedDexFiles", leasedPaths)
                                .putExtra("zipFilePath", target.archiveFile.getAbsolutePath())
                                .putExtra("apkPath", target.archiveFile.getAbsolutePath())
                                .putExtra(MinimizedEditors.EXTRA_SWITCH_SCOPE_KEY, target.scopeKey);
                        if (selectedEntries.size() == 1) {
                            dexIntent.putExtra("zipEntryPath", selectedEntries.get(0));
                        }
                        performCompanionLaunch(arscActivity, dexIntent, target.scopeKey, null,
                                () -> releaseDexLeases(leasedPaths));
                    } finally {
                        SWITCH_IN_FLIGHT.set(false);
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(arscActivity, () ->
                        new ErrorUtil(arscActivity).showError(e));
            } finally {
                if (!posted) {
                    releaseDexLeases(leasedPaths);
                    SWITCH_IN_FLIGHT.set(false);
                }
            }
        });
    }

    private static void performCompanionLaunch(BaseActivity currentActivity, Intent targetIntent,
                                               String scopeKey,
                                               MinimizedEditors.CompanionRestore restoreTicket,
                                               Runnable extraRollback) {
        MinimizedEditors.Item parked = MinimizedEditors.parkForCompanionSwitch(
                currentActivity, currentActivity.resolveMinimizeTitle(), scopeKey);
        try {
            currentActivity.launchCompanionEditor(targetIntent);
        } catch (Exception e) {
            MinimizedEditors.rollbackCompanionPark(parked);
            currentActivity.onCompanionSwitchRollback();
            MinimizedEditors.rollbackCompanionRestore(restoreTicket);
            if (extraRollback != null) extraRollback.run();
            Extensions.showMessage(currentActivity, String.valueOf(e.getMessage()));
        }
    }

    private static void releaseDexLeases(List<String> paths) {
        for (String p : paths) {
            DexWorkspaceStore.finishResult(new File(p));
        }
    }

    private static File findLocalArscCandidate(File dir) {
        if (dir == null || !dir.isDirectory()) return null;
        File arsc = new File(dir, "resources.arsc");
        return arsc.isFile() && arsc.canRead() ? arsc : null;
    }

    private static void collectLocalDexFiles(File dir, List<File> out) {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child != null && child.isFile() && child.canRead()
                    && DEX_ENTRY_PATTERN.matcher(child.getName()).matches()) {
                out.add(child);
            }
        }
    }

    private static int dexOrderIndex(String name) {
        if (name == null) return Integer.MAX_VALUE;
        Matcher m = DEX_ENTRY_PATTERN.matcher(name);
        if (!m.matches()) return Integer.MAX_VALUE;
        String num = m.group(1);
        if (num == null || num.isEmpty()) return 1;
        try {
            return Integer.parseInt(num);
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    private static File firstExistingFile(String... candidates) {
        for (String path : candidates) {
            if (TextUtils.isEmpty(path)) continue;
            File f = new File(path);
            if (f.isFile() && f.canRead()) return f;
        }
        return null;
    }

    private static String canonicalPath(File file) {
        try {
            return file.getCanonicalPath();
        } catch (Exception e) {
            return file.getAbsolutePath();
        }
    }

    private static void extractEntry(File archive, String entryName, File outFile) throws IOException {
        try (ZipFile zf = new ZipFile(archive)) {
            ZipEntry entry = zf.getEntry(entryName);
            if (entry == null) throw new IOException("Missing entry: " + entryName);
            long expected = entry.getSize();
            byte[] buf = new byte[65536];
            try (InputStream is = zf.getInputStream(entry);
                 FileOutputStream fos = new FileOutputStream(outFile)) {
                int read;
                while ((read = is.read(buf)) != -1) fos.write(buf, 0, read);
            }
            if (!outFile.isFile() || (expected > 0 && outFile.length() != expected)) {
                throw new IOException("Extract failed: " + outFile.getAbsolutePath());
            }
        }
    }

    private static void cleanOldArscCache(File cacheDir) {
        if (cacheDir == null || !cacheDir.isDirectory()) return;
        File[] entries = cacheDir.listFiles();
        if (entries == null) return;
        long cutoff = System.currentTimeMillis() - ARSC_CACHE_TTL_MS;
        for (File f : entries) {
            if (f != null && f.isDirectory()
                    && f.getName().startsWith(ARSC_SWITCH_CACHE_PREFIX)
                    && f.lastModified() < cutoff) {
                deleteRecursive(f);
            }
        }
    }

    private static void deleteRecursive(File file) {
        if (file == null) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
