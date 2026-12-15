package io.github.abdurazaaqmohammed.ui.viewer;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.text.format.Formatter;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;

import app.rive.runtime.kotlin.RiveAnimationView;
import app.rive.runtime.kotlin.core.Alignment;
import app.rive.runtime.kotlin.core.Artboard;
import app.rive.runtime.kotlin.core.Direction;
import app.rive.runtime.kotlin.core.Fit;
import app.rive.runtime.kotlin.core.Loop;
import app.rive.runtime.kotlin.core.Rive;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.rive.RiveRuntime;
import io.github.abdurazaaqmohammed.feature.rive.RiveRuntimeFiles;
import io.github.abdurazaaqmohammed.feature.rive.RiveRuntimeLibs;
import io.github.abdurazaaqmohammed.feature.rive.RiveSupport;
import io.github.abdurazaaqmohammed.feature.rive.RiveThumbnailCache;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Full-screen Rive animation preview.
 *
 * <p>Loads a {@code .riv} file with the official runtime, renders it in a
 * {@link RiveAnimationView} and exposes only viewing controls: play/pause,
 * restart, artboard selection and animation/state-machine selection. No
 * editing surface is offered and the file is never written.</p>
 */
public class RiveViewerActivity extends BaseActivity {

    public static final String EXTRA_FILE_PATH = "rive_file_path";
    public static final String EXTRA_FILE_NAME = "rive_file_name";
    /** Pre-staging path of the file, for thumbnail-cache keying only. */
    public static final String EXTRA_ORIGINAL_PATH = "rive_original_path";

    private static final String STATE_ARTBOARD = "rive_state_artboard";
    private static final String STATE_CONTENT = "rive_state_content";
    private static final String STATE_PLAYING = "rive_state_playing";

    private MaterialToolbar toolbar;
    private FrameLayout stage;
    private ProgressBar progress;
    private TextView status;
    private LinearLayout controls;
    private LinearLayout artboardSection;
    private Spinner artboardSpinner;
    private Spinner contentSpinner;
    private MaterialButton playButton;
    private MaterialButton restartButton;

    private RiveAnimationView riveView;
    private File source;
    /** Original (pre-staging) file, used ONLY as the thumbnail-cache key source. */
    private File cacheKeySource;
    private String fileName;

    private final List<String> artboards = new ArrayList<>();
    private final Map<String, List<Content>> contentByArtboard = new LinkedHashMap<>();
    private final List<Content> contents = new ArrayList<>();
    private Content current;
    private boolean playing;
    private boolean loading;
    private boolean bindingSpinners;
    private boolean riveDownloadBusy;
    private ProgressManager riveDownloadDialog;
    private volatile Future<?> riveDownloadTask;
    private volatile int riveDownloadGeneration;

    private String pendingArtboard;
    private String pendingContent;
    private Boolean pendingPlaying;

    private static final class Content {
        final String name;
        final boolean stateMachine;
        final String label;

        Content(String name, boolean stateMachine, String label) {
            this.name = name;
            this.stateMachine = stateMachine;
            this.label = label;
        }
    }

    public static Intent intent(Context context, File file, @Nullable String label) {
        return intent(context, file, label, file);
    }

    /**
     * @param file          staged/readable copy to load (EXTRA_FILE_PATH)
     * @param originalFile  pre-staging file the listing keys thumbnails by
     *                      (EXTRA_ORIGINAL_PATH), or null to key by {@code file}
     */
    public static Intent intent(Context context, File file, @Nullable String label,
                                @Nullable File originalFile) {
        Intent intent = new Intent(context, RiveViewerActivity.class);
        intent.putExtra(EXTRA_FILE_PATH, file == null ? null : file.getAbsolutePath());
        intent.putExtra(EXTRA_FILE_NAME, label != null ? label : file == null ? null : file.getName());
        File original = originalFile != null ? originalFile : file;
        intent.putExtra(EXTRA_ORIGINAL_PATH, original == null ? null : original.getAbsolutePath());
        return intent;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_rive_viewer);

        toolbar = findViewById(R.id.riveToolbar);
        stage = findViewById(R.id.riveStage);
        progress = findViewById(R.id.riveProgress);
        status = findViewById(R.id.riveStatus);
        controls = findViewById(R.id.riveControls);
        artboardSection = findViewById(R.id.riveArtboardSection);
        artboardSpinner = findViewById(R.id.riveArtboardSpinner);
        contentSpinner = findViewById(R.id.riveContentSpinner);
        playButton = findViewById(R.id.rivePlayButton);
        restartButton = findViewById(R.id.riveRestartButton);

        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationContentDescription(R.string.close);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.setTitle(R.string.rive_viewer_title);

