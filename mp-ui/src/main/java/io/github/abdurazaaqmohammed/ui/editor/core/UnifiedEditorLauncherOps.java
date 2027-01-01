package io.github.abdurazaaqmohammed.ui.editor.core;
import android.app.Activity;
import android.content.Context;
import android.util.Log;
import androidx.activity.result.ActivityResult;
import androidx.annotation.Nullable;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.editor.text.CustomSyntaxInfo;
import io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import java.util.concurrent.ConcurrentHashMap;
/** Result-launcher callbacks and resume extras extracted from UnifiedEditorFragment (W-13 UEF siege). */
final class UnifiedEditorLauncherOps {
    private UnifiedEditorLauncherOps() { }
    private static final ConcurrentHashMap<String, String> COMPLETED_JSON_TRANSLATIONS = new ConcurrentHashMap<>();

    static void deliverCompletedJsonTranslation(@Nullable String path, @Nullable String jsonText) {
        if (path != null && !path.isEmpty() && jsonText != null) {
            COMPLETED_JSON_TRANSLATIONS.put(path, jsonText);
        }
    }

    static void onExternalEditorResult(UnifiedEditorFragment fragment, ActivityResult result) {
        try {
            if (fragment.currentActionWindow != null) {
                fragment.currentActionWindow.applyExternalEditorResult(
                        result.getResultCode(), result.getData());
            }
        } catch (Exception ignored) {
        }
    }

