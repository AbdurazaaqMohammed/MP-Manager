package io.github.abdurazaaqmohammed.ui.system.linux;

import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.view.View;
import android.view.inputmethod.EditorInfo;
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
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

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

    /** Output is folded into the TextView at most this often instead of once per read. */
    private static final long FLUSH_DELAY_MS = 120L;

    /** How long a stopped command gets to exit before it is killed outright. */
    private static final long STOP_GRACE_MS = 3000L;

    private static final String STATE_TRANSCRIPT = "cortex_transcript";

    private final ExecutorService worker = AppExecutors.io();

    private final StringBuilder transcript = new StringBuilder();

    /** Output that was read but is not on screen yet; touched on the main thread only. */
    private final StringBuilder pending = new StringBuilder();

    private final CortexRootfsManager rootfsManager = CortexRootfsManager.shared();

    private TextView statusView;
    private TextView outputView;
    private EditText commandView;
    private NestedScrollView outputScroll;
    private MaterialButton installButton;
    private MaterialButton runButton;
    private MaterialButton stopButton;

    private volatile Process activeProcess;

    private boolean flushScheduled;

    /** Last install failure, kept so a status refresh cannot hide it behind a generic hint. */
    @Nullable
    private String installError;

    private final Runnable flushOutput = () -> {
        flushScheduled = false;
        if (isFinishing() || isDestroyed() || pending.length() == 0) {
            return;
        }
        transcript.append(pending);
        pending.setLength(0);
        trimTranscript();
        outputView.setText(transcript);
        outputScroll.fullScroll(View.FOCUS_DOWN);
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cortex_shell);
        statusView = findViewById(R.id.cortex_status);
        outputView = findViewById(R.id.cortex_output);
        commandView = findViewById(R.id.cortex_command);
        outputScroll = findViewById(R.id.cortex_output_scroll);
        installButton = findViewById(R.id.cortex_install);
        runButton = findViewById(R.id.cortex_run);
        stopButton = findViewById(R.id.cortex_stop);

        findViewById(R.id.cortex_back).setOnClickListener(view -> finish());
        installButton.setOnClickListener(view -> startInstall());
        runButton.setOnClickListener(view -> runCommand());
        stopButton.setOnClickListener(view -> stopCommand());
        findViewById(R.id.cortex_clear).setOnClickListener(view -> clearTranscript());
        // imeOptions="actionGo" only shows the key; without this the key does nothing.
        commandView.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                runCommand();
                return true;
            }
            return false;
        });

        if (savedInstanceState != null) {
            String saved = savedInstanceState.getString(STATE_TRANSCRIPT);
            if (saved != null) {
                transcript.append(saved);
                outputView.setText(transcript);
            }
        }
        if (transcript.length() == 0 && !CortexRuntime.isRootfsInstalled(this)) {
            append(getString(R.string.cortex_first_run_hint) + "\n\n");
        }

        refreshStatus();
        CortexRootfsManager.Status last = rootfsManager.lastStatus();
        if (rootfsManager.isRunning() && last != null) {
            // The install outlives this screen, so a recreated UI picks the progress back up.
            applyStatus(last);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(STATE_TRANSCRIPT, transcript.toString());
    }

    @Override
    protected void onDestroy() {
        AppExecutors.mainHandler().removeCallbacks(flushOutput);
        flushScheduled = false;
        // The install is owned by the shared manager and keeps running when this screen goes
        // away; cancelling it here is what used to break a rotation mid-download.
        stopCommand();
        super.onDestroy();
    }

    private void startInstall() {
        if (rootfsManager.isRunning()) {
            return;
        }
        installError = null;
        statusView.setText(R.string.cortex_installing);
        installButton.setEnabled(false);
        rootfsManager.install(this, status -> AppExecutors.runOnUiIfAlive(
                CortexShellActivity.this, () -> applyStatus(status)));
    }

    private void applyStatus(CortexRootfsManager.Status status) {
        switch (status.phase) {
            case DOWNLOADING:
                statusView.setText(status.percent() >= 0
                        ? getString(R.string.cortex_downloading_percent, status.percent())
                        : getString(R.string.cortex_downloading));
                return;
            case VERIFYING:
                statusView.setText(R.string.cortex_verifying);
                return;
            case UNPACKING:
                statusView.setText(getString(R.string.cortex_unpacking, status.progress));
                return;
            case CONFIGURING:
                statusView.setText(R.string.cortex_configuring);
                return;
            case READY:
                installError = null;
                MpFeedback.show(this, getString(R.string.cortex_install_done), null);
                break;
            case FAILED:
            default:
                // refreshStatus() runs first here on purpose: the failure text is written last,
                // otherwise the generic "install the rootfs first" hint would replace it and the
                // user would never see why the install failed.
                installError = status.detail == null ? "" : status.detail;
                refreshStatus();
                return;
        }
        refreshStatus();
    }

    private void runCommand() {
        if (activeProcess != null) {
            MpFeedback.show(this, getString(R.string.cortex_busy), null);
            return;
        }
        if (!CortexRuntime.isRootfsInstalled(this)) {
            MpFeedback.show(this, getString(R.string.cortex_rootfs_missing), null);
            return;
        }
        Editable input = commandView.getText();
        final String command = input == null ? "" : input.toString().trim();
        if (command.isEmpty()) {
            return;
        }
        commandView.setText("");
        append("$ " + command + "\n");
        runButton.setEnabled(false);
        stopButton.setEnabled(true);
        commandView.setEnabled(false);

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
                final Integer code = exit;
                AppExecutors.runOnUiIfAlive(this, () -> {
                    if (code != null) {
                        append("\n[" + getString(R.string.cortex_exit_code, code) + "]\n");
                    }
                    refreshStatus();
                });
            }
        });
    }

    /**
     * Stops the current command. {@code destroy()} only signals the process this activity
     * started, so a child such as dpkg would survive it; the grace period below escalates to a
     * hard kill when the platform is new enough to offer one.
     */
    private void stopCommand() {
        final Process process = activeProcess;
        if (process == null) {
            return;
        }
        process.destroy();
        if (Build.VERSION.SDK_INT < 26) {
            // No Process.waitFor(timeout)/destroyForcibly() below API 26.
            return;
        }
        worker.execute(() -> {
            try {
                if (!process.waitFor(STOP_GRACE_MS, TimeUnit.MILLISECONDS)) {
                    process.destroyForcibly();
                }
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            } catch (IllegalStateException ignored) {
                // Already gone.
            }
        });
    }

    private void clearTranscript() {
        AppExecutors.mainHandler().removeCallbacks(flushOutput);
        flushScheduled = false;
        pending.setLength(0);
        transcript.setLength(0);
        outputView.setText("");
    }

    /**
     * Reads the merged output as characters, not as fixed-size byte blocks: decoding an 8192-byte
     * chunk on its own cuts every multi-byte UTF-8 sequence that straddles the boundary.
     */
    private void readIntoTranscript(InputStream stream) {
        char[] buffer = new char[4096];
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            int read;
            while ((read = reader.read(buffer)) != -1) {
                append(new String(buffer, 0, read));
            }
        } catch (IOException ignored) {
            // The process closed its pipe; the exit code still arrives through waitFor().
        }
    }

    private void append(final String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        AppExecutors.runOnUiIfAlive(this, () -> {
            pending.append(text);
            if (flushScheduled) {
                return;
            }
            flushScheduled = true;
            AppExecutors.mainHandler().postDelayed(flushOutput, FLUSH_DELAY_MS);
        });
    }

    /** Drops whole lines only, so the transcript never starts mid-line or mid-character. */
    private void trimTranscript() {
        int overflow = transcript.length() - MAX_TRANSCRIPT_CHARS;
        if (overflow <= 0) {
            return;
        }
        int newline = transcript.indexOf("\n", overflow);
        transcript.delete(0, newline < 0 ? overflow : newline + 1);
    }

    private void refreshStatus() {
        boolean installed = CortexRuntime.isRootfsInstalled(this);
        boolean supported = CortexRuntime.isSupported();
        boolean shipped = CortexRuntime.isRuntimeShipped(this);
        boolean installing = rootfsManager.isRunning();
        boolean busy = activeProcess != null;

        if (!supported) {
            statusView.setText(R.string.cortex_unsupported);
        } else if (!shipped) {
            statusView.setText(R.string.cortex_runtime_missing);
        } else if (installing) {
            statusView.setText(R.string.cortex_installing);
        } else if (installed) {
            statusView.setText(getString(R.string.cortex_shell_ready,
                    CortexRuntime.rootfsDir(this).getAbsolutePath()));
        } else if (installError != null) {
            statusView.setText(getString(R.string.cortex_install_failed, installError));
        } else {
            statusView.setText(R.string.cortex_rootfs_missing);
        }

        installButton.setEnabled(supported && shipped && !installing);
        runButton.setEnabled(installed && !busy);
        stopButton.setEnabled(busy);
        commandView.setEnabled(installed && !busy);
    }
}