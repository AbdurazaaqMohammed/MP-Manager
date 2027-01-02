package io.github.abdu.ui.editor.arsc;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DividerItemDecoration;

import java.io.File;
import java.util.List;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsEditor;
import io.github.abdu.domain.editor.arsc.ArscDataPort;
import io.github.abdu.re.api.ArscTranslationService.ConfigEntry;
import io.github.abdu.re.api.EditorNavigation;
import io.github.abdu.re.api.ReGatewayHolder;
import io.github.abdu.ui.common.components.ListPageScaffold;
import io.github.abdu.ui.editor.core.EditorLongPressHints;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;

// ArscTranslationActivity Activity bootstrap: onCreate body and resources.arsc load pipeline. Bodies move verbatim from ArscTranslationActivity.
public final class ArscTranslationSetupOps {

    private ArscTranslationSetupOps() {
    }

    public static void onCreate(ArscTranslationActivity host, @Nullable Bundle savedInstanceState) {
        Intent launch = host.getIntent();
        String arscPath = launch.getStringExtra("path");
        String apkPath = launch.getStringExtra("apkPath");
        host.zipEntryPath = launch.getStringExtra("zipEntryPath");
        host.sourceFilePath = launch.getStringExtra("sourceFilePath");
        if (arscPath == null || arscPath.isEmpty()) {
            host.feedback(host.getString(R.string.file_no_longer_available));
            host.finish();
            return;
        }
        host.arscFile = new File(arscPath);
        host.apkFile = (apkPath == null || apkPath.isEmpty()) ? null : new File(apkPath);

        if (savedInstanceState != null) {
            host.savedThisSession = savedInstanceState.getBoolean("arsc_saved_this_session", false);
        }

        host.editorLauncher = host.registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == host.RESULT_OK && result.getData() != null) {
                        int applied = result.getData().getIntExtra(
                                EditorNavigation.EXTRA_ARSC_APPLIED_COUNT, 0);
                        boolean savedToDisk = result.getData().getBooleanExtra(
                                EditorNavigation.EXTRA_ARSC_SAVED_TO_DISK, false);
                        if (savedToDisk) {
                            host.dirty = false;
                            host.savedThisSession = true;
                            loadArsc(host);
                        } else if (applied > 0) {
                            host.dirty = true;
                            host.updateToolbarSubtitle();
                            host.refreshConfigList();
                        }
                    }
                });

        ListPageScaffold scaffold = ListPageScaffold.bind(host, host.getString(R.string.translation_mode));
        host.toolbar = scaffold.toolbar();
        host.toolbar.setSubtitle(host.arscFile.getName());
        host.setSupportActionBar(scaffold.toolbar());
        scaffold.setOnUp(host::confirmExit);

        host.recyclerView = scaffold.list();
        host.recyclerView.setVisibility(View.VISIBLE);
        scaffold.emptyView().setVisibility(View.GONE);
        host.recyclerView.addItemDecoration(new DividerItemDecoration(host, DividerItemDecoration.VERTICAL));
        host.adapter = host.new ConfigListAdapter();
        host.recyclerView.setAdapter(host.adapter);
        ArscTranslationActivity.ParkedArscTranslationState parked = host.takeParkedStateCompat();
        if (parked != null && parked.data != null) {
            host.data = parked.data;
            host.mySessionId = parked.sessionId != 0L ? parked.sessionId : host.SESSION_SEQ.getAndIncrement();
            host.ACTIVE_SESSIONS.put(host.mySessionId, host.data);
            host.dirty = parked.dirty;
            host.savedThisSession = parked.savedThisSession;
            host.refreshConfigList();
            host.updateToolbarSubtitle();
        } else {
            loadArsc(host);
        }
    }

    static void loadArsc(ArscTranslationActivity host) {
        ProgressManager pm = new ProgressManager(host, false)
                .setOperation(R.string.loading)
                .setText(host.getString(R.string.loading))
                .setProgress(0, 100)
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                pm.setProgress(10, 100);
                ArscDataPort loaded = UiPortsEditor.arscDataLoader().load(host.arscFile, host.apkFile, host.zipEntryPath);
                pm.control().checkpoint();
                pm.setProgress(70, 100);
                List<ConfigEntry> entries = ReGatewayHolder.gateway().arscTranslationService().listStringConfigs(loaded.table());
                pm.setProgress(100, 100);
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.data = loaded;
                    if (host.mySessionId == 0L) {
                        host.mySessionId = host.SESSION_SEQ.getAndIncrement();
                    }
                    host.ACTIVE_SESSIONS.put(host.mySessionId, loaded);
                    host.configs.clear();
                    host.configs.addAll(entries);
                    host.adapter.notifyDataSetChanged();
                    host.updateToolbarSubtitle();
                    if (entries.isEmpty()) {
                        host.feedback(host.getString(R.string.arsc_translation_no_strings));
                    } else {
                        EditorLongPressHints.showMinimizeOnlyHint(
                                host, "arsc_translation", R.string.translation_mode);
                    }
                });
            } catch (Exception | OutOfMemoryError e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(host, host::finish);
                    return;
                }
                AppExecutors.runOnUiIfAlive(host, () -> {
                    new ErrorUtil(host).showError(e);
                    host.finish();
                });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }
}