    static void onSyntaxExportResult(UnifiedEditorFragment fragment, ActivityResult result) {
        if (result == null || result.getResultCode() != Activity.RESULT_OK
                || result.getData() == null || result.getData().getData() == null) {
            return;
        }
        Context ctx = fragment.getContext();
        if (ctx == null || fragment.pendingExportSyntaxScope == null) return;
        final Context appContext = ctx.getApplicationContext();
        final String scope = fragment.pendingExportSyntaxScope;
        final String label = fragment.pendingExportSyntaxLabel != null ? fragment.pendingExportSyntaxLabel : scope;
        final boolean isCustom = fragment.pendingExportSyntaxCustom;
        final boolean asMtsx = fragment.pendingExportAsMtsx;
        final android.net.Uri destUri = result.getData().getData();
        AppExecutors.io().execute(() -> {
            boolean ok = false;
            try {
                io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager.exportSyntaxToUri(
                        appContext, scope, label, isCustom, asMtsx, destUri);
                ok = true;
            } catch (Exception e) {
                Log.e("UnifiedEditor", "Syntax export failed", e);
            }
            final boolean success = ok;
            Activity act = fragment.getActivity();
            if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                AppExecutors.runOnUiIfAlive(act, () -> MpFeedback.show(act,
                        success ? fragment.getString(R.string.syntax_exported, label)
                                : fragment.getString(R.string.syntax_export_failed), null));
            }
        });
    }

    static void onSyntaxImportResult(UnifiedEditorFragment fragment, ActivityResult result) {
        if (result == null || result.getResultCode() != Activity.RESULT_OK
                || result.getData() == null || result.getData().getData() == null) {
            return;
        }
        Context ctx = fragment.getContext();
        Activity act = fragment.getActivity();
        if (ctx == null) return;
        final Context appContext = ctx.getApplicationContext();
        final android.net.Uri uri = result.getData().getData();
        AppExecutors.io().execute(() -> {
            CustomSyntaxInfo imported = null;
            Exception error = null;
            try {
                imported = CustomSyntaxManager.importSyntax(appContext, uri);
            } catch (Exception e) {
                error = e;
                Log.e("UnifiedEditor", "Syntax import failed", e);
            }
            final CustomSyntaxInfo info = imported;
            final Exception err = error;
            if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                AppExecutors.runOnUiIfAlive(act, () -> {
                    if (info != null) {
                        if (fragment.pendingSyntaxImportRefresh != null) {
                            fragment.pendingSyntaxImportRefresh.run();
                        }
                        MpFeedback.show(act, fragment.getString(R.string.syntax_imported, info.displayName), null);
                    } else {
                        String reason = Exceptions.briefMessage(err);
                        MpFeedback.show(act, fragment.getString(R.string.syntax_import_failed, reason), null);
                    }
                });
            }
        });
    }

    static void onJsonTranslationResult(UnifiedEditorFragment fragment, ActivityResult result) {
        java.io.File staged = fragment.pendingJsonTranslationFile;
        fragment.pendingJsonTranslationFile = null;
        if (result == null || result.getResultCode() != Activity.RESULT_OK) {
            if (staged != null && MinimizedEditors.hasParkedJsonPath(staged.getAbsolutePath())) {
                fragment.pendingJsonTranslationFile = staged;
                return;
            }
            if (staged != null) staged.delete();
            return;
        }
        if (staged == null && result.getData() != null) {
            String path = result.getData().getStringExtra(
                    io.github.abdurazaaqmohammed.ui.editor.dex.activity.TranslationModeActivity.EXTRA_JSON_FILE);
            if (path != null && !path.isEmpty()) staged = new java.io.File(path);
        }
        if (staged == null) return;
        COMPLETED_JSON_TRANSLATIONS.remove(staged.getAbsolutePath());
        final java.io.File resultFile = staged;
        AppExecutors.io().execute(() -> {
            String updated = null;
            Exception readError = null;
            try {
                updated = UnifiedEditorFileMenuOps.readUtf8File(resultFile);
            } catch (Exception e) {
                readError = e;
                Log.e("UnifiedEditor", "Failed reading translated JSON", e);
            } finally {
                resultFile.delete();
            }
            final String finalText = updated;
            final Exception finalReadError = readError;
            Activity act = fragment.getActivity();
            if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                if (finalText != null) {
                    AppExecutors.runOnUiIfAlive(act, () -> {
                        if (fragment.editor != null && !finalText.equals(fragment.editor.getText().toString())) {
                            fragment.replaceTextUndoable(finalText);
                            if (fragment.callback != null) fragment.callback.onContentModified(fragment.className);
                            else if (act instanceof DexEditorActivity dexActivity) {
                                dexActivity.onContentModified(fragment.className);
                            }
                        }
                    });
                } else if (finalReadError != null) {
                    AppExecutors.runOnUiIfAlive(act, () -> new ErrorUtil(act).showError(finalReadError));
                }
            }
        });
    }

    static void onResume(UnifiedEditorFragment fragment) {
        Activity activity = fragment.getActivity();
        if (fragment.pendingJsonTranslationFile != null) {
            String completed = COMPLETED_JSON_TRANSLATIONS.remove(
                    fragment.pendingJsonTranslationFile.getAbsolutePath());
            if (completed != null && fragment.editor != null) {
                if (!completed.equals(fragment.editor.getText().toString())) {
                    fragment.replaceTextUndoable(completed);
                    if (fragment.callback != null) fragment.callback.onContentModified(fragment.className);
                    else if (activity instanceof DexEditorActivity dexActivity) {
                        dexActivity.onContentModified(fragment.className);
                    }
                }
                fragment.pendingJsonTranslationFile.delete();
                fragment.pendingJsonTranslationFile = null;
            }
        }
        if ((fragment.isSmali || fragment.type == UnifiedEditorFragment.TYPE_JAVA) && activity instanceof DexEditorActivity) {
            DexEditorActivity.EditorTab tab = ((DexEditorActivity) activity)
                    .getTabForClassName(fragment.className, fragment.type == UnifiedEditorFragment.TYPE_JAVA ? 1 : 0);
            if (tab != null && fragment.editor != null) {
                if (fragment.type == UnifiedEditorFragment.TYPE_JAVA) fragment.editor.setEditable(false);
                else fragment.editor.setEditable(!tab.isReadOnly);
            }
        }
    }
}
