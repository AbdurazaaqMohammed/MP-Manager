package io.github.abdurazaaqmohammed.re.api;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;

import java.io.File;

import androidx.annotation.Nullable;

/**
 * The slice of host capability the reverse-engineering domain needs from the
 * file-manager shell. Declared here so domain classes depend on this
 * interface instead of {@code ui.main.MainActivity} — the dependency direction
 * the domain-boundary rules require (see {@code docs/archive/DOMAIN_BOUNDARIES_PLAN.md}).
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
