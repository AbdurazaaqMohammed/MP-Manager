package io.github.abdu.ui.database;

import android.os.Bundle;
import android.text.TextUtils;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.contract.ActivityResultContracts;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;

// SqliteViewerActivity onCreate flow after launcher registration. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerLifecycleOps {

    private SqliteViewerLifecycleOps() {
    }

    static void onCreate(SqliteViewerActivity host, Bundle savedInstanceState) {
        host.dbPath = host.getIntent().getStringExtra(host.EXTRA_DB_PATH);
        host.originalPath = host.getIntent().getStringExtra(host.EXTRA_ORIGINAL_PATH);
        host.hintedEncrypted = host.getIntent().getBooleanExtra(host.EXTRA_ENCRYPTED, false);
        if (TextUtils.isEmpty(host.originalPath)) host.originalPath = host.dbPath;
        if (TextUtils.isEmpty(host.dbPath)) {
            SqliteViewerFeedbackOps.feedback(host,  R.string.cannot_open_item);
            host.finish();
            return;
        }

        SqliteViewerStateOps.restoreState(host, savedInstanceState);

        host.setContentView(SqliteViewerUiBuilder.buildUi(host));
        host.getOnBackPressedDispatcher().addCallback(host, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                SqliteViewerSaveOps.attemptFinish(host);
            }
        });

        if (savedInstanceState != null) {
            host.workingFile = new File(savedInstanceState.getString(host.STATE_WORKING, host.dbPath));
            if (!host.workingFile.isFile()) host.workingFile = null;
            host.dirty = savedInstanceState.getBoolean(host.STATE_DIRTY, false);
        }
        SqliteViewerOpenFlow.openDatabase(host);
    }
}
