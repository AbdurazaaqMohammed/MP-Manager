package io.github.abdurazaaqmohammed.feature.webpreview.ui;

import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.LiveCodingWorkspace;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.WorkspaceStateManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;

/**
 * Tool A: Live Reload — Mobile Live Coding Workspace combining live WebView preview,
 * syntax-highlighted Sora CodeEditor, project-scoped file explorer, bidirectional
 * code-to-preview tracking, and independent full-screen panel controls.
 */
public class LiveReloadActivity extends BaseActivity {

    /** Only this small token goes into the Bundle; buffers live in a private cache file. */
    private static final String EXTRA_SNAPSHOT_ID = "wp_lc_snapshot_id";

    private LiveCodingWorkspace workspace;
    private long snapshotId;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_web_live_reload);

        snapshotId = savedInstanceState != null
                ? savedInstanceState.getLong(EXTRA_SNAPSHOT_ID, 0L) : 0L;
        ParkedLiveReloadState parked = takeParkedState(ParkedLiveReloadState.class);
        WorkspaceStateManager.Snapshot restored = (parked != null && parked.snapshot != null)
                ? parked.snapshot : (snapshotId != 0L ? readSnapshot(snapshotId) : null);
        if (snapshotId == 0L) snapshotId = System.currentTimeMillis();

        View root = findViewById(R.id.lr_root);
        workspace = new LiveCodingWorkspace(this, root);
        workspace.initializeFromIntent(getIntent(), restored);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (workspace != null && workspace.handleBackPressed()) {
                    return;
                }
                setEnabled(false);
                getOnBackPressedDispatcher().onBackPressed();
            }
        });
        EditorLongPressHints.showMinimizeOnlyHint(this, "live_reload", R.string.tool_web_live_reload_title);
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (workspace != null) {
            workspace.onConfigurationChanged(newConfig);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (workspace != null) workspace.onResume();
    }

    @Override
    protected void onPause() {
        if (workspace != null) workspace.onPause();
        super.onPause();
    }

    @Override
    protected String getMinimizeTitle() {
        return MinimizedEditors.composeLabel(this, R.string.tool_web_live_reload_title,
                workspace != null ? workspace.getActiveProjectName() : null);
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        return new ParkedLiveReloadState(workspace != null ? workspace.captureSnapshot() : null);
    }

    public void minimizeFromWorkspace() {
        MinimizedEditors.minimize(this, getMinimizeTitle());
    }

    private static final class ParkedLiveReloadState implements MinimizedEditors.ParkedState {
        final WorkspaceStateManager.Snapshot snapshot;

        ParkedLiveReloadState(WorkspaceStateManager.Snapshot snapshot) {
            this.snapshot = snapshot;
        }

        @Override
        public void discard() {
        }
    }

    @Override
    protected boolean shouldAutoMinimize() {
        // Workspace has no ParkedState representation; silently minimizing it
        // would strand the task with no way to recover its unsaved buffers.
        return false;
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (workspace != null && snapshotId != 0L) {
            writeSnapshot(snapshotId, workspace.captureSnapshot());
            state.putLong(EXTRA_SNAPSHOT_ID, snapshotId);
        }
    }

    @Override
    protected void onDestroy() {
        if (workspace != null) workspace.destroy();
        if (!isChangingConfigurations() && snapshotId != 0L) deleteSnapshot(snapshotId);
        super.onDestroy();
    }

    private File snapshotFile(long id) {
        return new File(getCacheDir(), "wp_lc_snapshot_" + id + ".ser");
    }

    private void writeSnapshot(long id, WorkspaceStateManager.Snapshot snapshot) {
        File file = snapshotFile(id);
        try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(file))) {
            out.writeObject(snapshot);
        } catch (Exception ignored) {
        }
    }

    private WorkspaceStateManager.Snapshot readSnapshot(long id) {
        File file = snapshotFile(id);
        if (!file.isFile()) return null;
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(file))) {
            Object value = in.readObject();
            return value instanceof WorkspaceStateManager.Snapshot ? (WorkspaceStateManager.Snapshot) value : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void deleteSnapshot(long id) {
        try {
            snapshotFile(id).delete();
        } catch (Exception ignored) {
        }
    }
}
