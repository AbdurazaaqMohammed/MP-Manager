package io.github.abdurazaaqmohammed.ui.files;

import android.content.Context;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.settings.InstalledExtraPacks;

/** Adds installed engine packs to Settings. Excludes Linux user files from pack removal. */
public final class SettingsExtraPacksHelper {
    public interface ConfirmDelete {
        void confirm(String name, long size, Runnable onConfirm);
    }

    public interface ShowDeleted {
        void show(String name, boolean ok, Runnable refresh);
    }

    public interface RowAdder {
        void add(String name, long size, Runnable deleteAction);
    }

    private SettingsExtraPacksHelper() { }

    public static void addInstalledExtras(Context activity, InstalledExtraPacks packs, Runnable refresh,
                                          ConfirmDelete confirmDelete, ShowDeleted showDeleted,
                                          RowAdder rowAdder) {
        for (InstalledExtraPacks.Entry entry : packs.installed()) {
            String label = activity.getString(entry.id == InstalledExtraPacks.Id.DJVU
                    ? R.string.packs_item_djvu : R.string.packs_item_native_re);
            rowAdder.add(label, entry.size, () -> confirmDelete.confirm(label, entry.size,
                    () -> showDeleted.show(label, packs.delete(entry.id), refresh)));
        }
    }
}
