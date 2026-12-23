package io.github.abdurazaaqmohammed.ui.viewer;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.FileProvider;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.slider.Slider;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.editor.EditorLongPressHints;

import java.io.File;
import java.io.FileInputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Legacy PDF viewer. File opening now routes to {@link UnifiedReaderActivity};
 * this screen stays for its settings tests and as a fallback.
 * High-performance PDF Viewer Activity featuring:
 * - Edge-to-edge fit-width rendering with two-finger pinch-to-zoom (in/out) and double-tap zoom.
 * - Hardware-accelerated Night Mode (Invert Matrix) turning background AMOLED black and blue headers gold.
 * - Persistent Eye Protection reading mode with floating action button (FAB) and feedback pill.
 * - In-memory LruCache for instantaneous page navigation without re-rendering lag.
 * - Immersive fullscreen toggle, file sharing, open-with, and marquee title display.
 */
public class PdfViewerActivity extends BaseActivity {

    public static final String EXTRA_FILE_PATH = "file_path";
    public static final String EXTRA_FILE_NAME = "file_name";

    private static final String PREF_NIGHT_MODE = "pdf_night_mode_enabled";
    private static final String PREF_EYE_PROTECTION = "pdf_eye_protection_enabled";
    private static final String PREF_EYE_COMFORT_INTENSITY = "pdf_eye_comfort_intensity";
    private static final String PREF_READER_BRIGHTNESS = "pdf_reader_brightness";
    private static final String PREF_READER_CONTRAST = "pdf_reader_contrast";
    private static final String PREF_READER_FIT_PAGE = "pdf_reader_fit_page";
    private static final long EYE_COMFORT_AUTO_DISMISS_MS = 2500L;
    private static final long PILL_AUTO_DISMISS_MS = 1800L;
    private static final int BITMAP_CACHE_CAPACITY = 8;

    private File pdfFile;
    private ParcelFileDescriptor pfd;
    private PdfRenderer renderer;
    private int pageCount = 0;
    private final Object rendererLock = new Object();
    private final ExecutorService renderExecutor = Executors.newFixedThreadPool(2);
    private final LruCache<Integer, Bitmap> bitmapCache = new LruCache<>(BITMAP_CACHE_CAPACITY);

    private Toolbar toolbar;
    private TextView toolbarTitle;
    private TextView pageInfo;
    private ImageButton btnNightMode;
    private ImageButton btnShare;
    private ImageButton btnFullscreen;
    private ImageButton btnOpenWith;
    private ImageButton btnSettings;
    private View brightnessOverlay;

    private View contentArea;
    private ViewPager2 viewPager;
    private PdfPageAdapter pageAdapter;

    private View eyeComfortOverlay;
    private MaterialCardView fabEyeComfort;
    private ImageView fabEyeComfortIcon;
    private MaterialCardView eyeComfortPill;
    private TextView eyeComfortPillText;
    private MaterialCardView eyeComfortBar;
    private SeekBar eyeComfortSeekBar;
    private TextView eyeComfortPercent;

