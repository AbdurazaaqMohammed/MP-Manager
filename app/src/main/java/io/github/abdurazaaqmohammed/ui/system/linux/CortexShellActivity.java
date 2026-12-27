package io.github.abdurazaaqmohammed.ui.system.linux;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRootfsManager;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRuntime;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Proof of concept for the Cortex runtime: installs an Ubuntu rootfs on first use, then runs
 * commands inside it with {@code libcortex-run.so}.
 *
 * <p>This is the smallest surface that proves the integration works end to end: no privileges
 * are requested, nothing is mounted, and the process is the program of the rootfs itself.
 */
public final class CortexShellActivity extends BaseActivity {

    /** Keeps the transcript bounded; a command that floods output must not exhaust memory. */
    private static final int MAX_TRANSCRIPT_CHARS = 200_000;

    private final Handler ui = new Handler(Looper.getMainLooper());

    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "cortex-shell");
        thread.setDaemon(true);
        return thread;
    });

    private final StringBuilder transcript = new StringBuilder();

    private final CortexRootfsManager rootfsManager = new CortexRootfsManager();

    private TextView statusView;
    private TextView outputView;
    private EditText commandView;
    private NestedScrollView outputScroll;
    private MaterialButton installButton;
    private MaterialButton runButton;
    private MaterialButton stopButton;

    private volatile Process activeProcess;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cortex_shell);

        MaterialButton backButton = findViewById(R.id.cortex_back);
        statusView = findViewById(R.id.cortex_status);
        outputView = findViewById(R.id.cortex_output);
        outputScroll = findViewById(R.id.cortex_output_scroll);
        commandView = findViewById(R.id.cortex_command);
        installButton = findViewById(R.id.cortex_install);
        runButton = findViewById(R.id.cortex_run);
        stopButton = findViewById(R.id.cortex_stop);
        MaterialButton clearButton = findViewById(R.id.cortex_clear);

        backButton.setOnClickListener(view -> finish());
        installButton.setOnClickListener(view -> startInstall());
        runButton.setOnClickListener(view -> runCommand());
        stopButton.setOnClickListener(view -> stopCommand());
        clearButton.setOnClickListener(view -> {
            transcript.setLength(0);
            outputView.setText("");
        });

        refreshStatus();
        if (!CortexRuntime.isRootfsInstalled(this)) {
            append(getString(R.string.cortex_first_run_hint) + "\n");
        } else {
            append(getString(R.string.cortex_shell_ready, CortexRuntime.rootfsDir(this).getAbsolutePath()) + "\n");
        }
    }

    @Override
    protected void onDestroy() {
        rootfsManager.cancel();
        stopCommand();
        worker.shutdownNow();
        super.onDestroy();
    }

    private void startInstall() {
        if (rootfsManager.isRunning()) {
            return;
        }
        installButton.setEnabled(false);
        statusView.setText(R.string.cortex_installing);
        rootfsManager.install(this, status -> ui.post(() -> {
            switch (status.phase) {
                case DOWNLOADING: {
                    int percent = status.percent();
                    statusView.setText(percent >= 0
                            ? getString(R.string.cortex_downloading_percent, percent)
                            : getString(R.string.cortex_downloading));
                    break;
                }
                case VERIFYING:
                    statusView.setText(R.string.cortex_verifying);
                    break;
                case UNPACKING:
                    statusView.setText(getString(R.string.cortex_unpacking, status.progress));
                    break;
                case CONFIGURING:
                    statusView.setText(R.string.cortex_configuring);
                    break;
                case READY:
                    MpFeedback.show(this, getString(R.string.cortex_install_done), null);
                    refreshStatus();
                    break;
                case FAILED:
                default:
                    statusView.setText(getString(R.string.cortex_install_failed, String.valueOf(status.detail)));
                    refreshStatus();
                    break;
            }
        }));
    }

    private void runCommand() {
        if (activeProcess != null) {
            MpFeedback.show(this, getString(R.string.cortex_busy), null);
            return;
        }
        Editable editable = commandView.getText();
        String command = editable == null ? "" : editable.toString().trim();
        if (command.isEmpty()) {
            return;
        }
        if (!CortexRuntime.isRootfsInstalled(this)) {
            MpFeedback.show(this, getString(R.string.cortex_rootfs_missing), null);
            return;
        }
        append("$ " + command + "\n");
        runButton.setEnabled(false);
        stopButton.setEnabled(true);
        worker.execute(() -> {
            Integer exit = null;
            try {
                Process process = CortexRuntime.start(this, command, null);
                activeProcess = process;
                readIntoTranscript(process.getInputStream());
                exit = process.waitFor();
            } catch (IOException error) {
                append("\n" + error.getMessage() + "\n");
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            } finally {
                activeProcess = null;
                Integer code = exit;
                ui.post(() -> {
                    if (code != null) {
                        append("\n[" + getString(R.string.cortex_exit_code, code) + "]\n");
                    }
                    refreshStatus();
                });
            }
        });
    }

    private void stopCommand() {
        Process process = activeProcess;
        if (process != null) {
            process.destroy();
        }
    }

    private void readIntoTranscript(InputStream stream) {
        byte[] buffer = new byte[8192];
        try (InputStream in = stream) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            }
        } catch (IOException ignored) {
            // The process was destroyed; whatever it printed is already in the transcript.
        }
    }

    private void append(String text) {
        ui.post(() -> {
            transcript.append(text);
            int overflow = transcript.length() - MAX_TRANSCRIPT_CHARS;
            if (overflow > 0) {
                transcript.delete(0, overflow);
            }
            outputView.setText(transcript);
            outputScroll.post(() -> outputScroll.scrollTo(0, outputView.getBottom()));
        });
    }

    private void refreshStatus() {
        boolean supported = CortexRuntime.isSupported();
        boolean shipped = supported && CortexRuntime.isRuntimeShipped(this);
        boolean installed = shipped && CortexRuntime.isRootfsInstalled(this);
        if (!supported) {
            statusView.setText(R.string.cortex_unsupported);
        } else if (!shipped) {
            statusView.setText(R.string.cortex_runtime_missing);
        } else if (!installed) {
            statusView.setText(R.string.cortex_rootfs_missing);
        } else {
            statusView.setText(R.string.cortex_rootfs_ready);
        }
        installButton.setEnabled(supported && shipped && !installed && !rootfsManager.isRunning());
        commandView.setEnabled(installed);
        runButton.setEnabled(installed && activeProcess == null);
        stopButton.setEnabled(activeProcess != null);
    }
}