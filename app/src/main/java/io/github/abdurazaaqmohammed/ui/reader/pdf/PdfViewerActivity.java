package io.github.abdurazaaqmohammed.ui.reader.pdf;

import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.util.LruCache;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.card.MaterialCardView;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.reader.pdf.PdfRenderSession;
import io.github.abdurazaaqmohammed.domain.reader.settings.KeyValuePrefs;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.reader.book.UnifiedReaderActivity;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.File;
import java.io.FileInputStream;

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

    static final String PREF_NIGHT_MODE = "pdf_night_mode_enabled";
    static final String PREF_EYE_PROTECTION = "pdf_eye_protection_enabled";
    static final String PREF_EYE_COMFORT_INTENSITY = "pdf_eye_comfort_intensity";
    static final String PREF_READER_BRIGHTNESS = "pdf_reader_brightness";
    static final String PREF_READER_CONTRAST = "pdf_reader_contrast";
    static final String PREF_READER_FIT_PAGE = "pdf_reader_fit_page";
    private static final int BITMAP_CACHE_CAPACITY = 8;

    private File pdfFile;
    private PdfRenderSession renderSession;
    int pageCount = 0;
    final Object rendererLock = new Object();
    final LruCache<Integer, Bitmap> bitmapCache = new LruCache<>(BITMAP_CACHE_CAPACITY);

    Toolbar toolbar;
    private TextView toolbarTitle;
    TextView pageInfo;
    ImageButton btnNightMode;
    ImageButton btnShare;
    ImageButton btnFullscreen;
    ImageButton btnOpenWith;
    ImageButton btnSettings;
    View brightnessOverlay;

    private View contentArea;
    ViewPager2 viewPager;
    private PdfPageAdapter pageAdapter;

    View eyeComfortOverlay;
    MaterialCardView fabEyeComfort;
    ImageView fabEyeComfortIcon;
    MaterialCardView eyeComfortPill;
    TextView eyeComfortPillText;
    MaterialCardView eyeComfortBar;
    SeekBar eyeComfortSeekBar;
    TextView eyeComfortPercent;

    KeyValuePrefs prefs;
    boolean isNightMode = false;
    boolean isEyeProtection = false;
    int eyeComfortIntensity = 30;
    int readerBrightness = 100;
    int readerContrast = 100;
    boolean fitPage = false;
    boolean isFullscreen = false;

    final Handler handler = AppExecutors.mainHandler();
    final PdfReaderChromeHelper chrome = new PdfReaderChromeHelper(this);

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
            cleanupRenderer();
            renderSession = ServiceLocator.get().pdfRenderSessionFactory().open(pdfFile);
            pageCount = renderSession.pageCount();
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
        chrome.setupActions();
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
        prefs = ServiceLocator.get().readerKeyValuePrefs();
        isNightMode = prefs.getBoolean(PREF_NIGHT_MODE, false);
        isEyeProtection = prefs.getBoolean(PREF_EYE_PROTECTION, false);
        eyeComfortIntensity = prefs.getInt(PREF_EYE_COMFORT_INTENSITY, 30);
        readerBrightness = prefs.getInt(PREF_READER_BRIGHTNESS, 100);
        readerContrast = Math.max(50, Math.min(150, prefs.getInt(PREF_READER_CONTRAST, 100)));
        fitPage = prefs.getBoolean(PREF_READER_FIT_PAGE, false);

        applyNightMode(isNightMode);
        chrome.applyEyeProtection(isEyeProtection);
        chrome.applyReaderBrightness(readerBrightness);
    }

    void applyNightMode(boolean night) {
        if (night) {
            contentArea.setBackgroundColor(Color.BLACK);
            viewPager.setBackgroundColor(Color.BLACK);
            btnNightMode.setColorFilter(com.google.android.material.color.MaterialColors.getColor(
                    btnNightMode, com.google.android.material.R.attr.colorTertiary, 0xFFFFD54F));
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

    @Override
    public void onBackPressed() {
        if (isFullscreen) {
            chrome.toggleFullscreen();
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

    void sharePdfFile() {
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

    void openWithExternalApp() {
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
                chrome.hideEyeComfortBar();
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    private void setupViewPager() {
        viewPager.setOrientation(ViewPager2.ORIENTATION_HORIZONTAL);
        pageAdapter = new PdfPageAdapter(this, viewPager);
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

    void updatePagerInputForCurrentPage() {
        RecyclerView rv = (RecyclerView) viewPager.getChildAt(0);
        RecyclerView.ViewHolder holder = rv.findViewHolderForAdapterPosition(viewPager.getCurrentItem());
        PdfZoomImageView image = holder == null ? null : holder.itemView.findViewById(R.id.pageImageView);
        viewPager.setUserInputEnabled(image == null || image.getCurrentScale() <= 1.05f);
    }

    PdfRenderSession renderSession() {
        return renderSession;
    }

    private void cleanupRenderer() {
        synchronized (rendererLock) {
            if (renderSession != null) {
                try {
                    renderSession.close();
                } catch (Exception ignored) {}
                renderSession = null;
            }
        }
    }

    @Override
    protected void onDestroy() {
        chrome.cancelPendingCallbacks();
        bitmapCache.evictAll();
        cleanupRenderer();
        super.onDestroy();
    }
}
