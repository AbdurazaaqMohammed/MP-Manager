package io.github.abdurazaaqmohammed.ui.editor.core;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;

/** Layout and chrome for FilePickerDialog. */
final class FilePickerDialogCapHelper {

    private FilePickerDialogCapHelper() {
    }

    static View pickerBody(Context context, View body, View list) {
        NestedScrollView scroll = KeyboardUtil.boundedScroll(context, body, 1f);
        int preferred = list.getLayoutParams().height;
        View filter = body.findViewById(R.id.file_picker_search_layout);
        scroll.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            // Let the viewport grow again when the keyboard closes.
            int fullHeight = list.getTop() + preferred;
            if (scroll.getMinimumHeight() != fullHeight) scroll.setMinimumHeight(fullHeight);
            int available = v.getHeight() - list.getTop();
            int height = Math.max(list.getMinimumHeight(), Math.min(preferred, available));
            ViewGroup.LayoutParams params = list.getLayoutParams();
            if (params.height != height) {
                params.height = height;
                list.setLayoutParams(params);
            }
            // Scroll the path row away before the keyboard can hide the list.
            if (available < height && b - t < oldB - oldT) {
                scroll.scrollTo(0, Math.min(height - available, filter.getTop()));
            }
        });
        return scroll;
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    public static void applyChrome(AlertDialog dialog) {
        DialogUtil.applyAppFont(dialog);
    }
}
