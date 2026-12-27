package io.github.abdurazaaqmohammed.ui.editor.dex;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.lifecycle.ViewModel;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.editor.DocumentId;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.domain.editor.EditorSessionFactory;
import io.github.abdurazaaqmohammed.domain.editor.SaveResult;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexTreePort;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexTreeFactory;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexWorkspaceRepository;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Keeps the DEX tree and its files alive across configuration changes and minimized tasks. */
public class DexEditorSession extends ViewModel {
    private static final String WORKSPACE_EXTRA = "dexEditorWorkspace";
    private final List<DexWorkspaceRepository.Lease> inputs = new ArrayList<>();
    private final DexWorkspaceRepository workspaces;
    private final EditorSessionFactory editorSessionFactory;
    private final io.github.abdurazaaqmohammed.domain.editor.dex.DexTreeFactory dexTreeFactory;
    private DexWorkspaceRepository.Lease workspace;
    private List<String> paths;
    private final Object loadLock = new Object();
    private volatile DexTreePort tree;
    private volatile boolean closed;
    private volatile boolean finishedCleanly;
    private volatile boolean parked;

    private final java.util.Map<String, EditorSession> editorSessions = new java.util.HashMap<>();

    // Save futures are owned separately from editor sessions: closing a session
    // must never complete an in-flight save.
    private final java.util.Map<String, CompletableFuture<SaveResult>> saveFutures =
            new java.util.HashMap<>();

    public DexEditorSession() {
        this(ServiceLocator.get().dexWorkspaceRepository(),
                ServiceLocator.get().editorSessionFactory(),
                ServiceLocator.get().dexTreeFactory());
    }

    DexEditorSession(DexWorkspaceRepository workspaces) {
        this(workspaces, ServiceLocator.get().editorSessionFactory(),
                ServiceLocator.get().dexTreeFactory());
    }

    DexEditorSession(DexWorkspaceRepository workspaces, EditorSessionFactory editorSessionFactory,
                     io.github.abdurazaaqmohammed.domain.editor.dex.DexTreeFactory dexTreeFactory) {
        this.workspaces = workspaces;
        this.editorSessionFactory = editorSessionFactory;
        this.dexTreeFactory = dexTreeFactory;
    }

    public synchronized void trackSave(String documentKey, CompletableFuture<SaveResult> future) {
        saveFutures.put(documentKey, future);
    }

    public synchronized CompletableFuture<SaveResult> existingSave(String documentKey) {
        return saveFutures.get(documentKey);
    }

    public synchronized void clearSave(String documentKey) {
        saveFutures.remove(documentKey);
    }

    public synchronized EditorSession obtainEditorSession(String documentKey, String initialText) {
        EditorSession s = editorSessions.get(documentKey);
        if (s == null) {
            s = editorSessionFactory.create(new DocumentId("dex:" + documentKey), initialText);
            editorSessions.put(documentKey, s);
        }
        return s;
    }

    public synchronized EditorSession existingEditorSession(String documentKey) {
        return editorSessions.get(documentKey);
    }

    public synchronized void closeEditorSession(String documentKey) {
        EditorSession s = editorSessions.remove(documentKey);
        if (s != null) s.close();
    }

    public synchronized void closeAllEditorSessions() {
        for (EditorSession s : editorSessions.values()) s.close();
        editorSessions.clear();
    }

    public synchronized void initialize(Context context, Intent intent, Bundle state) throws IOException {
        if (workspace != null) return;
        paths = intent.getStringArrayListExtra("SelectedDexFiles");
        workspaces.initialize(context.getFilesDir());
        if (paths == null || paths.isEmpty()) throw new IOException("No DEX files provided");
        String previous = state == null ? null : state.getString(WORKSPACE_EXTRA);
        if (previous == null) previous = intent.getStringExtra(WORKSPACE_EXTRA);
        File directory = previous == null ? null : workspaces.workspaceFor(new File(previous));
        File root = new File(context.getFilesDir(), DexWorkspaceRepository.ROOT_NAME).getCanonicalFile();
        if (directory != null && directory.getParentFile().equals(root)
                && directory.getName().startsWith(DexWorkspaceRepository.EDITOR_PREFIX) && directory.isDirectory()) {
            workspace = workspaces.retain(directory);
        } else {
            workspace = workspaces.create(context.getFilesDir(), DexWorkspaceRepository.EDITOR_PREFIX);
        }
        intent.putExtra(WORKSPACE_EXTRA, workspace.directory().getPath());
        // Claim before consuming a launch/result lease; a deferred delete may already be queued.
        for (String path : paths) inputs.add(workspaces.retain(new File(path)));
        for (String path : paths) workspaces.finishResult(new File(path));
        workspaces.cleanup(context.getFilesDir(), context.getCacheDir());
    }

    public DexTreePort load() throws Exception {
        synchronized (loadLock) {
            if (closed) throw new IOException("DEX editor session has closed");
            if (tree == null) tree = dexTreeFactory.create(
                    paths, workspace.directory().getPath());
            return tree;
        }
    }

    public DexTreePort tree() {
        return tree;
    }

    public synchronized String workDir() {
        return workspace == null ? null : workspace.directory().getPath();
    }

    public void saveWorkspace(Bundle state) {
        state.putString(WORKSPACE_EXTRA, workDir());
    }

    public boolean isClosed() {
        return closed;
    }

    public void setFinishedCleanly(boolean finished) {
        finishedCleanly = finished;
    }

    public void setParked(boolean parked) {
        this.parked = parked;
    }

    /** Transfers live workspace leases and loaded tree from a minimized session. */
    public synchronized void adoptFrom(DexEditorSession other) {
        if (other == null || other == this || workspace != null) return;
        synchronized (other) {
            synchronized (other.loadLock) {
                synchronized (loadLock) {
                    if (other.closed || other.workspace == null) return;
                    this.workspace = other.workspace;
                    this.inputs.addAll(other.inputs);
                    // Move input paths so the parked holder cannot finish them.
                    this.paths = other.paths;
                    this.tree = other.tree;
                    // Move sessions so the parked session cannot close or retain them.
                    this.editorSessions.putAll(other.editorSessions);
                    other.editorSessions.clear();
                    // Move save futures so in-flight saves stay observable.
                    this.saveFutures.putAll(other.saveFutures);
                    other.saveFutures.clear();
                    other.workspace = null;
                    other.inputs.clear();
                    other.paths = null;
                    other.tree = null;
                    other.parked = false;
                    this.parked = false;
                    this.finishedCleanly = false;
                    this.closed = false;
                }
            }
        }
    }

    public void discardParked() {
        parked = false;
        finishedCleanly = true;
        onCleared();
    }

    public synchronized void keepResult() {
        if (paths != null) for (String path : paths) workspaces.keepForResult(new File(path));
    }

    @Override
    protected void onCleared() {
        if (parked) return;
        closed = true;
        // Final shutdown closes every document session. Keep parked sessions alive.
        closeAllEditorSessions();
        // Loading or a final autosave may still own the tree; never block the UI to join it.
        AppExecutors.io().execute(() -> {
            synchronized (loadLock) {
                if (tree != null) tree.clearAll();
                tree = null;
                if (workspace != null) {
                    if (finishedCleanly) workspaces.deleteWhenUnused(workspace.directory());
                    workspace.close();
                }
                // Mark before releasing inputs so discard and delayed result delivery both clean safely.
                if (finishedCleanly && paths != null) {
                    for (String path : paths) workspaces.finishEditorInput(new File(path));
                }
                for (DexWorkspaceRepository.Lease input : inputs) input.close();
                inputs.clear();
            }
        });
    }
}
