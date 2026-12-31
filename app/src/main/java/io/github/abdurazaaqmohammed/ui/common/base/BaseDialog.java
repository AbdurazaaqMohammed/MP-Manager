package io.github.abdurazaaqmohammed.ui.common.base;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;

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
                AlertDialog dialog = super.create();
                KeyboardUtil.resizeForIme(dialog);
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
                AlertDialog dialog = super.create();
                KeyboardUtil.resizeForIme(dialog);
                return dialog;
            }

            @NonNull
            @Override
            public AlertDialog show() {
                AlertDialog dialog = super.show();
                DialogUtil.keepButtonsHorizontal(dialog);
                return dialog;
            }
        };
    }

    @NonNull
    public static BottomSheetDialog bottomSheet(@NonNull Context context) {
        return new BottomSheetDialog(context);
    }

    public static View inflate(@NonNull Context context, @LayoutRes int layout) {
        return LayoutInflater.from(context).inflate(layout, null, false);
    }
}
