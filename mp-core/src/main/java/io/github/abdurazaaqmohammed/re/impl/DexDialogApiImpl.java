package io.github.abdurazaaqmohammed.re.impl;

import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.domain.re.DexDialogTexts;
import io.github.abdurazaaqmohammed.re.apk.DexAntiConfuse;
import io.github.abdurazaaqmohammed.re.apk.DexStringUtil;
import io.github.abdurazaaqmohammed.re.apk.DexStringDecryptor;
import io.github.abdurazaaqmohammed.re.api.DexDialogApi;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressPort;
import io.github.abdurazaaqmohammed.util.io.ProgressPorts;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

/**
 * Dialog adapter for the dex tools. Opens dialogs through the standard
 * styled path instead of the androidx dialog return type.
 */
public class DexDialogApiImpl implements DexDialogApi {

    private final ReHost context;
    private final boolean pane1;

    public DexDialogApiImpl(ReHost context, boolean pane1) {
        this.context = context;
        this.pane1 = pane1;
    }

    @Override
    public void showDialog(MaterialAlertDialogBuilder builder) {
        ReAppBinds.invoke("styledShow", builder);
    }

    @Override
    public void showMultiDexPicker(List<String> names, boolean[] selectedItems,
                                   Runnable onDismiss, Consumer<boolean[]> onConfirm) {
        var builder = (MaterialAlertDialogBuilder) ReAppBinds.invoke("dialogBuilder", context.context());
        LinearLayout panel = (LinearLayout) ReAppBinds.invoke("multiChoicePanel",
                builder.getContext(),
                names,
                selectedItems,
                context.context().getString(android.R.string.selectAll),
                texts.get().invertSelection());
        var dialog = (androidx.appcompat.app.AlertDialog) ReAppBinds.invoke("styledShow", builder
                .setTitle(texts.get().foMultidex())
                .setView(panel)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, which) -> onConfirm.accept(selectedItems)));
        if (onDismiss != null) {
            dialog.setOnDismissListener(d -> onDismiss.run());
        }
    }

    @Override
    public void showStringReplace(File dexFile, File zipFileOrNull) {
        var builder = (MaterialAlertDialogBuilder) ReAppBinds.invoke("dialogBuilder", context.context());
        Context dialogContext = builder.getContext();
        TextInputLayout findLayout = (TextInputLayout) ReAppBinds.invoke("outlinedText", dialogContext,
                texts.get().find(), null, false);
        com.google.android.material.textfield.TextInputEditText findInput =
                (com.google.android.material.textfield.TextInputEditText) findLayout.getEditText();
        findInput.setSingleLine(true);
        TextInputLayout replaceLayout = (TextInputLayout) ReAppBinds.invoke("outlinedText", dialogContext,
                texts.get().replaceWith(), null, false);
        com.google.android.material.textfield.TextInputEditText replaceInput =
                (com.google.android.material.textfield.TextInputEditText) replaceLayout.getEditText();
        replaceInput.setSingleLine(true);
        com.google.android.material.checkbox.MaterialCheckBox matchCase =
                (com.google.android.material.checkbox.MaterialCheckBox) ReAppBinds.invoke("checkBox",
                        dialogContext, texts.get().matchCase(), true, null);
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (Integer) ReAppBinds.invoke("dp", dialogContext, 16);
        layout.setPadding(pad, pad, pad, pad);
        layout.addView(findLayout);
        layout.addView(replaceLayout, layoutParams((Integer) ReAppBinds.invoke("dp", dialogContext, 8)));
        layout.addView(matchCase);
        showDialog(builder
                .setTitle(dexFile.getName())
                .setView(layout)
                .setPositiveButton(texts.get().replace(), (d, w) -> {
                    String find = findInput.getText().toString();
                    String replacement = replaceInput.getText().toString();
                    boolean cs = matchCase.isChecked();
                    if (find.isEmpty()) {
                        feedback(texts.get().foEnterFind());
                        return;
                    }
                    runDexStringReplace(dexFile, zipFileOrNull, find, replacement, cs);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    @Override
    public void showStringDecrypt(File dexFile, File zipFileOrNull) {
        var builder = (MaterialAlertDialogBuilder) ReAppBinds.invoke("dialogBuilder", context.context());
        Context dialogContext = builder.getContext();
        TextInputLayout methodLayout = (TextInputLayout) ReAppBinds.invoke("outlinedText", dialogContext, null,
                "Custom method or signature (optional)", false);
        com.google.android.material.textfield.TextInputEditText methodInput =
                (com.google.android.material.textfield.TextInputEditText) methodLayout.getEditText();
        methodInput.setSingleLine(true);
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (Integer) ReAppBinds.invoke("dp", dialogContext, 16);
        layout.setPadding(pad, pad, pad, pad);
        TextView desc = new TextView(dialogContext);
        desc.setText("Scans and decrypts static encrypted strings (Base64, XOR, Caesar, or custom decryptor) and replaces them with plaintext const-strings.");
        desc.setTextColor(com.google.android.material.color.MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
        ReAppBinds.invoke("applyFont", desc);
        desc.setPadding(0, 0, 0, pad / 2);
        layout.addView(desc);
        layout.addView(methodLayout);

        showDialog(builder
                .setTitle(texts.get().dexDecryptStrings())
                .setView(layout)
                .setPositiveButton("Decrypt", (d, w) -> {
                    String custom = methodInput.getText().toString().trim();
                    runDexStringDecrypt(dexFile, zipFileOrNull, custom);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    @Override
    public void showAntiConfuse(File dexFile, File zipFileOrNull) {
        var builder = (MaterialAlertDialogBuilder) ReAppBinds.invoke("dialogBuilder", context.context());
        Context dialogContext = builder.getContext();
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (Integer) ReAppBinds.invoke("dp", dialogContext, 16);
        layout.setPadding(pad, pad, pad, pad);
        TextView desc = new TextView(dialogContext);
        desc.setText("Removes the unreachable array-data payload junk that Protect/confuse (APKEditor) appends to every method (odd element width 3-19, nothing references it). No mappings needed. It does NOT reverse renamed classes/methods or encrypted strings — de-renaming needs the original mapping file, and other string fog needs its algorithm and key.");
        desc.setTextColor(com.google.android.material.color.MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
        ReAppBinds.invoke("applyFont", desc);
        desc.setPadding(0, 0, 0, pad / 2);
        layout.addView(desc);

        showDialog(builder
                .setTitle("Anti Confuse")
                .setView(layout)
                .setPositiveButton("Scan", (d, w) -> runDexAntiConfuse(dexFile, zipFileOrNull))
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void runDexAntiConfuse(File dexFile, File zipFileOrNull) {
        ProgressPort pm = ProgressPorts.create((android.app.Activity) context.context(), true)
                .setOperation(texts.get().loading())
                .setText(texts.get().loading())
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File tmpOut = null;
            try {
                tmpOut = File.createTempFile("dexanti", ".dex", context.context().getCacheDir());
                DexAntiConfuse.Result result = DexAntiConfuse.cleanDex(dexFile, tmpOut);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                    tmpOut.delete();
                    tmpOut = null;
                    return;
                }
                if (!result.changed()) {
                    // Honest no-op: nothing was written, the dex on disk is untouched.
                    File noopOut = tmpOut;
                    tmpOut = null;
                    noopOut.delete();
                    context.uiHandler().post(() -> feedback(String.format(
                            texts.get().dexAntiConfuseNoop(), result.methodsScanned)));
                    return;
                }
                final File applyOut = tmpOut;
                tmpOut = null; // ownership: Apply hands the file to applyDexStringReplace (deletes after copy);
                               // any other dialog exit deletes it via the dismiss listener.
                AtomicBoolean applied = new AtomicBoolean(false);
                context.uiHandler().post(() -> {
                    var resultDialog = (androidx.appcompat.app.AlertDialog) ReAppBinds.invoke("styledShow",
                            ((MaterialAlertDialogBuilder) ReAppBinds.invoke("dialogBuilder", context.context()))
                            .setMessage(result.summary())
                            .setPositiveButton(texts.get().apply(), (d2, w2) -> {
                                applied.set(true);
                                applyDexStringReplace(dexFile, zipFileOrNull, applyOut);
                            })
                            .setNegativeButton(android.R.string.cancel, null));
                    resultDialog.setOnDismissListener(d2 -> {
                        if (!applied.get()) applyOut.delete();
                    });
                });
            } catch (Exception e) {
                if (tmpOut != null) tmpOut.delete();
                if (!pm.isCancelling()) {
                    context.uiHandler().post(() -> new ErrorUtil((android.app.Activity) context.context()).showError(e));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    @Override
    public void showDexPropertiesResult(String title, String info) {
        context.uiHandler().post(() -> showDialog(((MaterialAlertDialogBuilder) ReAppBinds.invoke(
                "dialogBuilder", context.context()))
                .setTitle(title)
                .setMessage(info)
                .setPositiveButton(android.R.string.ok, null)));
    }

    /** Dialog texts; the composition root binds them via {@link #setTexts}. */
    private static volatile Supplier<DexDialogTexts> texts =
            () -> { throw new IllegalStateException("DexDialogTexts not bound"); };

    /** Binds the dex dialog texts at the composition root. */
    public static void setTexts(Supplier<DexDialogTexts> supplier) { texts = supplier; }

    private void feedback(CharSequence message) {
        android.app.Activity activity =
                context == null ? null : (android.app.Activity) context.context();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        ReAppBinds.invoke("feedback", activity, message);
    }

    private LinearLayout.LayoutParams layoutParams(int bottomMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = bottomMargin;
        return lp;
    }

    private void runDexStringReplace(File dexFile, File zipFileOrNull, String find, String replacement, boolean matchCase) {
        ProgressPort pm = ProgressPorts.create((android.app.Activity) context.context(), true)
                .setOperation(texts.get().loading())
                .setText(texts.get().loading())
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File tmpOut = null;
            try {
                tmpOut = File.createTempFile("dexstr", ".dex", context.context().getCacheDir());
                int count = DexStringUtil.replaceStrings(dexFile, tmpOut, find, replacement, matchCase);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                    tmpOut.delete();
                    return;
                }
                final File finalTmp = tmpOut;
                context.uiHandler().post(() -> showDialog(((MaterialAlertDialogBuilder) ReAppBinds.invoke(
                        "dialogBuilder", context.context()))
                        .setMessage(String.format(texts.get().foReplacementsApply(), count))
                        .setPositiveButton(texts.get().apply(), (d2, w2) -> applyDexStringReplace(dexFile, zipFileOrNull, finalTmp))
                        .setNegativeButton(android.R.string.cancel, (d2, w2) -> finalTmp.delete())));
            } catch (Exception e) {
                if (tmpOut != null) tmpOut.delete();
                if (!pm.isCancelling()) {
                    new ErrorUtil((android.app.Activity) context.context()).showError(e);
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void applyDexStringReplace(File dexFile, File zipFileOrNull, File tmpOut) {
        ProgressPort pm = ProgressPorts.create((android.app.Activity) context.context(), false)
                .setOperation(texts.get().saving())
                .setText(texts.get().saving())
                .setBytes(0, tmpOut.length())
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File staged = new File(dexFile.getParentFile(), "." + dexFile.getName() + "." + System.nanoTime() + ".tmp");
            try {
                pm.control().checkpoint();
                FileUtils.copyFile(tmpOut, staged, pm.listener());
                pm.control().checkpoint();
                if (zipFileOrNull != null) {
                    if (!staged.renameTo(dexFile)) FileUtils.copyFile(staged, dexFile);
                    //noinspection ResultOfMethodCallIgnored
                    tmpOut.delete();
                    context.uiHandler().post(() -> context.handleModifiedFileResult(Uri.fromFile(dexFile)));
                } else {
                    if ((Boolean) ReAppBinds.invoke("genBackup")) FileUtils.backupOnce(dexFile);
                    if (!staged.renameTo(dexFile)) FileUtils.copyFile(staged, dexFile);
                    //noinspection ResultOfMethodCallIgnored
                    tmpOut.delete();
                    context.uiHandler().post(() -> {
                        feedback(String.format(texts.get().foReplaced(), dexFile.getName()));
                        context.loadFolderInPane(dexFile.getParentFile(), pane1);
                    });
                }
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    //noinspection ResultOfMethodCallIgnored
                    tmpOut.delete();
                    context.uiHandler().post(() -> feedback(texts.get().cancelled()));
                    return;
                }
                new ErrorUtil((android.app.Activity) context.context()).showError(e);
            } finally {
                //noinspection ResultOfMethodCallIgnored
                staged.delete();
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void runDexStringDecrypt(File dexFile, File zipFileOrNull, String customSig) {
        ProgressPort pm = ProgressPorts.create((android.app.Activity) context.context(), true)
                .setOperation(texts.get().loading())
                .setText(texts.get().loading())
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File tmpOut = null;
            try {
                tmpOut = File.createTempFile("dexdec", ".dex", context.context().getCacheDir());
                int count = DexStringDecryptor.decryptDexStrings(dexFile, tmpOut, customSig);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                    tmpOut.delete();
                    return;
                }
                if (count == 0) {
                    tmpOut.delete();
                    context.uiHandler().post(() -> feedback(texts.get().dexNoStringsDecrypted()));
                    return;
                }
                final File finalTmp = tmpOut;
                context.uiHandler().post(() -> showDialog(((MaterialAlertDialogBuilder) ReAppBinds.invoke(
                        "dialogBuilder", context.context()))
                        .setMessage(String.format(texts.get().dexDecryptedN(), count, dexFile.getName()))
                        .setPositiveButton(texts.get().apply(), (d2, w2) -> applyDexStringReplace(dexFile, zipFileOrNull, finalTmp))
                        .setNegativeButton(android.R.string.cancel, (d2, w2) -> finalTmp.delete())));
            } catch (Exception e) {
                if (tmpOut != null) tmpOut.delete();
                if (!pm.isCancelling()) {
                    new ErrorUtil((android.app.Activity) context.context()).showError(e);
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }
}