    private SharedPreferences prefs;
    private boolean isNightMode = false;
    private boolean isEyeProtection = false;
    private int eyeComfortIntensity = 30;
    private int readerBrightness = 100;
    private int readerContrast = 100;
    private boolean fitPage = false;
    private boolean isFullscreen = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideEyeComfortBarRunnable = this::hideEyeComfortBar;
    private final Runnable hidePillRunnable = this::hideEyePill;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pdf_viewer);

        String path = getIntent().getStringExtra(EXTRA_FILE_PATH);
        String name = getIntent().getStringExtra(EXTRA_FILE_NAME);

        if (path == null) {
            MpFeedback.show(this, getString(R.string.cannot_open_item), null);
            finish();
            return;
        }

        pdfFile = new File(path);
        if (!pdfFile.exists() || !pdfFile.canRead() || pdfFile.length() < 4) {
            MpFeedback.show(this, getString(R.string.cannot_open_item), null);
            finish();
            return;
        }

        if (name == null || name.isEmpty()) {
            name = pdfFile.getName();
        }

        try (FileInputStream fis = new FileInputStream(pdfFile)) {
            byte[] header = new byte[4];
            if (fis.read(header) != 4 || header[0] != '%' || header[1] != 'P' || header[2] != 'D' || header[3] != 'F') {
                MpFeedback.show(this, getString(R.string.cannot_open_item), null);
                finish();
                return;
            }
        } catch (Exception e) {
            MpFeedback.show(this, getString(R.string.cannot_open_item), null);
            finish();
            return;
        }

        try {
            pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(pfd);
            pageCount = renderer.getPageCount();
            if (pageCount <= 0) {
                cleanupRenderer();
                MpFeedback.show(this, getString(R.string.cannot_open_item), null);
                finish();
                return;
            }
        } catch (Exception e) {
            cleanupRenderer();
            MpFeedback.show(this, getString(R.string.cannot_open_item), null);
            finish();
            return;
        }

        initViews(name);
        loadPreferences();
        setupViewPager();
        setupActions();
        EditorLongPressHints.showIfNeeded(this, "pdf_viewer", R.string.pdf_viewer,
                EditorLongPressHints.hint(R.string.lp_target_pdf_eye_comfort, R.string.lp_action_pdf_eye_comfort));
    }

    private void initViews(String fileName) {
        toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        toolbarTitle = findViewById(R.id.toolbarTitle);
        toolbarTitle.setText(fileName);
        toolbarTitle.setSelected(true);

        pageInfo = findViewById(R.id.pageInfo);
        btnNightMode = findViewById(R.id.btnNightMode);
        btnShare = findViewById(R.id.btnShare);
        btnFullscreen = findViewById(R.id.btnFullscreen);
        btnOpenWith = findViewById(R.id.btnOpenWith);
        btnSettings = findViewById(R.id.btnSettings);
        brightnessOverlay = findViewById(R.id.brightnessOverlay);

        contentArea = findViewById(R.id.contentArea);
        viewPager = findViewById(R.id.viewPager);
        eyeComfortOverlay = findViewById(R.id.eyeComfortOverlay);

        fabEyeComfort = findViewById(R.id.fabEyeComfort);
        fabEyeComfortIcon = findViewById(R.id.fabEyeComfortIcon);

        eyeComfortPill = findViewById(R.id.eyeComfortPill);
        eyeComfortPillText = findViewById(R.id.eyeComfortPillText);

        eyeComfortBar = findViewById(R.id.eyeComfortBar);
        eyeComfortSeekBar = findViewById(R.id.eyeComfortSeekBar);
        eyeComfortPercent = findViewById(R.id.eyeComfortPercent);
    }

    private void loadPreferences() {
        prefs = PreferenceManager.getDefaultSharedPreferences(this);
        isNightMode = prefs.getBoolean(PREF_NIGHT_MODE, false);
        isEyeProtection = prefs.getBoolean(PREF_EYE_PROTECTION, false);
        eyeComfortIntensity = prefs.getInt(PREF_EYE_COMFORT_INTENSITY, 30);
        readerBrightness = prefs.getInt(PREF_READER_BRIGHTNESS, 100);
        readerContrast = Math.max(50, Math.min(150, prefs.getInt(PREF_READER_CONTRAST, 100)));
        fitPage = prefs.getBoolean(PREF_READER_FIT_PAGE, false);

        applyNightMode(isNightMode);
        applyEyeProtection(isEyeProtection);
        applyReaderBrightness(readerBrightness);
    }

    private void applyReaderBrightness(int percent) {
        readerBrightness = Math.max(20, Math.min(100, percent));
        int alpha = Math.round((100 - readerBrightness) * 2.55f);
        brightnessOverlay.setBackgroundColor(Color.argb(alpha, 0, 0, 0));
    }

    private float contrastFactor() {
        return readerContrast / 100f;
    }

    private void applyReaderContrastToVisiblePages() {
        RecyclerView rv = (RecyclerView) viewPager.getChildAt(0);
        if (rv == null) return;
        for (int i = 0; i < rv.getChildCount(); i++) {
            PdfZoomImageView img = rv.getChildAt(i).findViewById(R.id.pageImageView);
            if (img != null) {
                img.setContrast(contrastFactor());
            }
        }
    }

    private void applyReaderFitToVisiblePages() {
        RecyclerView rv = (RecyclerView) viewPager.getChildAt(0);
        if (rv == null) return;
        for (int i = 0; i < rv.getChildCount(); i++) {
            PdfZoomImageView img = rv.getChildAt(i).findViewById(R.id.pageImageView);
            if (img != null) img.setFitPage(fitPage);
        }
    }

    private void setupActions() {
        btnNightMode.setOnClickListener(v -> {
            isNightMode = !isNightMode;
            if (isNightMode && isEyeProtection) {
                isEyeProtection = false;
                prefs.edit().putBoolean(PREF_EYE_PROTECTION, false).apply();
                applyEyeProtection(false);
            }
            prefs.edit().putBoolean(PREF_NIGHT_MODE, isNightMode).apply();
            applyNightMode(isNightMode);
        });

        btnShare.setOnClickListener(v -> sharePdfFile());
        btnFullscreen.setOnClickListener(v -> toggleFullscreen());
        btnOpenWith.setOnClickListener(v -> openWithExternalApp());
        btnSettings.setOnClickListener(v -> showReaderSettings());

        fabEyeComfort.setOnClickListener(v -> {
            isEyeProtection = !isEyeProtection;
            if (isEyeProtection && isNightMode) {
                isNightMode = false;
                prefs.edit().putBoolean(PREF_NIGHT_MODE, false).apply();
                applyNightMode(false);
            }
            prefs.edit().putBoolean(PREF_EYE_PROTECTION, isEyeProtection).apply();
            applyEyeProtection(isEyeProtection);
            showEyePill(getString(isEyeProtection ? R.string.eye_protection_on : R.string.eye_protection_off));
        });

        fabEyeComfort.setOnLongClickListener(v -> {
            if (eyeComfortBar.getVisibility() == View.VISIBLE) {
                hideEyeComfortBar();
            } else {
                showEyeComfortBar();
            }
            return true;
        });

        eyeComfortSeekBar.setProgress(eyeComfortIntensity);
        eyeComfortPercent.setText(eyeComfortIntensity + "%");

        eyeComfortSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                eyeComfortIntensity = progress;
                eyeComfortPercent.setText(progress + "%");
                if (isEyeProtection) {
                    updateEyeOverlayAlpha(progress);
                }
                if (fromUser) {
                    prefs.edit().putInt(PREF_EYE_COMFORT_INTENSITY, progress).apply();
                    resetEyeComfortDismissTimer();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                handler.removeCallbacks(hideEyeComfortBarRunnable);
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                resetEyeComfortDismissTimer();
            }
        });
    }

    private void showReaderSettings() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        int pad = UiButtons.dp(dialogContext, 20);
        LinearLayout box = new LinearLayout(dialogContext);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, UiButtons.dp(dialogContext, 8), pad, UiButtons.dp(dialogContext, 8));

        TextView brightnessLabel = readerSettingsLabel(dialogContext);
        box.addView(brightnessLabel);

        Slider brightnessBar = MpFields.integerSlider(dialogContext, 20, 100, readerBrightness, value -> {
            applyReaderBrightness(value);
            prefs.edit().putInt(PREF_READER_BRIGHTNESS, readerBrightness).apply();
            brightnessLabel.setText(getString(R.string.pdf_settings_brightness) + "  " + readerBrightness + "%");
        });
        labelReaderSlider(brightnessLabel, brightnessBar, R.string.pdf_settings_brightness);
        box.addView(brightnessBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView contrastLabel = readerSettingsLabel(dialogContext);
        contrastLabel.setPadding(0, UiButtons.dp(dialogContext, 14), 0, 0);
        box.addView(contrastLabel);

        Slider contrastBar = MpFields.integerSlider(dialogContext, 50, 150, readerContrast, value -> {
            readerContrast = value;
            prefs.edit().putInt(PREF_READER_CONTRAST, readerContrast).apply();
            applyReaderContrastToVisiblePages();
            contrastLabel.setText(getString(R.string.pdf_settings_contrast) + "  " + readerContrast + "%");
        });
        labelReaderSlider(contrastLabel, contrastBar, R.string.pdf_settings_contrast);
        box.addView(contrastBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView fitLabel = readerSettingsLabel(dialogContext);
        fitLabel.setText(R.string.pdf_settings_fit);
        fitLabel.setPadding(0, UiButtons.dp(dialogContext, 14), 0, UiButtons.dp(dialogContext, 4));
        box.addView(fitLabel);

        RadioGroup fitGroup = new RadioGroup(dialogContext);
        fitGroup.setId(View.generateViewId());
        fitGroup.setOrientation(RadioGroup.HORIZONTAL);
        fitLabel.setLabelFor(fitGroup.getId());
        MaterialRadioButton fitWidth = new MaterialRadioButton(dialogContext);
        fitWidth.setText(R.string.pdf_settings_fit_width);
        fitWidth.setId(View.generateViewId());
        MaterialRadioButton fitWhole = new MaterialRadioButton(dialogContext);
        fitWhole.setText(R.string.pdf_settings_fit_page);
        fitWhole.setId(View.generateViewId());
        for (MaterialRadioButton option : new MaterialRadioButton[]{fitWidth, fitWhole}) {
            option.setMinimumHeight(UiButtons.dp(dialogContext, 48));
            option.setSingleLine(false);
            AppFont.applyTo(option);
            fitGroup.addView(option, new RadioGroup.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        fitGroup.check(fitPage ? fitWhole.getId() : fitWidth.getId());
        box.addView(fitGroup, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        brightnessLabel.setText(getString(R.string.pdf_settings_brightness) + "  " + readerBrightness + "%");
        contrastLabel.setText(getString(R.string.pdf_settings_contrast) + "  " + readerContrast + "%");

        fitGroup.setOnCheckedChangeListener((group, checkedId) -> {
            boolean nextFitPage = checkedId == fitWhole.getId();
            if (fitPage == nextFitPage) return;
            fitPage = nextFitPage;
            prefs.edit().putBoolean(PREF_READER_FIT_PAGE, fitPage).apply();
            applyReaderFitToVisiblePages();
        });

        ScrollView scroll = new ScrollView(dialogContext);
        scroll.addView(box);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.pdf_reader_settings)
                .setView(scroll)
                .setPositiveButton(R.string.done, null)
                .setNeutralButton(R.string.pdf_settings_reset, (d, which) -> resetReaderSettings()));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private TextView readerSettingsLabel(Context context) {
        TextView label = new TextView(context);
        label.setTextSize(14f);
        label.setTextColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
        AppFont.applyTo(label);
        return label;
    }

    private void labelReaderSlider(TextView label, Slider slider, int labelRes) {
        slider.setId(View.generateViewId());
        label.setLabelFor(slider.getId());
        slider.setContentDescription(getString(labelRes));
        slider.setLabelFormatter(value -> Math.round(value) + "%");
        slider.setMinimumHeight(UiButtons.dp(slider.getContext(), 48));
    }

    private void resetReaderSettings() {
        boolean fitChanged = fitPage;
        readerBrightness = 100;
        readerContrast = 100;
        fitPage = false;
        prefs.edit()
                .putInt(PREF_READER_BRIGHTNESS, readerBrightness)
                .putInt(PREF_READER_CONTRAST, readerContrast)
                .putBoolean(PREF_READER_FIT_PAGE, fitPage)
                .apply();
        applyReaderBrightness(readerBrightness);
        applyReaderContrastToVisiblePages();
        if (fitChanged) applyReaderFitToVisiblePages();
    }


    private void applyNightMode(boolean night) {
        if (night) {
            contentArea.setBackgroundColor(Color.BLACK);
            viewPager.setBackgroundColor(Color.BLACK);
            btnNightMode.setColorFilter(Color.parseColor("#FFD54F"));
        } else {
            contentArea.setBackgroundColor(Color.WHITE);
            viewPager.setBackgroundColor(Color.WHITE);
            btnNightMode.clearColorFilter();
        }

        // Instant update on all visible attached page views without re-rendering bitmaps
        RecyclerView rv = (RecyclerView) viewPager.getChildAt(0);
        if (rv != null) {
            for (int i = 0; i < rv.getChildCount(); i++) {
                View child = rv.getChildAt(i);
                PdfZoomImageView img = child.findViewById(R.id.pageImageView);
                if (img != null) {
                    img.setNightMode(night);
                }
            }
        }
    }

    private void applyEyeProtection(boolean enabled) {
        if (enabled) {
            fabEyeComfort.setCardBackgroundColor(com.google.android.material.color.MaterialColors.getColor(
                    this, com.google.android.material.R.attr.colorError, 0xFFD32F2F));
            if (fabEyeComfortIcon != null) {
                fabEyeComfortIcon.setColorFilter(com.google.android.material.color.MaterialColors.getColor(
                        this, com.google.android.material.R.attr.colorOnError, Color.WHITE));
            }
            eyeComfortOverlay.setVisibility(View.VISIBLE);
            updateEyeOverlayAlpha(eyeComfortIntensity);
        } else {
            fabEyeComfort.setCardBackgroundColor(com.google.android.material.color.MaterialColors.getColor(
                    this, com.google.android.material.R.attr.colorSurfaceContainerHighest, 0xFF212121));
            if (fabEyeComfortIcon != null) {
                fabEyeComfortIcon.setColorFilter(com.google.android.material.color.MaterialColors.getColor(
                        this, com.google.android.material.R.attr.colorOnSurface, Color.WHITE));
            }
            eyeComfortOverlay.setVisibility(View.GONE);
        }
    }

    private void updateEyeOverlayAlpha(int intensity) {
        int alpha = (int) (intensity * 2.55f);
        if (alpha < 35) alpha = 35;
        if (alpha > 190) alpha = 190;
        eyeComfortOverlay.setBackgroundColor(Color.argb(alpha, 255, 185, 90));
    }

    private void showEyePill(String message) {
        handler.removeCallbacks(hidePillRunnable);
        eyeComfortPillText.setText(message);
        eyeComfortPill.setAlpha(0f);
        eyeComfortPill.setVisibility(View.VISIBLE);
        eyeComfortPill.animate().alpha(1f).setDuration(180).setListener(null).start();
        handler.postDelayed(hidePillRunnable, PILL_AUTO_DISMISS_MS);
    }

    private void hideEyePill() {
        if (eyeComfortPill != null && eyeComfortPill.getVisibility() == View.VISIBLE) {
            eyeComfortPill.animate().alpha(0f).setDuration(200).setListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    eyeComfortPill.setVisibility(View.GONE);
                }
            }).start();
        }
    }

    private void showEyeComfortBar() {
        eyeComfortBar.setVisibility(View.VISIBLE);
        eyeComfortSeekBar.setProgress(eyeComfortIntensity);
        eyeComfortPercent.setText(eyeComfortIntensity + "%");
        resetEyeComfortDismissTimer();
    }

    private void hideEyeComfortBar() {
        handler.removeCallbacks(hideEyeComfortBarRunnable);
        if (eyeComfortBar != null) {
            eyeComfortBar.setVisibility(View.GONE);
        }
    }

    private void resetEyeComfortDismissTimer() {
        handler.removeCallbacks(hideEyeComfortBarRunnable);
        handler.postDelayed(hideEyeComfortBarRunnable, EYE_COMFORT_AUTO_DISMISS_MS);
    }

    private void toggleFullscreen() {
        isFullscreen = !isFullscreen;
        if (isFullscreen) {
            toolbar.setVisibility(View.GONE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowInsetsController controller = getWindow().getInsetsController();
                if (controller != null) {
                    controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } else {
                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }
        } else {
            toolbar.setVisibility(View.VISIBLE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowInsetsController controller = getWindow().getInsetsController();
                if (controller != null) {
                    controller.show(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                }
            } else {
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (isFullscreen) {
            toggleFullscreen();
            return;
        }
        super.onBackPressed();
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    private void sharePdfFile() {
        if (pdfFile == null) return;
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", pdfFile);
            Intent intent = new Intent(Intent.ACTION_SEND)
                    .setType("application/pdf")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri(uri.toString(), uri));
            startActivity(Intent.createChooser(intent, getString(R.string.share)));
        } catch (Exception e) {
            feedback(R.string.cannot_open_item);
        }
    }

    private void openWithExternalApp() {
        if (pdfFile == null) return;
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", pdfFile);
            Intent intent = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/pdf")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri(uri.toString(), uri));
            startActivity(Intent.createChooser(intent, getString(R.string.open_with)));
        } catch (Exception e) {
            feedback(R.string.cannot_open_item);
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev.getAction() == MotionEvent.ACTION_DOWN && eyeComfortBar != null && eyeComfortBar.getVisibility() == View.VISIBLE) {
            Rect barRect = new Rect();
            eyeComfortBar.getGlobalVisibleRect(barRect);
            Rect fabRect = new Rect();
            fabEyeComfort.getGlobalVisibleRect(fabRect);
            int x = (int) ev.getRawX();
            int y = (int) ev.getRawY();
            if (!barRect.contains(x, y) && !fabRect.contains(x, y)) {
                hideEyeComfortBar();
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    private void setupViewPager() {
        viewPager.setOrientation(ViewPager2.ORIENTATION_HORIZONTAL);
        pageAdapter = new PdfPageAdapter();
        viewPager.setAdapter(pageAdapter);
        pageInfo.setText("1 / " + pageCount);

        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                pageInfo.setText((position + 1) + " / " + pageCount);
                updatePagerInputForCurrentPage();
            }
        });
    }

    private void updatePagerInputForCurrentPage() {
        RecyclerView rv = (RecyclerView) viewPager.getChildAt(0);
        RecyclerView.ViewHolder holder = rv.findViewHolderForAdapterPosition(viewPager.getCurrentItem());
        PdfZoomImageView image = holder == null ? null : holder.itemView.findViewById(R.id.pageImageView);
        viewPager.setUserInputEnabled(image == null || image.getCurrentScale() <= 1.05f);
    }

    private class PdfPageAdapter extends RecyclerView.Adapter<PdfPageAdapter.PageViewHolder> {

        @NonNull
        @Override
        public PageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_pdf_page, parent, false);
            return new PageViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull PageViewHolder holder, int position) {
            holder.pageImageView.setNightMode(isNightMode);
            holder.pageImageView.setContrast(contrastFactor());
            holder.pageImageView.setFitPage(fitPage);
            holder.pageImageView.setOnClickListener(v -> toggleFullscreen());
            final int pos = position;

            holder.pageImageView.setScaleChangeListener(scale -> {
                // Disable ViewPager2 horizontal intercept when zoomed in so user can pan freely
                if (holder.getBindingAdapterPosition() == viewPager.getCurrentItem()) {
                    viewPager.setUserInputEnabled(scale <= 1.05f);
                }
            });

            Bitmap cached = bitmapCache.get(pos);
            if (cached != null && !cached.isRecycled()) {
                holder.pageLoading.setVisibility(View.GONE);
                holder.pageImageView.setImageBitmap(cached);
                return;
            }

            holder.pageLoading.setVisibility(View.VISIBLE);
            holder.pageImageView.setImageBitmap(null);

            renderExecutor.execute(() -> {
                Bitmap bitmap = null;
                synchronized (rendererLock) {
                    if (renderer == null || isFinishing() || isDestroyed()) return;
                    PdfRenderer.Page page = null;
                    try {
                        page = renderer.openPage(pos);
                        int pw = page.getWidth();
                        int ph = page.getHeight();
                        if (pw <= 0 || ph <= 0) {
                            pw = 1080;
                            ph = 1920;
                        }
                        int screenW = getResources().getDisplayMetrics().widthPixels;
                        if (screenW <= 0) screenW = 1080;
                        // High-DPI target resolution for crystal clear text when zoomed
                        int targetW = Math.min((int) (screenW * 1.5f), 2048);
                        int targetH = Math.max(1, (int) ((float) ph / pw * targetW));

                        bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
                        bitmap.eraseColor(Color.WHITE);
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    } catch (Throwable ignored) {
                    } finally {
                        if (page != null) {
                            try {
                                page.close();
                            } catch (Exception ignored) {}
                        }
                    }
                }

                final Bitmap renderedBitmap = bitmap;
                if (renderedBitmap != null) {
                    bitmapCache.put(pos, renderedBitmap);
                }

                AppExecutors.runOnUiIfAlive(PdfViewerActivity.this, () -> {
                    if (!isFinishing() && !isDestroyed()) {
                        if (holder.getBindingAdapterPosition() == pos) {
                            holder.pageLoading.setVisibility(View.GONE);
                            if (renderedBitmap != null) {
                                holder.pageImageView.setImageBitmap(renderedBitmap);
                            }
                        }
                    }
                });
            });
        }

        @Override
        public void onViewAttachedToWindow(@NonNull PageViewHolder holder) {
            super.onViewAttachedToWindow(holder);
            // RecyclerView can return a cached, already-bound page without onBindViewHolder.
            holder.pageImageView.setNightMode(isNightMode);
            holder.pageImageView.setContrast(contrastFactor());
            holder.pageImageView.setFitPage(fitPage);
            updatePagerInputForCurrentPage();
        }

        @Override
        public void onViewRecycled(@NonNull PageViewHolder holder) {
            super.onViewRecycled(holder);
            holder.pageImageView.setImageBitmap(null);
            holder.pageImageView.resetZoom();
            holder.pageLoading.setVisibility(View.VISIBLE);
        }

        @Override
        public int getItemCount() {
            return pageCount;
        }

        class PageViewHolder extends RecyclerView.ViewHolder {
            final PdfZoomImageView pageImageView;
            final ProgressBar pageLoading;

            PageViewHolder(@NonNull View itemView) {
                super(itemView);
                pageImageView = itemView.findViewById(R.id.pageImageView);
                pageLoading = itemView.findViewById(R.id.pageLoading);
            }
        }
    }

    private void cleanupRenderer() {
        synchronized (rendererLock) {
            if (renderer != null) {
                try {
                    renderer.close();
                } catch (Exception ignored) {}
                renderer = null;
            }
            if (pfd != null) {
                try {
                    pfd.close();
                } catch (Exception ignored) {}
                pfd = null;
            }
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(hideEyeComfortBarRunnable);
        handler.removeCallbacks(hidePillRunnable);
        renderExecutor.shutdown();
        bitmapCache.evictAll();
        cleanupRenderer();
        super.onDestroy();
    }
}
