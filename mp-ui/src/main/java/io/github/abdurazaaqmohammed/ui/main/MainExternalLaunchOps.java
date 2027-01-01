package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.ui.editor.EditorTasks;



import android.content.Intent;

import androidx.activity.result.ActivityResult;




import java.util.function.Consumer;


final class MainExternalLaunchOps {
    private final MainActivity main;

    MainExternalLaunchOps(MainActivity activity) {
        this.main = activity;
    }

    /** Launches an external file-plugin activity; result goes to cb (may be null). */
    void launchExternalFile(Intent intent, Consumer<ActivityResult> cb) {
        if (main.pendingExternalFile != null) {
            if (cb != null) cb.accept(null);
            return;
        }
        try {
            main.pendingExternalFile = cb;
            main.externalFileLauncher.launch(intent);
        } catch (Exception ignored) {
            main.pendingExternalFile = null;
            if (cb != null) cb.accept(null);
        }
    }

    /** Launches an external APK-plugin activity; result goes to cb (may be null). */
    void launchExternalApk(Intent intent, Consumer<ActivityResult> cb) {
        if (main.pendingExternalApk != null) {
            if (cb != null) cb.accept(null);
            return;
        }
        try {
            main.pendingExternalApk = cb;
            main.externalApkLauncher.launch(intent);
        } catch (Exception ignored) {
            main.pendingExternalApk = null;
            if (cb != null) cb.accept(null);
        }
    }

    /** Launches an external setting config activity; result goes to cb (may be null). */
    void launchExternalSetting(Intent intent, Consumer<ActivityResult> cb) {
        if (main.pendingExternalSetting != null) {
            if (cb != null) cb.accept(null);
            return;
        }
        try {
            main.pendingExternalSetting = cb;
            main.externalSettingLauncher.launch(intent);
        } catch (Exception ignored) {
            main.pendingExternalSetting = null;
            if (cb != null) cb.accept(null);
        }
    }

    void checkPendingEditorResult(Intent intent) {
        if (intent != null && intent.hasExtra("pending_editor_request")) {
            int req = intent.getIntExtra("pending_editor_request", -1);
            int code = intent.getIntExtra("pending_editor_code", main.RESULT_CANCELED);
            Intent data = intent.getParcelableExtra("pending_editor_data");
            long seq = intent.getLongExtra("pending_editor_seq", -1L);
            intent.removeExtra("pending_editor_request");
            intent.removeExtra("pending_editor_code");
            intent.removeExtra("pending_editor_data");
            intent.removeExtra("pending_editor_seq");
            // Only dispatch the forwarded result if this call actually claimed
            // it from the queue. EditorTasks.finished may have already removed
            // and dispatched the same result via its DecorView post callback;
            // dispatching unconditionally here would deliver it twice.
            // A negative seq falls back to the oldest queued result.
            EditorTasks.Result claimed = seq >= 0
                    ? EditorTasks.getAndClearPendingResult(seq)
                    : (req >= 0 ? EditorTasks.getAndClearPendingResult() : null);
            if (claimed != null && req >= 0) {
                main.handler.post(() -> main.dispatchEditorResult(req, code, data));
            }
        }
        // Drain every queued result: independent windows can finish several
        // editors with the same requestCode before this activity resumes.
        EditorTasks.Result res;
        while ((res = EditorTasks.getAndClearPendingResult()) != null) {
            if (res.request >= 0) {
                EditorTasks.Result pending = res;
                main.handler.post(() -> main.dispatchEditorResult(pending.request, pending.code, pending.data));
            }
        }
    }
}
