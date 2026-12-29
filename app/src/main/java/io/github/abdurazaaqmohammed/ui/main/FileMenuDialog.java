package io.github.abdurazaaqmohammed.ui.main;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.ui.files.FileMenuOrder;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.DialogAdapter;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Shared file-menu presentation, including the user's order and grid/sheet preference. */
public final class FileMenuDialog {
    private static void promoteLocateItems(List<FileMenuOrder.MenuItem> items) {
        FileMenuOrder.MenuItem locateOther = null;
        FileMenuOrder.MenuItem locateSame = null;
        for (int i = items.size() - 1; i >= 0; i--) {
            String id = items.get(i).id();
            if (FileMenuOrder.LOCATE_OTHER_PANE.equals(id)) {
                locateOther = items.remove(i);
            } else if (FileMenuOrder.LOCATE.equals(id)) {
                locateSame = items.remove(i);
            }
        }
        if (locateOther == null && locateSame == null) return;
        int insert = 0;
        for (int i = 0; i < items.size(); i++) {
            String id = items.get(i).id();
            if (FileMenuOrder.COPY.equals(id)
                    || FileMenuOrder.MOVE.equals(id)
                    || FileMenuOrder.DELETE.equals(id)) {
                insert = i + 1;
            }
        }
        if (locateOther != null) items.add(insert++, locateOther);
        if (locateSame != null) items.add(insert, locateSame);
    }

    private FileMenuDialog() {}

    public static void show(MainActivity activity, String title, List<FileMenuOrder.MenuItem> visible,
                            boolean inArchive, Set<String> disabled, Consumer<String> action) {
        show(activity, title, visible, inArchive, disabled, action, null);
    }

    /**
     * @param longPressAction invoked instead of {@code action} when a row is
     *                        long-pressed; the dialog is dismissed first. May
     *                        be null — rows then only respond to taps.
     */
    public static void show(MainActivity activity, String title, List<FileMenuOrder.MenuItem> visible,
                            boolean inArchive, Set<String> disabled, Consumer<String> action,
                            Consumer<String> longPressAction) {
        Set<String> markers = new java.util.HashSet<>();
        if (longPressAction != null) {
            markers.add(FileMenuOrder.COPY);
            markers.add(FileMenuOrder.MOVE);
        }
        show(activity, title, visible, inArchive, disabled, action, longPressAction, markers);
    }

    /**
     * @param longPressIds rows that actually carry a long-press action. Only
     *                     these get the MT blue dot and a long-click handler.
     */
    public static void show(MainActivity activity, String title, List<FileMenuOrder.MenuItem> visible,
                            boolean inArchive, Set<String> disabled, Consumer<String> action,
                            Consumer<String> longPressAction, Set<String> longPressIds) {
        List<FileMenuOrder.MenuItem> items = FileMenuOrder.sortItems(activity, visible);
        if (!FileMenuOrder.hasExplicitLocateSlot(activity)) {
            promoteLocateItems(items);
        }
        AppExecutors.runOnUiIfAlive(activity, () -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            boolean grid = FileMenuOrder.isTwoColumn(activity);
            MaterialAlertDialogBuilder builder = grid ? BaseDialog.builder(activity) : null;
            BottomSheetDialog sheet = grid ? null : BaseDialog.bottomSheet(activity);
            Context dialogContext = grid ? builder.getContext() : sheet.getContext();
            View view = grid
                    ? BaseDialog.inflate(dialogContext, R.layout.dialog_file_menu)
                    : LayoutInflater.from(dialogContext).inflate(R.layout.dialog_file_menu, null);
            applyBodyChrome(view);
            ((TextView) view.findViewById(R.id.fileMenuTitle)).setText(title);
            RecyclerView list = view.findViewById(R.id.fileMenuList);
            View hint = view.findViewById(R.id.fileMenuLongPressHint);
            boolean hasLongPress = longPressAction != null && longPressIds != null && !longPressIds.isEmpty();
            if (hint != null) {
                if (hasLongPress && FileMenuOrder.showLongPressHint(activity)) {
                    hint.setVisibility(View.VISIBLE);
                    hint.findViewById(R.id.fileMenuLongPressHintClose).setOnClickListener(v -> {
                        hint.setVisibility(View.GONE);
                        FileMenuOrder.dismissLongPressHint(activity);
                    });
                } else {
                    hint.setVisibility(View.GONE);
                }
            }
            Runnable[] dismiss = {() -> {}};
            view.findViewById(R.id.fileMenuEditButton).setOnClickListener(v -> {
                dismiss[0].run();
                FileMenuCustomizer.show(activity);
            });
            if (grid) {
                view.findViewById(R.id.fileMenuHandle).setVisibility(View.GONE);
                list.setLayoutManager(new GridLayoutManager(activity, 2));
                int edge = (int) (12 * activity.getResources().getDisplayMetrics().density + 0.5f);
                list.setPadding(edge, list.getPaddingTop(), edge, list.getPaddingBottom());
            } else list.setLayoutManager(new LinearLayoutManager(activity));
            DialogAdapter adapter = new DialogAdapter(activity, items, inArchive, grid, disabled, position -> {
                dismiss[0].run();
                action.accept(items.get(position).id());
            }, longPressIds);
            if (hasLongPress) {
                adapter.setOnItemLongClickListener(position -> {
                    dismiss[0].run();
                    longPressAction.accept(items.get(position).id());
                });
            }
            list.setAdapter(adapter);
            if (grid) {
                int backgroundInset = Math.round(24 * activity.getResources()
                        .getDisplayMetrics().density);
                builder.setBackgroundInsetTop(backgroundInset)
                        .setBackgroundInsetBottom(backgroundInset);
                AlertDialog dialog = DialogUtil.showHorizontal(builder.setView(view));
                dismiss[0] = dialog::dismiss;
                applyChrome(dialog);
            } else {
                sheet.setContentView(view);
                dismiss[0] = sheet::dismiss;
                sheet.show();
            }
        });
    }

    // Static header/note texts inflated through the dialog context bypass
    // the activity inflater's app-font factory; rows keep it via the
    // adapter's activity inflater. No-op without a custom font.
    private static void applyBodyChrome(View root) {
        if (root instanceof TextView text) AppFont.applyTo(text);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyBodyChrome(group.getChildAt(i));
            }
        }
    }

    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }
}
