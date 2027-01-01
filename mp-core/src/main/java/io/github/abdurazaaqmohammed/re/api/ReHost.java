package io.github.abdurazaaqmohammed.re.api;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;

import java.io.File;

import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.re.api.CfgGraph;

/**
 * The slice of host capability the reverse-engineering domain needs from the
 * file-manager shell. Declared here so domain classes depend on this
 * interface instead of {@code ui.main.MainActivity} — the dependency direction
 * the domain-boundary rules require (see {@code docs/DOMAIN_BOUNDARIES_PLAN.md}).
 *
 * <p>Composes instead of extending: {@link #context()} exposes the platform
 * surface (resources, cache dir), the remaining methods cover the
 * shell-specific surface. Every method has a concrete consumer inside the
 * domain today. MainActivity implements this interface with its existing
 * public members, so host call-sites keep their behavior.</p>
 */
public interface ReHost {

    /** The Android context behind this host (Activity in the current shell). */
    Context context();

    /** Main thread of the host UI (mirrors MainActivity.handler). */
    Handler uiHandler();

    /** Active host theme id (mirrors MainActivity.theme). */
    int theme();

    /** True when a zip entry is a binary drawable XML (false when no shell overrides). */
    default boolean isDrawableXmlEntry(java.io.File zipFile, String entryPath) {
        return false;
    }

    /** Intent to open a dex diff in the host compare screen; null when unsupported. */
    default android.content.Intent dexCompareIntentForFile(java.io.File diffFile) {
        return null;
    }

    /** Intent for the native RE screen; null when unsupported. */
    default android.content.Intent nativeReIntentForFile(java.io.File file, java.io.File originalFile,
                                                         java.io.File archive, String entry) {
        return null;
    }

    /**
     * Intent for the SO editor screen with full context; null when
     * unsupported. The host owns the extras and the function target.
     */
    @Nullable
    default android.content.Intent soEditorIntentForFile(java.io.File soFile, @Nullable java.io.File originalFile,
                                                         @Nullable java.io.File archive, @Nullable String entry,
                                                         long functionAddress) {
        return null;
    }

    /**
     * Intent for the ARSC editor screens; null when unsupported.
     * Editor mode targets the standalone editor screen; plus and querier
     * modes target the plus screen. Translate is handled by callers through
     * {@link #arscTranslationIntent}. Host owns extras.
     */
    @Nullable
    default android.content.Intent arscEditorIntentForFile(Context context, String mode, java.io.File arscFile,
                                                           @Nullable java.io.File apkFile, @Nullable String entryPath,
                                                           @Nullable String sourceFilePath) {
        return null;
    }

    /** Shows the native CFG dialog for a built graph; no-op when unsupported. */
    default void showNativeCfgDialog(android.app.Activity activity, String title, CfgGraph cfg) {
    }

    /** Show a drawable preview dialog with an "edit source" fallback action. */
    default void showDrawablePreviewDialog(java.io.File zipFile, String entryPath,
                                           Runnable onOpenInEditor) {
        if (onOpenInEditor != null) onOpenInEditor.run();
    }

    /** Short localized permission comment for manifest annotations; null when unknown. */
    default String resolvePermissionShortComment(String permission) {
        return null;
    }

    /** Open the Flutter tools dialog for a library from the host UI. */
    default void showFlutterToolsDialog(android.app.Activity activity, java.io.File libFile,
                                        String fileName) {
    }

    /**
     * Shows the decompile options dialog for extracted dex files.
     * The host uses its own activity for the dialog and feedback.
     * The dialog offers java mode, zip export, and directory export.
     */
    void promptDecompileAction(java.util.List<java.io.File> dexFiles, @Nullable java.io.File zipFile,
                               String baseName, Runnable onBrowseJava);

    /**
     * Makes sure the Frida engine bundle is cached for the patching dialogs.
     * Offers the download when the bundle is missing, then runs the callback.
     */
    void ensureFridaBundle(Runnable onReady);

    /**
     * Makes sure the frida-inject binary and the agent script are cached.
     * Offers the download when a file is missing, then runs the callback.
     */
    void ensureFridaInject(Runnable onReady);

    /** Reloads the file listing of the given pane in place. */
    void loadFolderInPane(File folder, boolean pane1);

    /** Reloads a browsable archive into the given pane. */
    void loadZipFolderInPane(File zipFile, String path, boolean pane1, boolean addToHistory);

    /** Refreshes the visible listing after a background write (mirrors refreshPane). */
    void refreshPane(boolean pane1);

    /** Refreshes every visible pane (mirrors MainActivity.refreshAllPanes). */
    default void refreshAllPanes() {
        refreshPane(true);
        refreshPane(false);
    }

    /**
     * String resource of the host context (mirrors MainActivity.rss, which
     * stores getResources()). Used where host code read the field directly.
     */
    default android.content.res.Resources rss() {
        return context().getResources();
    }

    /**
     * Refreshes the visible listing after a change while preserving scroll,
     * optionally following (highlighting) one item by name. Hosts with a
     * pane implementation override this; the default keeps pane refresh.
     */
    default void refreshPaneAfterChange(boolean pane1, @Nullable String followName) {
        refreshPane(pane1);
    }

    /**
     * Host flow for an edited file coming back from a tool: offers the
     * "update the archive?" prompt and refreshes the pane.
     */
    void handleModifiedFileResult(Uri uri);

    /** Records the archive a staged file came from for the update flow. */
    void noteArchiveParent(File staged, File outer, String entryPath);

    /** Current folder of each pane (mirrors MainActivity.pane1/2Folder). */
    @Nullable
    File paneFolder(boolean pane1);

    /**
     * Starts an activity the host receives a result from (the archive-update
     * flow uses {@link ReContract#REQUEST_CODE_MODIFIED_FILE}).
     */
    void startActivityForResult(Intent intent, int requestCode);
}
