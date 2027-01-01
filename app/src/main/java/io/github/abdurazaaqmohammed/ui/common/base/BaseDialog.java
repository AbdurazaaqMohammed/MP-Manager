package io.github.abdurazaaqmohammed.ui.common.base;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;

import java.lang.ref.WeakReference;

import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.SmartTitleHelper;

/**
 * Single place for dialog and modal bottom-sheet construction. Keeps
 * MaterialAlertDialogBuilder, BottomSheetDialog, and view inflation consistent.
 */
public final class BaseDialog {

    private BaseDialog() {
    }

    public static MaterialAlertDialogBuilder builder(@NonNull Context context) {
        return new MaterialAlertDialogBuilder(context) {
            @NonNull
            @Override
            public AlertDialog create() {
                return prepareCreated(super.create());
            }

            @NonNull
            @Override
            public AlertDialog show() {
                AlertDialog dialog = super.show();
                SmartTitleHelper.applyToDialog(dialog);
                return dialog;
            }
        };
    }

    /**
     * Builder whose {@code show()} pins the action buttons to one horizontal
     * row (see {@link DialogUtil#keepButtonsHorizontal}). Owns the raw
     * MaterialAlertDialogBuilder construction so DialogUtil stays a caller.
     */
    public static MaterialAlertDialogBuilder pinnedButtonBarBuilder(@NonNull Context context) {
        return new MaterialAlertDialogBuilder(context) {
            @NonNull
            @Override
            public AlertDialog create() {
                return prepareCreated(super.create());
            }

            @NonNull
            @Override
            public AlertDialog show() {
                AlertDialog dialog = super.show();
                DialogUtil.keepButtonsHorizontal(dialog);
                SmartTitleHelper.applyToDialog(dialog);
                return dialog;
            }
        };
    }

    private static AlertDialog prepareCreated(AlertDialog dialog) {
        KeyboardUtil.resizeForIme(dialog);
        Window window = dialog.getWindow();
        if (window != null && window.getDecorView() != null) {
            WeakReference<AlertDialog> ref = new WeakReference<>(dialog);
            window.getDecorView().addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    AlertDialog attached = ref.get();
                    if (attached != null) SmartTitleHelper.applyToDialog(attached);
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                }
            });
        }
        return dialog;
    }

    @NonNull
    public static BottomSheetDialog bottomSheet(@NonNull Context context) {
        return new BottomSheetDialog(context);
    }

    public static View inflate(@NonNull Context context, @LayoutRes int layout) {
        return LayoutInflater.from(context).inflate(layout, null, false);
    }
}
