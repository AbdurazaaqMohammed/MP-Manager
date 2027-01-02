// ArscEditorPlusActivity confirmed resource type deletion. Bodies move verbatim from ArscEditorPlusActivity.
package io.github.abdu.ui.apk;

import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.MPManager.R;

public final class ArscPlusTypeOps {

    private ArscPlusTypeOps() {
    }

    public static void confirmDeleteType(ArscEditorPlusActivity host, String pkgName, String type) {
        DialogUtil.showStyled(BaseDialog.builder(host)
                .setTitle(host.getString(R.string.deletex, type))
                .setMessage(R.string.delete_entry_info)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    int n = host.data.deleteType(pkgName, type);
                    if (n > 0) {
                        host.data.pushHistory("Delete type " + type + " (" + n + ")", null);
                        ArscPlusDocLifecycleOps.markDirty(host);
                        ArscPlusDocLifecycleOps.rebuildTree(host);
                        ArscPlusStringIoOps.refreshStrings(host);
                        host.historyAdapter.refresh();
                        ArscPlusFeedbackOps.feedback(host, host.getString(R.string.deleted_x_entries, n));
                    } else {
                        ArscPlusFeedbackOps.feedback(host, R.string.nothing_deleted);
                    }
                }));
    }
}
