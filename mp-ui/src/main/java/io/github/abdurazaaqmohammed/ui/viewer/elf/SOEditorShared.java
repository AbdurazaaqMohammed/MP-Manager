package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.IOException;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.re.api.ElfPatch;
import io.github.abdurazaaqmohammed.re.api.ElfPatchQueue;
import io.github.abdurazaaqmohammed.re.api.ElfSaveService;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Shared helpers for the ELF viewer screens. Covers save-button state,
 * patch undo, patch rows, overlay scaffolds, and patch saving.
 */
public final class SOEditorShared {

    private SOEditorShared() {
    }

    public static void updateSaveButtonState(Activity activity, ImageButton saveBtn,
            boolean savingPatches, ElfPatchQueue patchQueue) {
        if (saveBtn == null) return;
        boolean enabled = !savingPatches && patchQueue.hasEnabledPatches();
        saveBtn.setEnabled(enabled);
        saveBtn.setAlpha(enabled ? 1f : 0.6f);
        int tint = enabled
                ? MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT)
                : MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        DrawableCompat.setTint(saveBtn.getDrawable(), tint);
    }

    public static void updateOverlaySaveButton(Activity activity, ImageButton overlaySaveBtn,
            boolean savingPatches, ElfPatchQueue patchQueue) {
        if (overlaySaveBtn == null) return;
        boolean enabled = !savingPatches && patchQueue.hasEnabledPatches();
        overlaySaveBtn.setEnabled(enabled);
        overlaySaveBtn.setAlpha(enabled ? 1f : 0.6f);
        int tint = enabled
                ? MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT)
                : MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        DrawableCompat.setTint(overlaySaveBtn.getDrawable(), tint);
    }

    /**
     * Copies text to the system clipboard. Shows the copied message through
     * the given feedback callback. The callback receives a string resource.
     */
    public static void copy(Context context, String text, IntConsumer feedback) {
        if (TextUtils.isEmpty(text)) return;
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("MP Manager", text));
            feedback.accept(R.string.copied);
        }
    }

    public static final class PatchUndoOp {
        static final int OP_ADD = 1;
        static final int OP_REMOVE = 2;
        static final int OP_TOGGLE = 3;
        final int kind;
        final ElfPatch patch;
        final boolean oldEnabled;
        final boolean newEnabled;

        PatchUndoOp(int kind, ElfPatch patch, boolean oldEnabled, boolean newEnabled) {
            this.kind = kind;
            this.patch = patch;
            this.oldEnabled = oldEnabled;
            this.newEnabled = newEnabled;
        }
    }

    public static void recordPatchAdd(Deque<PatchUndoOp> patchUndoStack,
            Deque<PatchUndoOp> patchRedoStack, ElfPatch patch) {
        if (patch == null) return;
        patchUndoStack.push(new PatchUndoOp(PatchUndoOp.OP_ADD, patch, false, patch.enabled));
        patchRedoStack.clear();
    }

    public static void recordPatchRemove(Deque<PatchUndoOp> patchUndoStack,
            Deque<PatchUndoOp> patchRedoStack, ElfPatch patch) {
        if (patch == null) return;
        patchUndoStack.push(new PatchUndoOp(PatchUndoOp.OP_REMOVE, patch, patch.enabled, false));
        patchRedoStack.clear();
    }

    public static void recordPatchToggle(Deque<PatchUndoOp> patchUndoStack,
            Deque<PatchUndoOp> patchRedoStack, ElfPatch patch, boolean oldEnabled, boolean newEnabled) {
        if (patch == null) return;
        patchUndoStack.push(new PatchUndoOp(PatchUndoOp.OP_TOGGLE, patch, oldEnabled, newEnabled));
        patchRedoStack.clear();
    }

    /**
     * Undoes the last queue change. The feedback callback shows the result.
     * The onAfterChange callback refreshes buttons and the changes list.
     */
    public static void undoLastPatchChange(String soPath, ElfPatchQueue patchQueue,
            Deque<PatchUndoOp> patchUndoStack, Deque<PatchUndoOp> patchRedoStack,
            Consumer<CharSequence> feedback, CharSequence undoneMessage,
            Function<Exception, CharSequence> undoFailedMessage, Runnable onAfterChange) {
        if (patchUndoStack.isEmpty() || soPath == null) return;
        PatchUndoOp op = patchUndoStack.pop();
        try {
            if (op.kind == PatchUndoOp.OP_ADD) {
                patchQueue.remove(op.patch.id);
            } else if (op.kind == PatchUndoOp.OP_REMOVE) {
                ElfPatch restored = patchQueue.add(new File(soPath), op.patch.offset,
                        op.patch.replacement, op.patch.label);
                patchQueue.setEnabled(restored.id, op.oldEnabled);
                op = new PatchUndoOp(op.kind, restored, op.oldEnabled, op.newEnabled);
            } else if (op.kind == PatchUndoOp.OP_TOGGLE) {
                patchQueue.setEnabled(op.patch.id, op.oldEnabled);
            }
            patchRedoStack.push(op);
            onAfterChange.run();
            feedback.accept(undoneMessage);
        } catch (Exception e) {
            feedback.accept(undoFailedMessage.apply(e));
        }
    }

    /**
     * Redoes the last undone queue change. The feedback callback shows the
     * result. The onAfterChange callback refreshes buttons and the list.
     */
    public static void redoLastPatchChange(String soPath, ElfPatchQueue patchQueue,
            Deque<PatchUndoOp> patchUndoStack, Deque<PatchUndoOp> patchRedoStack,
            Consumer<CharSequence> feedback, CharSequence redoneMessage,
            Function<Exception, CharSequence> redoFailedMessage, Runnable onAfterChange) {
        if (patchRedoStack.isEmpty() || soPath == null) return;
        PatchUndoOp op = patchRedoStack.pop();
        try {
            if (op.kind == PatchUndoOp.OP_ADD) {
                ElfPatch readded = patchQueue.add(new File(soPath), op.patch.offset,
                        op.patch.replacement, op.patch.label);
                patchQueue.setEnabled(readded.id, op.newEnabled);
                op = new PatchUndoOp(op.kind, readded, op.oldEnabled, op.newEnabled);
            } else if (op.kind == PatchUndoOp.OP_REMOVE) {
                patchQueue.remove(op.patch.id);
            } else if (op.kind == PatchUndoOp.OP_TOGGLE) {
                patchQueue.setEnabled(op.patch.id, op.newEnabled);
            }
            patchUndoStack.push(op);
            onAfterChange.run();
            feedback.accept(redoneMessage);
        } catch (Exception e) {
            feedback.accept(redoFailedMessage.apply(e));
        }
    }

    /**
     * Builds the bar of the overlay screens: back, title, file name, save,
     * and overflow. Returns the screen. The caller stores the screen.
     */
    public static LinearLayout createOverlayScaffold(Activity activity, CharSequence title,
            String soPath, int iconButtonSizeDp, Runnable onCloseOverlay,
            View.OnClickListener onOverflow, Runnable onApplyPatches,
            Consumer<ImageButton> onSaveButtonCreated) {
        int bg = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        LinearLayout screen = new LinearLayout(activity);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(bg);
        screen.setClickable(true);
        screen.setFocusable(true);
        screen.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Top bar: Back arrow, title, file name, Save icon, Three-dot menu
        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(bg);
        bar.setPadding(dp(activity, 4), dp(activity, 6), dp(activity, 4), dp(activity, 6));
        bar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 56)));

        ImageButton back = new ImageButton(activity);
        back.setImageResource(R.drawable.ic_back);
        back.setContentDescription(activity.getString(R.string.so_editor_toolbar_back));
        back.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 48)));
        DrawableCompat.setTint(back.getDrawable(), onSurface);
        back.setOnClickListener(v -> onCloseOverlay.run());

        LinearLayout titleBlock = new LinearLayout(activity);
        titleBlock.setOrientation(LinearLayout.VERTICAL);
        titleBlock.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleBlock.setPadding(dp(activity, 4), 0, dp(activity, 4), 0);

        TextView titleTv = new TextView(activity);
        titleTv.setText(title);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        AppFont.bold(titleTv);
        titleTv.setTextColor(onSurface);
        titleTv.setSingleLine(true);
        AppFont.applyTo(titleTv);

        TextView subTv = new TextView(activity);
        subTv.setText(soPath != null ? new File(soPath).getName() : "");
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        subTv.setTextColor(onSurfaceVariant);
        subTv.setSingleLine(true);
        subTv.setEllipsize(TextUtils.TruncateAt.START);
        AppFont.applyTo(subTv);

        titleBlock.addView(titleTv);
        titleBlock.addView(subTv);

        ImageButton overlaySaveBtn = new ImageButton(activity);
        overlaySaveBtn.setImageResource(R.drawable.save_24px);
        overlaySaveBtn.setContentDescription(activity.getString(R.string.so_editor_save));
        overlaySaveBtn.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        overlaySaveBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, iconButtonSizeDp), dp(activity, iconButtonSizeDp)));
        overlaySaveBtn.setOnClickListener(v -> onApplyPatches.run());
        onSaveButtonCreated.accept(overlaySaveBtn);

        ImageButton overflow = new ImageButton(activity);
        overflow.setImageResource(R.drawable.baseline_more_vert_24);
        overflow.setContentDescription(activity.getString(R.string.so_editor_toolbar_more));
        overflow.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        overflow.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, iconButtonSizeDp), dp(activity, iconButtonSizeDp)));
        DrawableCompat.setTint(overflow.getDrawable(), onSurface);
        overflow.setOnClickListener(onOverflow);

        bar.addView(back);
        bar.addView(titleBlock);
        bar.addView(overlaySaveBtn);
        bar.addView(overflow);
        screen.addView(bar);

        View topDiv = new View(activity);
        topDiv.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        topDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        screen.addView(topDiv);

        ViewGroup contentRoot = activity.findViewById(android.R.id.content);
        if (contentRoot != null) {
            contentRoot.addView(screen);
        }
        return screen;
    }

    /**
     * Builds the changes screen body: header, scrolling list, and empty
     * view. The callbacks store the container and the empty view. The
     * onRenderChanges callback fills the list.
     */
    public static void openChangesScreen(Activity activity, LinearLayout screen, CharSequence headerText,
            CharSequence emptyText, Consumer<LinearLayout> onContainer,
            Consumer<TextView> onEmptyView, Runnable onRenderChanges) {
        int primary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        TextView header = new TextView(activity);
        header.setText(headerText);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        AppFont.bold(header);
        header.setTextColor(primary);
        header.setPadding(dp(activity, 16), dp(activity, 12), dp(activity, 16), dp(activity, 6));
        AppFont.applyTo(header);
        screen.addView(header);

        ScrollView scroll = new ScrollView(activity);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout changesListContainer = new LinearLayout(activity);
        changesListContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(changesListContainer);
        screen.addView(scroll);
        onContainer.accept(changesListContainer);

        TextView changesEmptyView = new TextView(activity);
        changesEmptyView.setText(emptyText);
        changesEmptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        changesEmptyView.setTextColor(onSurfaceVariant);
        changesEmptyView.setGravity(Gravity.CENTER);
        changesEmptyView.setPadding(dp(activity, 16), dp(activity, 64), dp(activity, 16), dp(activity, 64));
        AppFont.applyTo(changesEmptyView);
        changesListContainer.addView(changesEmptyView);
        onEmptyView.accept(changesEmptyView);

        onRenderChanges.run();
    }

    /**
     * Builds one changes-list row: checkbox, title, sub-line, and delete
     * button. The caller supplies the checkbox and the row content.
     */
    public static LinearLayout buildPatchRow(Activity activity, CompoundButton cb,
            CharSequence titleText, CharSequence subText, CharSequence deleteDesc,
            int deleteButtonSizeDp, View.OnClickListener onDelete) {
        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));

        LinearLayout col = new LinearLayout(activity);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.setPadding(dp(activity, 6), 0, dp(activity, 6), 0);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(titleText);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tvTitle.setTextColor(onSurface);
        AppFont.applyTo(tvTitle);

        TextView tvSub = new TextView(activity);
        tvSub.setText(subText);
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvSub.setTypeface(Typeface.MONOSPACE);
        tvSub.setTextColor(onSurfaceVariant);
        tvSub.setSingleLine(true);
        tvSub.setEllipsize(TextUtils.TruncateAt.END);
        AppFont.applyTo(tvSub);

        col.addView(tvTitle);
        col.addView(tvSub);

        ImageButton del = new ImageButton(activity);
        del.setImageResource(R.drawable.ic_close);
        del.setContentDescription(deleteDesc);
        del.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        del.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, deleteButtonSizeDp), dp(activity, deleteButtonSizeDp)));
        DrawableCompat.setTint(del.getDrawable(), onSurfaceVariant);
        del.setOnClickListener(onDelete);

        row.addView(cb);
        row.addView(col);
        row.addView(del);
        return row;
    }

    /**
     * Shows the apply-patches confirmation. The show callback presents the
     * built dialog. The onApplyPatches callback starts the save.
     */
    public static void confirmApplyPatches(Activity activity, boolean savingPatches,
            ElfPatchQueue patchQueue, String soPath, View bottomBar, Runnable onApplyPatches,
            Consumer<MaterialAlertDialogBuilder> show) {
        if (savingPatches) return;
        if (!patchQueue.hasEnabledPatches()) {
            MpFeedback.show(activity, activity.getString(R.string.so_editor_patch_none), bottomBar);
            return;
        }
        MaterialAlertDialogBuilder b = BaseDialog.builder(activity);
        b.setTitle(R.string.so_editor_patch_confirm_title);
        b.setMessage(activity.getString(R.string.so_editor_patch_confirm_message,
                patchQueue.enabled().size(), soPath == null ? "" : soPath));
        b.setNegativeButton(R.string.cancel, (d, w) -> d.dismiss());
        b.setPositiveButton(R.string.so_editor_patch_apply, (d, w) -> onApplyPatches.run());
        show.accept(b);
    }

    /** Outcome of a patch save. Runs on the caller's chosen thread. */
    public record PatchSaveResult(String error, String backupPath, boolean localSaved,
            boolean rootDifferent) {}

    /** Verify hook that runs on the io thread before the root write-back. */
    public interface VerifyHook {
        void verify(File file, List<ElfPatch> patches) throws IOException;
    }

    /** Result hook that runs on the io thread after the save. */
    public interface ResultHook {
        void accept(PatchSaveResult result) throws IOException;
    }

    /**
     * Saves the patches with backup and root write-back. Runs verify hooks
     * on the io thread. Runs the UI callback on the main thread.
     */
    public static void savePatchesAsync(Activity activity, File target, String rootOriginal,
            List<ElfPatch> patches, VerifyHook verifyBeforeWriteBack,
            ResultHook verifyAfterSave, Consumer<PatchSaveResult> onUiResult) {
        final Context appContext = activity.getApplicationContext();
        AppExecutors.io().execute(() -> {
            String backupPath = null;
            String error = null;
            boolean localSaved = false;
            boolean rootDifferent = rootOriginal != null
                    && !rootOriginal.equals(target.getAbsolutePath());
            try {
                if (rootDifferent && UiPortsPrefs.uiPrefs().genBackup()
                        && PrivilegeManager.Files.fileOpsOn(appContext)
                        && PrivilegeManager.Files.exists(appContext, rootOriginal)
                        && !PrivilegeManager.Files.exists(appContext, rootOriginal + ".bak")) {
                    PrivilegeManager.Files.copyFile(appContext, rootOriginal,
                            rootOriginal + ".bak", true);
                    PrivilegeManager.Files.preserveTime(appContext, rootOriginal,
                            rootOriginal + ".bak");
                }
                File backupDir = target.getParentFile();
                if (backupDir == null) throw new IOException("Target directory is not available");
                try {
                    ElfSaveService.Result result = ReGatewayHolder.gateway().elfSaveService()
                            .saveWithBackup(target, patches, backupDir);
                    localSaved = true;
                    if (result.backup != null) backupPath = result.backup.getAbsolutePath();
                } catch (IOException localError) {
                    if (!rootDifferent) throw localError;
                }
                if (rootDifferent) {
                    File writeBackSource = target;
                    if (!localSaved) {
                        File cacheDir = new File(appContext.getCacheDir(), "so-editor");
                        if (!cacheDir.isDirectory() && !cacheDir.mkdirs()) {
                            throw new IOException("Cache directory is not available");
                        }
                        writeBackSource = ReGatewayHolder.gateway().elfSaveService()
                                .buildPatchedCopy(target, patches, cacheDir);
                    }
                    try {
                        if (verifyBeforeWriteBack != null) {
                            verifyBeforeWriteBack.verify(writeBackSource, patches);
                        }
                        PrivilegeManager.Staging.writeBack(appContext, writeBackSource, rootOriginal);
                    } finally {
                        if (!localSaved && writeBackSource != null) {
                            //noinspection ResultOfMethodCallIgnored
                            writeBackSource.delete();
                        }
                    }
                    if (backupPath == null) backupPath = rootOriginal + ".bak";
                }
                if (verifyAfterSave != null) {
                    verifyAfterSave.accept(new PatchSaveResult(error, backupPath,
                            localSaved, rootDifferent));
                }
            } catch (Exception e) {
                error = Exceptions.briefMessage(e);
            }
            final PatchSaveResult outcome = new PatchSaveResult(error, backupPath,
                    localSaved, rootDifferent);
            AppExecutors.runOnUiIfAlive(activity, () -> onUiResult.accept(outcome));
        });
    }

    private static int dp(Context context, int d) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, d, context.getResources().getDisplayMetrics()));
    }
}