        if (savedInstanceState != null) {
            pendingArtboard = savedInstanceState.getString(STATE_ARTBOARD);
            pendingContent = savedInstanceState.getString(STATE_CONTENT);
            pendingPlaying = savedInstanceState.getBoolean(STATE_PLAYING, true);
        }

        String path = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_FILE_PATH);
        String originalPath = getIntent() == null ? null
                : getIntent().getStringExtra(EXTRA_ORIGINAL_PATH);
        fileName = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_FILE_NAME);
        if (fileName != null && !fileName.isEmpty()) toolbar.setTitle(fileName);
        if (fileName == null && path != null) fileName = new File(path).getName();
        if (path == null) {
            showFailure(getString(R.string.cannot_open_item));
            return;
        }
        source = new File(path);
        // Loading uses the staged source above; captured frames are keyed by
        // the original path so the listing (which sees the pre-staging file)
        // finds them. Absent an original path this is exactly the old key.
        cacheKeySource = originalPath != null && !originalPath.isEmpty()
                ? new File(originalPath) : source;
        if (!source.isFile()) {
            showFailure(getString(R.string.cannot_open_item));
            return;
        }
        toolbar.setSubtitle(Formatter.formatFileSize(this, source.length()));

        playButton.setOnClickListener(v -> togglePlayback());
        restartButton.setOnClickListener(v -> restart());
        restartButton.setEnabled(false);
        playButton.setEnabled(false);

        load();
    }

    private void load() {
        // First .riv open in a process without the runtime: ask before any
        // download (modelled on MediaPlayerActivity.showSoftwareDecoderDialog).
        // Installed-but-not-loaded falls through and loadFile() calls
        // ensureLoaded(false) silently on its IO thread.
        if (!RiveRuntimeLibs.isLoaded() && !RiveRuntimeLibs.isInstalled(this)) {
            // load() runs at the end of onCreate; post the dialog until the
            // window is attached instead of showing it during create.
            stage.post(this::showRiveDownloadDialog);
            return;
        }
        loadFile();
    }

    private void loadFile() {
        loading = true;
        progress.setVisibility(View.VISIBLE);
        status.setVisibility(View.GONE);
        AppExecutors.io().execute(() -> {
            LoadResult result = new LoadResult();
            try {
                if (source.length() > RiveSupport.MAX_FILE_BYTES) {
                    throw new IOException("File is larger than "
                            + RiveSupport.MAX_FILE_BYTES + " bytes");
                }
                if (!RiveSupport.isRiveFile(source)) {
                    result.notRive = true;
                } else {
                    byte[] bytes = readAllBytes(source, RiveSupport.MAX_FILE_BYTES);
                    RiveRuntime.ensureInitialized(RiveViewerActivity.this);
                    result.file = new app.rive.runtime.kotlin.core.File(bytes,
                            Rive.INSTANCE.getDefaultRendererType(), null);
                    for (String artboardName : result.file.getArtboardNames()) {
                        Artboard artboard = result.file.artboard(artboardName);
                        List<Content> list = new ArrayList<>();
                        for (String machine : artboard.getStateMachineNames()) {
                            list.add(new Content(machine, true,
                                    getString(R.string.rive_state_machine_label, machine)));
                        }
                        for (String animation : artboard.getAnimationNames()) {
                            list.add(new Content(animation, false,
                                    getString(R.string.rive_animation_label, animation)));
                        }
                        result.content.put(artboardName, list);
                    }
                }
            } catch (RiveRuntimeLibs.UnavailableException e) {
                // Never surface raw native-load text; attach() maps the reason
                // to rive_not_downloaded / rive_download_failed.
                result.runtimeUnavailable = true;
                result.runtimeDownloadFailed = e.reason
                        != RiveRuntimeLibs.UnavailableException.Reason.NOT_DOWNLOADED;
            } catch (Throwable e) {
                result.failure = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            AppExecutors.runOnUiIfAlive(this, () -> attach(result));
        });
    }

    private void showRiveDownloadDialog() {
        if (riveDownloadBusy || isFinishing() || isDestroyed()) return;
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.rive_download_title)
                .setMessage(R.string.rive_download_message)
                .setNeutralButton(R.string.rive_license, (d, which) -> showRiveLicense())
                .setNegativeButton(android.R.string.cancel, (d, which) ->
                        showFailure(getString(R.string.rive_not_downloaded)))
                .setPositiveButton(R.string.download, (d, which) -> downloadRiveRuntime()));
        applyChrome(dialog);
        dialog.setOnCancelListener(d ->
                showFailure(getString(R.string.rive_not_downloaded)));
    }

    private void downloadRiveRuntime() {
        if (riveDownloadBusy || isFinishing() || isDestroyed()) return;
        riveDownloadBusy = true;
        final int generation = ++riveDownloadGeneration;
        ProgressManager pm = new ProgressManager(this, false);
        pm.setOperation(R.string.rive_download_title)
                .setText(getString(R.string.rive_download_title))
                .setCancellable(true)
                .setHideable(false);
        pm.onCancel(() -> {
            Future<?> task = riveDownloadTask;
            if (task != null) task.cancel(true);
            pm.onFinished();
            pm.dismiss();
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (generation == riveDownloadGeneration) {
                    riveDownloadGeneration++;
                    riveDownloadBusy = false;
                    if (riveDownloadDialog == pm) riveDownloadDialog = null;
                    riveDownloadTask = null;
                    showFailure(getString(R.string.rive_not_downloaded));
                }
            });
        });
        riveDownloadDialog = pm;
        pm.show();
        Context app = getApplicationContext();
        riveDownloadTask = AppExecutors.io().submit(() -> {
            boolean cancelled = false;
            boolean failed = false;
            try {
                // Sole init entry: delegates to RiveRuntimeLibs.ensureLoaded(true).
                // Interrupting this thread cancels between download chunks.
                RiveRuntime.ensureInitialized(app, true, (done, total) -> {
                    if (generation == riveDownloadGeneration) {
                        pm.setBytes(done, total);
                        if (total > 0) {
                            int percent = (int) (done * 100 / total);
                            pm.setText(getString(R.string.rive_download_progress, percent));
                        }
                    }
                });
            } catch (Exception | LinkageError e) {
                cancelled = e instanceof InterruptedIOException
                        || Thread.currentThread().isInterrupted()
                        || pm.isCancelling();
                if (!cancelled) failed = true;
            }
            final boolean wasCancelled = cancelled;
            final boolean downloadFailed = failed;
            pm.onFinished();
            pm.dismiss();
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (generation != riveDownloadGeneration) return;
                riveDownloadBusy = false;
                if (riveDownloadDialog == pm) riveDownloadDialog = null;
                riveDownloadTask = null;
                if (wasCancelled) {
                    showFailure(getString(R.string.rive_not_downloaded));
                } else if (downloadFailed) {
                    showFailure(getString(R.string.rive_download_failed));
                } else {
                    load();
                }
            });
        });
    }

    private void showRiveLicense() {
        try (InputStream input = getAssets().open("rive-MIT.txt")) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            String notice = "Rive runtime " + RiveRuntimeFiles.VERSION + " - Rive\n\n"
                    + output.toString("UTF-8");
            MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
            Context dialogContext = builder.getContext();
            TextView content = new TextView(builder.getContext());
            content.setText(notice);
            AppFont.applyTo(content);
            int pad = Extensions.dp2px(dialogContext, 16);
            content.setPadding(pad, pad, pad, pad);
            // Bound measurement because AppCompat replaces custom-view LayoutParams.
            NestedScrollView scroll = new NestedScrollView(dialogContext) {
                @Override
                protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                    int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                    int maxHeight = cap55;
                    if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                        int available = MeasureSpec.getSize(heightMeasureSpec);
                        View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                        if (buttons != null && buttons.getVisibility() != View.GONE) {
                            // AlertDialogLayout reserves only the footer minimum
                            // before measuring us. Leave room for its full height,
                            // including the shared action bar's stacked fallback.
                            available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                        }
                        maxHeight = Math.min(maxHeight, Math.max(0, available));
                    }
                    // Never let panel/inset accounting collapse the viewport to
                    // nothing: keep a 48dp minimum, still within the 55% cap.
                    int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                            Math.max(1, cap55));
                    maxHeight = Math.max(maxHeight, minViewport);
                    super.onMeasure(widthMeasureSpec,
                            MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
                }
            };
            scroll.setFillViewport(false);
            scroll.addView(content, new NestedScrollView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            int backgroundInset = Extensions.dp2px(dialogContext, 24);
            builder.setBackgroundInsetTop(backgroundInset)
                    .setBackgroundInsetBottom(backgroundInset);
            AlertDialog dialog = DialogUtil.showHorizontal(
                    builder.setTitle(R.string.rive_license).setView(scroll)
                            .setPositiveButton(android.R.string.ok, null));
            applyChrome(dialog);
            // The consent dialog was dismissed by the neutral click; return to
            // it (this viewer has no fallback content behind the license).
            dialog.setOnDismissListener(dismissed -> {
                if (!isFinishing() && !isDestroyed() && !riveDownloadBusy
                        && !RiveRuntimeLibs.isLoaded() && !RiveRuntimeLibs.isInstalled(this)) {
                    showRiveDownloadDialog();
                }
            });
        } catch (IOException e) {
            showFailure(getString(R.string.rive_not_downloaded));
        }
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static void applyChrome(AlertDialog dialog) {
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private void attach(LoadResult result) {
        loading = false;
        progress.setVisibility(View.GONE);
        if (result == null) {
            showFailure(getString(R.string.cannot_open_item));
            return;
        }
        if (result.notRive) {
            showFailure(getString(R.string.rive_not_rive));
            return;
        }
        if (result.runtimeUnavailable) {
            showFailure(getString(result.runtimeDownloadFailed
                    ? R.string.rive_download_failed : R.string.rive_not_downloaded));
            return;
        }
        if (result.failure != null) {
            showFailure(getString(R.string.rive_failed, result.failure));
            return;
        }
        if (result.file == null || result.content.isEmpty()) {
            showFailure(getString(R.string.rive_failed, getString(R.string.rive_no_content)));
            return;
        }

        artboards.clear();
        contentByArtboard.clear();
        artboards.addAll(result.content.keySet());
        contentByArtboard.putAll(result.content);

        String artboard = pendingArtboard != null && contentByArtboard.containsKey(pendingArtboard)
                ? pendingArtboard : artboards.get(0);
        List<Content> artboardContent = contentByArtboard.get(artboard);
        Content content = null;
        if (artboardContent != null && !artboardContent.isEmpty()) {
            if (pendingContent != null) {
                for (Content candidate : artboardContent) {
                    if (candidate.name.equals(pendingContent)) {
                        content = candidate;
                        break;
                    }
                }
            }
            if (content == null) content = artboardContent.get(0);
        }

        try {
            riveView = new RiveAnimationView(this, null);
            stage.addView(riveView, 0, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            riveView.setRiveFile(result.file, artboard,
                    content != null && !content.stateMachine ? content.name : null,
                    content != null && content.stateMachine ? content.name : null,
                    true, false, Fit.CONTAIN, Alignment.CENTER, Loop.AUTO);
            // The view keeps its own reference; the loader reference is no
            // longer needed once the scene has been set up.
            result.file.release();
        } catch (Throwable e) {
            showFailure(getString(R.string.rive_failed,
                    e.getMessage() == null ? e.toString() : e.getMessage()));
            return;
        }

        controls.setVisibility(View.VISIBLE);
        playButton.setEnabled(true);
        restartButton.setEnabled(true);
        bindArtboards(artboard);
        bindContents(artboard, content);
        current = content;
        playing = pendingPlaying == null || pendingPlaying;
        if (!playing) {
            riveView.pause();
        }
        updatePlayButton();

        int animations = 0;
        int machines = 0;
        for (List<Content> entries : contentByArtboard.values()) {
            for (Content entry : entries) {
                if (entry.stateMachine) machines++;
                else animations++;
            }
        }
        toolbar.setSubtitle(RiveSupport.summary(artboards.size(), animations, machines)
                + " · " + Formatter.formatFileSize(this, source.length()));

        capturePreviewFrame();
    }

    /**
     * Saves one painted frame so file lists can show real Rive artwork
     * instead of the generic type icon. Skipped when the view is already
     * gone; storage runs on an IO thread.
     */
    private void capturePreviewFrame() {
        stage.postDelayed(() -> {
            if (riveView == null || isFinishing() || isDestroyed()) return;
            try {
                Bitmap frame = riveView.getBitmap(RiveThumbnailCache.THUMB_PX,
                        RiveThumbnailCache.THUMB_PX);
                if (frame != null) {
                    RiveThumbnailCache.storeAsync(this,
                            cacheKeySource != null ? cacheKeySource : source, frame);
                }
            } catch (Throwable ignored) {
            }
        }, 420L);
    }

    private void bindArtboards(String selected) {
        bindingSpinners = true;
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, artboards);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        artboardSpinner.setAdapter(adapter);
        artboardSpinner.setSelection(Math.max(0, artboards.indexOf(selected)));
        artboardSection.setVisibility(artboards.size() > 1 ? View.VISIBLE : View.GONE);
        artboardSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (bindingSpinners) return;
                switchArtboard(artboards.get(position));
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        bindingSpinners = false;
    }

    private void bindContents(String artboard, Content selected) {
        bindingSpinners = true;
        contents.clear();
        List<Content> entries = contentByArtboard.get(artboard);
        if (entries != null) contents.addAll(entries);
        List<String> labels = new ArrayList<>();
        for (Content content : contents) labels.add(content.label);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        contentSpinner.setAdapter(adapter);
        contentSpinner.setEnabled(!contents.isEmpty());
        contentSpinner.setSelection(Math.max(0, contents.indexOf(selected)));
        contentSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (bindingSpinners || position < 0 || position >= contents.size()) return;
                selectContent(contents.get(position));
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        bindingSpinners = false;
    }

    private void switchArtboard(String artboard) {
        if (riveView == null) return;
        List<Content> entries = contentByArtboard.get(artboard);
        if (entries == null || entries.isEmpty()) return;
        Content content = entries.get(0);
        try {
            bindingSpinners = true;
            riveView.setArtboardName(artboard);
            riveView.stop();
            riveView.play(content.name, Loop.AUTO, Direction.AUTO,
                    content.stateMachine, true);
        } catch (Throwable ignored) {
            return;
        } finally {
            bindingSpinners = false;
        }
        current = content;
        playing = true;
        bindContents(artboard, content);
        updatePlayButton();
    }

    private void selectContent(Content content) {
        if (riveView == null || content == null) return;
        try {
            riveView.stop();
            riveView.play(content.name, Loop.AUTO, Direction.AUTO,
                    content.stateMachine, true);
        } catch (Throwable ignored) {
            return;
        }
        current = content;
        playing = true;
        updatePlayButton();
    }

    private void togglePlayback() {
        if (riveView == null || current == null || loading) return;
        if (playing) {
            riveView.pause();
            playing = false;
        } else {
            riveView.play(current.name, Loop.AUTO, Direction.AUTO,
                    current.stateMachine, true);
            playing = true;
        }
        updatePlayButton();
    }

    private void restart() {
        if (riveView == null || current == null || loading) return;
        try {
            riveView.stop();
            riveView.play(current.name, Loop.AUTO, Direction.AUTO,
                    current.stateMachine, true);
        } catch (Throwable ignored) {
            return;
        }
        playing = true;
        updatePlayButton();
    }

    private void updatePlayButton() {
        playButton.setIconResource(playing ? R.drawable.pause_24px : R.drawable.play_24px);
        playButton.setText(playing ? R.string.rive_pause : R.string.rive_play);
        playButton.setContentDescription(getString(playing ? R.string.rive_pause : R.string.rive_play));
        restartButton.setEnabled(riveView != null && current != null);
    }

    private static byte[] readAllBytes(File file, long cap) throws IOException {
        long length = file.length();
        if (length > cap) throw new IOException("File is larger than " + cap + " bytes");
        ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.min(length, 1 << 16));
        byte[] buffer = new byte[16 * 1024];
        try (FileInputStream in = new FileInputStream(file)) {
            int read;
            long total = 0;
            while ((read = in.read(buffer)) > 0) {
                total += read;
                if (total > cap) throw new IOException("File is larger than " + cap + " bytes");
                out.write(buffer, 0, read);
            }
        }
        return out.toByteArray();
    }

    private void showFailure(String message) {        loading = false;
        progress.setVisibility(View.GONE);
        status.setText(message);
        status.setTextColor(MaterialColors.getColor(status,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        status.setVisibility(View.VISIBLE);
        controls.setVisibility(View.GONE);
        AppFont.applyTo(status);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (current != null) {
            outState.putString(STATE_CONTENT, current.name);
        }
        if (artboards.size() > 1) {
            outState.putString(STATE_ARTBOARD, artboards.get(
                    Math.max(0, artboardSpinner.getSelectedItemPosition())));
        }
        outState.putBoolean(STATE_PLAYING, playing);
    }

    @Override
    protected void onDestroy() {
        riveDownloadGeneration++;
        if (riveDownloadTask != null) riveDownloadTask.cancel(true);
        if (riveDownloadDialog != null) riveDownloadDialog.dismiss();
        super.onDestroy();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (riveView != null) riveView.pause();
        playing = false;
        updatePlayButton();
    }

    private static final class LoadResult {
        app.rive.runtime.kotlin.core.File file;
        final Map<String, List<Content>> content = new LinkedHashMap<>();
        String failure;
        boolean notRive;
        boolean runtimeUnavailable;
        boolean runtimeDownloadFailed;
    }
}
