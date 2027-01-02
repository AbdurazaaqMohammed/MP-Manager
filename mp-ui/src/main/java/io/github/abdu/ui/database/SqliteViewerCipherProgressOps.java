package io.github.abdu.ui.database;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferControl;

// SqliteViewerActivity cipher dependency progress dialog. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerCipherProgressOps {

    private SqliteViewerCipherProgressOps() {
    }

    static ProgressManager ensureDependencyProgress(SqliteViewerActivity host, TransferControl cipherControl) {
        synchronized (host.dependencyProgressLock) {
            ProgressManager pm = host.dependencyProgressPm;
            if (pm != null || host.isFinishing() || host.isDestroyed()) return pm;
            pm = new ProgressManager(host, true)
                    .setOperation(R.string.sqlite_cipher_title)
                    .setCancellable(true)
                    .setHideable(false);
            pm.onCancel(() -> {
                if (cipherControl != null) cipherControl.cancel();
            });
            host.dependencyProgressPm = pm;
            pm.show();
            return pm;
        }
    }

    static void hideDependencyProgress(SqliteViewerActivity host) {
        ProgressManager pm;
        synchronized (host.dependencyProgressLock) {
            pm = host.dependencyProgressPm;
            host.dependencyProgressPm = null;
        }
        if (pm != null) {
            pm.onFinished();
            pm.dismiss();
        }
    }
}
