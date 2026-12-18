package io.github.abdurazaaqmohammed.ui.viewer;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.LruCache;
import android.graphics.Rect;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.MimeTypeMap;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.slider.Slider;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.reader.DjvuEngine;
import io.github.abdurazaaqmohammed.feature.reader.DjvuPack;
import io.github.abdurazaaqmohammed.feature.reader.EpubEngine;
import io.github.abdurazaaqmohammed.feature.reader.ImagePageEngine;
import io.github.abdurazaaqmohammed.feature.reader.OfficeDocEngine;
import io.github.abdurazaaqmohammed.feature.reader.PdfPageEngine;
import io.github.abdurazaaqmohammed.feature.reader.MupdfPack;
import io.github.abdurazaaqmohammed.feature.reader.ReaderEngine;
import io.github.abdurazaaqmohammed.feature.reader.ReaderFormat;
import io.github.abdurazaaqmohammed.feature.reader.ReaderPackDownloader;
import io.github.abdurazaaqmohammed.feature.reader.ReaderSettings;
import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;
import io.github.abdurazaaqmohammed.feature.reader.TextBookEngine;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Unified reader for PDF, EPUB and the other book/document formats.
 * One settings model ({@link ReaderSettings}), one position/bookmark/quote
 * store ({@link ReaderStore}), one chrome: contents, search, bookmarks,
 * quotes, read-aloud, brightness/eye overlays, paged or scroll mode.
 * DJVU rendering uses the optional DjVuLibre pack and PDF text
 * (search/TTS) the optional MuPDF pack, each downloaded only after
 * consent; everything else needs no external library.
 */
public class UnifiedReaderActivity extends BaseActivity {

    public static final String EXTRA_FILE_PATH = "file_path";
    public static final String EXTRA_FILE_NAME = "file_name";
    public static final String EXTRA_EPUB_FILE_PATH = "epub_file_path";
    public static final String EXTRA_EPUB_FILE_NAME = "epub_file_name";

    private static final int MENU_CONTENTS = 1;
    private static final int MENU_SEARCH = 2;
    private static final int MENU_BOOKMARKS = 3;
    private static final int MENU_ADD_BOOKMARK = 4;
    private static final int MENU_QUOTES = 5;
    private static final int MENU_ADD_QUOTE = 6;
    private static final int MENU_TTS = 7;
    private static final int MENU_SETTINGS = 8;
    private static final int MENU_FULLSCREEN = 9;
    private static final int MENU_SHARE = 10;
    private static final int MENU_OPEN_WITH = 11;
    private static final int MENU_ABOUT = 12;
    private static final int MENU_QUOTE_SELECTION = 13;
    private static final int MENU_THEME = 14;
    private static final int MENU_OFFICE_MODE = 15;
    private static final int MENU_OFFICE_EXPORT = 16;
    private static final int MENU_ID_SELECTION_QUOTE = 1001;

    private static final String KEY_UNIT = "reader_unit";
    private static final String KEY_FRACTION = "reader_fraction";
    private static final String KEY_CHROME = "reader_chrome_visible";
    private static final int BITMAP_CACHE_CAPACITY = 8;
    private static final float DARK_LUMINANCE = 0.35f;

    private File bookFile;
    private String displayName;
    private ReaderFormat format;
    private ReaderSettings settings;
    private ReaderStore store;
    private volatile ReaderEngine engine;
    private ReaderStore.BookState bookState;
    private int currentUnit;
    private float currentFraction;
    private boolean destroyed;
    private long openGeneration;
    private long loadGeneration;
    private boolean chromeVisible = true;
    private boolean fullscreen;
    /** Office engines: true after the user switches to page-image view. */
    private boolean officeImageMode;
    private boolean ttsPlaying;
    private long ttsGeneration;
    private List<String> ttsChunks = Collections.emptyList();
    private int ttsChunkIndex;
    private String ttsExpectedUtteranceId;
    private boolean selectionActive;
    private String activePdfSearchQuery;
    private TextToSpeech tts;
    private boolean ttsReady;

    private Toolbar toolbar;
    private View topChrome;
    private View bottomBar;
    private TextView unitLabel;
    private TextView percentLabel;
    private SeekBar progressSeek;
    private Button prevButton;
    private Button nextButton;
    private ProgressBar loadingBar;
    private FrameLayout contentContainer;
    private WebView webView;
    private GeneratedBookClient generatedBookClient;
    private ViewPager2 viewPager;
    private RecyclerView pageList;
    private PageAdapter pagerAdapter;
    private PageAdapter listAdapter;
    private LinearLayoutManager listManager;
    private View brightnessOverlay;
    private View eyeOverlay;
    private boolean scrubbing;

    private final ExecutorService renderExecutor = Executors.newFixedThreadPool(2);
    private final ExecutorService packExecutor = Executors.newSingleThreadExecutor();
    private Future<?> packFuture;
    private final LruCache<Integer, Bitmap> bitmapCache = new LruCache<>(BITMAP_CACHE_CAPACITY);
    private final Handler handler = new Handler(Looper.getMainLooper());

    // Touch observation for tap zones / edge brightness swipe.
    private float downX;
    private float downY;
    private long downTime;
    private int downPointers;
    private boolean brightnessSwipe;
    private int brightnessSwipeStart;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        installSelectionMenuHook();
        String path = getIntent().getStringExtra(EXTRA_FILE_PATH);
        if (path == null) path = getIntent().getStringExtra(EXTRA_EPUB_FILE_PATH);
        displayName = getIntent().getStringExtra(EXTRA_FILE_NAME);
        if (displayName == null) displayName = getIntent().getStringExtra(EXTRA_EPUB_FILE_NAME);
        bookFile = path != null ? new File(path) : null;
        if (displayName == null || displayName.isEmpty()) {
            displayName = bookFile != null ? bookFile.getName() : "Reader";
        }
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        settings = new ReaderSettings(prefs);
        store = new ReaderStore(new File(getFilesDir(), "reader-store"));

        buildChrome();
        setContentView(rootView);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        // Menu clicks route through onOptionsItemSelected below (support
        // action bar owns the panel menu; see onCreateOptionsMenu).
        applyWindowSettings();

        if (bookFile == null || !bookFile.isFile()) {
            feedback(getString(R.string.cannot_open_item));
            finish();
            return;
        }
        format = ReaderFormat.detect(bookFile);
        if (savedInstanceState != null) {
            currentUnit = savedInstanceState.getInt(KEY_UNIT, 0);
            currentFraction = savedInstanceState.getFloat(KEY_FRACTION, 0f);
            chromeVisible = savedInstanceState.getBoolean(KEY_CHROME, true);
            applyChromeVisibility();
        }
        if (format == ReaderFormat.DJVU && !DjvuEngine.isInstalled(this)) {
            showDjvuPackConsent();
            return;
        }
        openBook();
    }

    // ---------- UI construction ----------

    private FrameLayout rootView;
    private LinearLayout rootColumn;

    private void buildChrome() {
        rootView = new FrameLayout(this);
        rootColumn = new LinearLayout(this);
        rootColumn.setOrientation(LinearLayout.VERTICAL);
        rootView.addView(rootColumn, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        toolbar = new Toolbar(this);
        toolbar.setTitle(displayName);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        topChrome = toolbar;
        rootColumn.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        loadingBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        loadingBar.setIndeterminate(true);
        loadingBar.setVisibility(View.GONE);
        rootColumn.addView(loadingBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        contentContainer = new FrameLayout(this);
        rootColumn.addView(contentContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        bottomBar = buildBottomBar();
        rootColumn.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        brightnessOverlay = new View(this);
        brightnessOverlay.setBackgroundColor(Color.BLACK);
        brightnessOverlay.setVisibility(View.GONE);
        rootView.addView(brightnessOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        eyeOverlay = new View(this);
        eyeOverlay.setVisibility(View.GONE);
        rootView.addView(eyeOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        applyBrightnessOverlay();
        applyEyeOverlay();
    }

    /**
     * Populates the support-action-bar menu. Must run from
     * onCreateOptionsMenu: AppCompat creates the panel menu when the
     * activity starts and discards items added directly to
     * toolbar.getMenu() before that point.
     */
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        populateToolbarMenu(menu);
        ThemeRegistry.tintMenuIcons(this, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        return onToolbarMenu(item) || super.onOptionsItemSelected(item);
    }

    private void populateToolbarMenu(Menu menu) {
        menu.add(Menu.NONE, MENU_SEARCH, Menu.NONE, R.string.reader_search)
                .setIcon(R.drawable.baseline_search_24)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_ALWAYS)
                .setContentDescription(getString(R.string.reader_search));
        menu.add(Menu.NONE, MENU_THEME, Menu.NONE, R.string.reader_theme_action)
                .setIcon(R.drawable.ic_night_mode)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_ALWAYS)
                .setContentDescription(getString(R.string.reader_theme_action));
        if (engine instanceof OfficeDocEngine) {
            menu.add(Menu.NONE, MENU_OFFICE_MODE, Menu.NONE,
                    officeImageMode ? R.string.reader_office_mode_html
                            : R.string.reader_office_mode_image)
                    .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER)
                    .setContentDescription(getString(R.string.reader_office_mode_toggle));
            menu.add(Menu.NONE, MENU_OFFICE_EXPORT, Menu.NONE,
                    R.string.reader_office_export_image)
                    .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER)
                    .setContentDescription(getString(R.string.reader_office_export_image));
        }
        menu.add(Menu.NONE, MENU_SETTINGS, Menu.NONE, R.string.pdf_reader_settings)
                .setIcon(R.drawable.baseline_settings_24)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_ALWAYS)
                .setContentDescription(getString(R.string.pdf_reader_settings));
        menu.add(Menu.NONE, MENU_TTS, Menu.NONE, R.string.reader_tts_read)
                .setIcon(R.drawable.play_24px)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_ALWAYS);
        menu.add(Menu.NONE, MENU_CONTENTS, Menu.NONE, R.string.reader_contents)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.add(Menu.NONE, MENU_BOOKMARKS, Menu.NONE, R.string.reader_bookmarks)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.add(Menu.NONE, MENU_ADD_BOOKMARK, Menu.NONE, R.string.reader_add_bookmark)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.add(Menu.NONE, MENU_QUOTES, Menu.NONE, R.string.reader_quotes)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.add(Menu.NONE, MENU_ADD_QUOTE, Menu.NONE, R.string.reader_add_quote)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.add(Menu.NONE, MENU_FULLSCREEN, Menu.NONE, R.string.reader_fullscreen)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.add(Menu.NONE, MENU_SHARE, Menu.NONE, R.string.share)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.add(Menu.NONE, MENU_OPEN_WITH, Menu.NONE, R.string.open_with)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.add(Menu.NONE, MENU_ABOUT, Menu.NONE, R.string.reader_about_book)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.add(Menu.NONE, MENU_QUOTE_SELECTION, Menu.NONE, R.string.reader_add_quote)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER);
    }

    private void cycleTheme() {
        ReaderSettings.ThemeMode[] modes = ReaderSettings.ThemeMode.values();
        int next = (settings.themeMode().ordinal() + 1) % modes.length;
        settings.setThemeMode(modes[next]);
        applyTheme(true);
        int[] labels = {R.string.reader_theme_system, R.string.reader_theme_day,
                R.string.reader_theme_night, R.string.reader_theme_sepia,
                R.string.reader_theme_console};
        feedback(getString(labels[next]));
    }

    private View buildBottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(8);
        bar.setPadding(pad, dp(4), pad, dp(4));

        prevButton = UiButtons.createIcon(this, R.drawable.chevron_left_24px,
                getString(R.string.epub_previous));
        prevButton.setOnClickListener(v -> goRelative(-1));
        bar.addView(prevButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        unitLabel = new TextView(this);
        unitLabel.setGravity(Gravity.CENTER);
        unitLabel.setTextSize(13f);
        AppFont.applyTo(unitLabel);
        percentLabel = new TextView(this);
        percentLabel.setGravity(Gravity.CENTER);
        percentLabel.setTextSize(11f);
        AppFont.applyTo(percentLabel);
        progressSeek = new SeekBar(this);
        progressSeek.setMax(1000);
        progressSeek.setMinimumHeight(dp(48));
        progressSeek.setContentDescription(getString(R.string.reader_progress_percent, 0));
        progressSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar seekBar) { scrubbing = true; }
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) updateLabelsForPermille(progress);
            }
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                scrubbing = false;
                if (engine != null) seekToPermille(seekBar.getProgress());
            }
        });
        center.addView(unitLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        center.addView(progressSeek, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        center.addView(percentLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        bar.addView(center, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        nextButton = UiButtons.createIcon(this, R.drawable.chevron_right_24px,
                getString(R.string.epub_next));
        nextButton.setOnClickListener(v -> goRelative(1));
        bar.addView(nextButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return bar;
    }

    // ---------- Opening ----------

    private void openBook() {
        long generation = ++openGeneration;
        ++loadGeneration;
        ReaderEngine previous = engine;
        engine = null;
        if (previous != null) AppExecutors.io().execute(previous::close);
        loadingBar.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            ReaderEngine opened;
            try {
                opened = openEngineOnIo();
            } catch (Exception | LinkageError e) {
                AppExecutors.mainHandler().post(() -> {
                    if (!isCurrentOpen(generation)) return;
                    loadingBar.setVisibility(View.GONE);
                    feedback(getString(R.string.reader_open_failed));
                    finish();
                });
                return;
            }
            AppExecutors.mainHandler().post(() -> {
                if (!isCurrentOpen(generation)) {
                    AppExecutors.io().execute(opened::close);
                    return;
                }
                onEngineOpened(opened, generation);
            });
        });
    }

    private ReaderEngine openEngineOnIo() throws Exception {
        File cache = new File(getCacheDir(), "reader");
        switch (format) {
            case EPUB:
                return EpubEngine.open(bookFile, new File(cache, "epub"));
            case PDF:
                return PdfPageEngine.open(bookFile);
            case CBZ:
            case CBR:
                return ImagePageEngine.open(bookFile, cache);
            case XLSX:
            case PPTX:
                return OfficeDocEngine.open(bookFile, cache);
            case DJVU:
                return DjvuEngine.open(this, bookFile);
            default:
                return TextBookEngine.open(bookFile, cache);
        }
    }

    private void onEngineOpened(ReaderEngine opened, long generation) {
        engine = opened;
        loadingBar.setVisibility(View.GONE);
        toolbar.setTitle(opened.title());
        toolbar.setSubtitle(displayName);
        bookState = store.load(bookFile);
        if (opened.unitCount() > 0) {
            int restored = currentUnit > 0 || currentFraction > 0f ? currentUnit : bookState.unit;
            if (restored == 0 && bookState.unit == 0 && opened.format() == ReaderFormat.EPUB) {
                // Legacy chapter-only progress from EpubReaderActivity.
                SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
                restored = prefs.getInt("epub_progress_" + bookFile.getAbsolutePath(), 0);
                currentFraction = 0f;
            } else if (currentUnit == 0 && currentFraction == 0f) {
                currentFraction = bookState.fraction;
            }
            currentUnit = ReaderSettings.clamp(restored, 0, opened.unitCount() - 1);
        }
        if (opened instanceof PdfPageEngine) {
            ((PdfPageEngine) opened).setQuoteRects(collectQuoteRects());
        }
        buildEngineContent(opened);
        updateProgressUi();
        maybeLoadPdfTextsAsync(opened);
    }

    private void buildEngineContent(ReaderEngine opened) {
        contentContainer.removeAllViews();
        generatedBookClient = null;
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        if (usesPageImages(opened)) {
            buildFixedContent(opened);
        } else {
            buildReflowableContent(opened);
            loadChapter(currentUnit, null, currentFraction);
        }
        applyPalette(themePalette());
    }

    /** Office engines open as reflowable HTML; the user can switch to page images. */
    private boolean usesPageImages(ReaderEngine opened) {
        if (opened instanceof OfficeDocEngine) return officeImageMode;
        return opened.isFixedPage();
    }

    private void toggleOfficeViewMode() {
        if (!(engine instanceof OfficeDocEngine)) return;
        officeImageMode = !officeImageMode;
        buildEngineContent(engine);
        feedback(getString(officeImageMode
                ? R.string.reader_office_mode_image : R.string.reader_office_mode_html));
    }

    /** Renders one office page image for export; null when unavailable. */
    private Bitmap renderOfficeImage(int page) {
        ReaderEngine session = engine;
        if (!(session instanceof OfficeDocEngine)) return null;
        try {
            int width = getResources().getDisplayMetrics().widthPixels;
            return ((OfficeDocEngine) session).renderPageImage(page, width);
        } catch (Exception e) {
            return null;
        }
    }

    /** Exports the current office page as a PNG through the share sheet. */
    private void exportOfficePageImage() {
        if (!(engine instanceof OfficeDocEngine)) return;
        feedback(getString(R.string.reader_office_export_running));
        AppExecutors.io().execute(() -> {
            Bitmap bitmap = renderOfficeImage(currentUnit);
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (bitmap == null) {
                    feedback(getString(R.string.reader_office_export_failed));
                    return;
                }
                shareBitmap(bitmap);
            });
        });
    }

    /** Writes the bitmap to a cache file and opens the share chooser. */
    private void shareBitmap(Bitmap bitmap) {
        try {
            File out = new File(getCacheDir(), "office-export-"
                    + System.nanoTime() + ".png");
            try (java.io.FileOutputStream fout = new java.io.FileOutputStream(out)) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fout);
            }
            bitmap.recycle();
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", out);
            Intent intent = new Intent(Intent.ACTION_SEND)
                    .setType("image/png")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri(uri.toString(), uri));
            startActivity(Intent.createChooser(intent, getString(R.string.share)));
        } catch (Exception e) {
            feedback(getString(R.string.reader_office_export_failed));
        }
    }

    private void buildReflowableContent(ReaderEngine opened) {
        webView = new WebView(this);
        configureWebView(webView);
        if (opened instanceof EpubEngine) {
            generatedBookClient = null;
            EpubEngine epub = (EpubEngine) opened;
            webView.setWebViewClient(new EpubWebViewClient(epub::book,
                    (index, fragment) -> goToUnit(index, 0f, fragment)));
        } else if (opened instanceof TextBookEngine) {
            TextBookEngine text = (TextBookEngine) opened;
            generatedBookClient = new GeneratedBookClient(text.sessionDir(),
                    index -> goToUnit(index, 0f, null));
            generatedBookClient.setStyle(settings.readingStyle(themePalette()));
            webView.setWebViewClient(generatedBookClient);
        }
        webView.setOnScrollChangeListener((v, scrollX, scrollY, oldX, oldY) -> {
            currentFraction = webFraction();
            updateProgressUi();
        });
        contentContainer.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        webView.setBackgroundColor(themePalette().background);
    }

    private int textIndexOf(File file, TextBookEngine text) {
        for (int i = 0; i < text.unitCount(); i++) {
            if (text.chapterFile(i).equals(file)) return i;
        }
        return -1;
    }

    private void buildFixedContent(ReaderEngine opened) {
        viewPager = new ViewPager2(this);
        viewPager.setId(View.generateViewId());
        pagerAdapter = new PageAdapter(true);
        viewPager.setAdapter(pagerAdapter);
        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override public void onPageSelected(int position) {
                currentUnit = position;
                currentFraction = 0f;
                updateProgressUi();
                savePosition();
            }
        });

        pageList = new RecyclerView(this);
        pageList.setId(View.generateViewId());
        listManager = new LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false);
        pageList.setLayoutManager(listManager);
        listAdapter = new PageAdapter(false);
        pageList.setAdapter(listAdapter);
        pageList.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                int first = listManager.findFirstVisibleItemPosition();
                if (first >= 0) currentUnit = first;
                updateProgressUi();
            }
        });

        contentContainer.addView(viewPager, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        contentContainer.addView(pageList, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        applyPageModeVisibility();
        if (settings.pageMode() == ReaderSettings.PageMode.PAGED) {
            viewPager.setCurrentItem(currentUnit, false);
        } else {
            listManager.scrollToPosition(currentUnit);
        }
    }

    private void applyPageModeVisibility() {
        if (viewPager == null || pageList == null) return;
        boolean paged = settings.pageMode() == ReaderSettings.PageMode.PAGED;
        viewPager.setVisibility(paged ? View.VISIBLE : View.GONE);
        pageList.setVisibility(paged ? View.GONE : View.VISIBLE);
    }

    private void addQuoteItem(ActionMode mode, Menu menu) {
        if (menu.findItem(MENU_ID_SELECTION_QUOTE) != null) return;
        MenuItem item = menu.add(Menu.NONE, MENU_ID_SELECTION_QUOTE, Menu.NONE,
                R.string.reader_add_quote);
        item.setIcon(android.R.drawable.ic_menu_edit);
        item.setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_ALWAYS);
        item.setContentDescription(getString(R.string.reader_add_quote));
        item.setOnMenuItemClickListener(menuItem -> {
            captureSelectionThenQuote(mode);
            return true;
        });
    }

    /**
     * The WebView selection ActionMode is created through the window
     * callback; wrapping it lets us add our item during creation, before
     * the floating toolbar is presented (adding it later, from
     * onActionModeStarted, does not reach the presented menu).
     */
    private void installSelectionMenuHook() {
        Window.Callback original = getWindow().getCallback();
        if (original instanceof SelectionMenuCallback) return;
        getWindow().setCallback(new SelectionMenuCallback(original));
    }

    private final class SelectionMenuCallback implements Window.Callback {
        private final Window.Callback delegate;

        SelectionMenuCallback(Window.Callback delegate) {
            this.delegate = delegate;
        }

        @Override
        public ActionMode onWindowStartingActionMode(ActionMode.Callback callback) {
            return delegate.onWindowStartingActionMode(wrapSelectionCallback(callback));
        }

        @Override
        public ActionMode onWindowStartingActionMode(ActionMode.Callback callback, int type) {
            return delegate.onWindowStartingActionMode(wrapSelectionCallback(callback), type);
        }

        private ActionMode.Callback wrapSelectionCallback(ActionMode.Callback callback) {
            return new ActionMode.Callback2() {
                @Override
                public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                    boolean created = callback.onCreateActionMode(mode, menu);
                    selectionActive = true;
                    addQuoteItem(mode, menu);
                    return created;
                }

                @Override
                public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                    addQuoteItem(mode, menu);
                    return callback.onPrepareActionMode(mode, menu);
                }

                @Override
                public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                    return callback.onActionItemClicked(mode, item);
                }

                @Override
                public void onDestroyActionMode(ActionMode mode) {
                    selectionActive = false;
                    callback.onDestroyActionMode(mode);
                }

                @Override
                public void onGetContentRect(ActionMode mode, View view, Rect outRect) {
                    if (callback instanceof ActionMode.Callback2) {
                        ((ActionMode.Callback2) callback).onGetContentRect(mode, view, outRect);
                    }
                }
            };
        }

        @Override
        public void onActionModeStarted(ActionMode mode) {
            delegate.onActionModeStarted(mode);
        }

        @Override
        public void onActionModeFinished(ActionMode mode) {
            delegate.onActionModeFinished(mode);
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            return delegate.dispatchKeyEvent(event);
        }

        @Override
        public boolean dispatchKeyShortcutEvent(KeyEvent event) {
            return delegate.dispatchKeyShortcutEvent(event);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            return delegate.dispatchTouchEvent(event);
        }

        @Override
        public boolean dispatchTrackballEvent(MotionEvent event) {
            return delegate.dispatchTrackballEvent(event);
        }

        @Override
        public boolean dispatchGenericMotionEvent(MotionEvent event) {
            return delegate.dispatchGenericMotionEvent(event);
        }

        @Override
        public boolean dispatchPopulateAccessibilityEvent(android.view.accessibility.AccessibilityEvent event) {
            return delegate.dispatchPopulateAccessibilityEvent(event);
        }

        @Override
        public View onCreatePanelView(int featureId) {
            return delegate.onCreatePanelView(featureId);
        }

        @Override
        public boolean onCreatePanelMenu(int featureId, Menu menu) {
            return delegate.onCreatePanelMenu(featureId, menu);
        }

        @Override
        public boolean onPreparePanel(int featureId, View view, Menu menu) {
            return delegate.onPreparePanel(featureId, view, menu);
        }

        @Override
        public boolean onMenuOpened(int featureId, Menu menu) {
            return delegate.onMenuOpened(featureId, menu);
        }

        @Override
        public boolean onMenuItemSelected(int featureId, MenuItem item) {
            return delegate.onMenuItemSelected(featureId, item);
        }

        @Override
        public void onWindowAttributesChanged(WindowManager.LayoutParams attrs) {
            delegate.onWindowAttributesChanged(attrs);
        }

        @Override
        public void onContentChanged() {
            delegate.onContentChanged();
        }

        @Override
        public void onWindowFocusChanged(boolean hasWindowFocus) {
            delegate.onWindowFocusChanged(hasWindowFocus);
        }

        @Override
        public void onAttachedToWindow() {
            delegate.onAttachedToWindow();
        }

        @Override
        public void onDetachedFromWindow() {
            delegate.onDetachedFromWindow();
        }

        @Override
        public void onPanelClosed(int featureId, Menu menu) {
            delegate.onPanelClosed(featureId, menu);
        }

        @Override
        public boolean onSearchRequested() {
            return delegate.onSearchRequested();
        }

        @Override
        public boolean onSearchRequested(android.view.SearchEvent searchEvent) {
            return delegate.onSearchRequested(searchEvent);
        }
    }

    /**
     * Adds an "Add quote" item to the selection ActionMode, started by the
     * WebView when the user selects text. Page JavaScript stays disabled;
     * the selection text is read back through evaluateJavascript with a
     * copy-to-clipboard fallback (see captureSelectionThenQuote).
     */
    @Override
    public void onActionModeStarted(ActionMode mode) {
        super.onActionModeStarted(mode);
        selectionActive = true;
        addQuoteItem(mode, mode.getMenu());
        mode.invalidate();
    }

    @Override
    public void onActionModeFinished(ActionMode mode) {
        selectionActive = false;
        super.onActionModeFinished(mode);
    }

    private void captureSelectionThenQuote(ActionMode mode) {
        if (webView == null) {
            if (mode != null) mode.finish();
            return;
        }
        java.util.concurrent.atomic.AtomicBoolean responded =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        boolean evaluated = false;
        try {
            webView.evaluateJavascript("window.getSelection().toString()", value -> {
                responded.set(true);
                String text = decodeJsString(value);
                if (!text.isEmpty()) {
                    if (mode != null) mode.finish();
                    showAddQuoteDialog(text);
                } else if (mode != null) {
                    copySelectionViaMenu(mode);
                } else {
                    showAddQuoteDialog(currentExcerpt());
                }
            });
            evaluated = true;
        } catch (Exception ignored) {
            evaluated = false;
        }
        if (!evaluated) {
            if (mode != null) {
                copySelectionViaMenu(mode);
            } else {
                showAddQuoteDialog(currentExcerpt());
            }
            return;
        }
        // With page JavaScript disabled the evaluation callback may never
        // fire; fall back to the clipboard path instead of hanging.
        handler.postDelayed(() -> {
            if (responded.get() || destroyed) return;
            if (mode != null) {
                copySelectionViaMenu(mode);
            } else {
                showAddQuoteDialog(currentExcerpt());
            }
        }, 300);
    }

    private void copySelectionViaMenu(ActionMode mode) {
        String before = clipboardSelectionText();
        try {
            mode.getMenu().performIdentifierAction(android.R.id.copy, 0);
        } catch (Exception ignored) {
        }
        pollClipboardForCopy(mode, before, SystemClock.uptimeMillis() + 3000);
    }

    private void pollClipboardForCopy(ActionMode mode, String before, long deadlineMs) {
        String text = clipboardSelectionText();
        boolean changed = !text.equals(before);
        if (!changed && SystemClock.uptimeMillis() < deadlineMs && !destroyed) {
            handler.postDelayed(() -> pollClipboardForCopy(mode, before, deadlineMs), 60);
            return;
        }
        mode.finish();
        showAddQuoteDialog(text.isEmpty() ? currentExcerpt() : text);
    }

    private String clipboardSelectionText() {
        try {
            ClipboardManager manager = getSystemService(ClipboardManager.class);
            if (manager == null || !manager.hasPrimaryClip()) return "";
            ClipData clip = manager.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return "";
            CharSequence text = clip.getItemAt(0).coerceToText(this);
            return text == null ? "" : text.toString().trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static String decodeJsString(String value) {
        if (value == null || value.isEmpty() || "null".equals(value)) return "";
        try {
            return new org.json.JSONArray("[" + value + "]").optString(0, "");
        } catch (Exception e) {
            String trimmed = value.trim();
            if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
                return trimmed.substring(1, trimmed.length() - 1);
            }
            return "";
        }
    }

    private void configureWebView(WebView view) {
        WebSettings config = view.getSettings();
        config.setJavaScriptEnabled(false);
        config.setAllowContentAccess(false);
        config.setAllowFileAccess(false);
        config.setAllowFileAccessFromFileURLs(false);
        config.setAllowUniversalAccessFromFileURLs(false);
        config.setBlockNetworkLoads(true);
        config.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        config.setDomStorageEnabled(false);
        config.setDatabaseEnabled(false);
        config.setMediaPlaybackRequiresUserGesture(true);
        config.setSaveFormData(false);
        config.setGeolocationEnabled(false);
        config.setBuiltInZoomControls(false);
        config.setDisplayZoomControls(false);
        config.setSupportZoom(false);
        config.setCacheMode(WebSettings.LOAD_NO_CACHE);
        config.setTextZoom(100);
    }

    /** Serves generated TextBookEngine chapters from the private session dir only. */
    private final class GeneratedBookClient extends WebViewClient {
        private final File root;
        private final String rootPrefix;
        private final String urlPrefix;
        private final java.util.function.IntConsumer navigation;
        private volatile String style = "";

        GeneratedBookClient(File rootDir, java.util.function.IntConsumer navigation) {
            File canonical;
            try {
                canonical = rootDir.getCanonicalFile();
            } catch (java.io.IOException ignored) {
                canonical = rootDir;
            }
            this.root = canonical;
            this.rootPrefix = this.root.getPath() + File.separator;
            this.urlPrefix = "/" + this.root.getName() + "/";
            this.navigation = navigation;
        }

        void setStyle(String css) {
            this.style = css == null ? "" : css;
        }

        String urlFor(File file) throws java.io.IOException, java.net.URISyntaxException {
            String path = file.getCanonicalPath();
            if (!path.startsWith(rootPrefix) || !file.isFile()) throw new java.io.IOException("outside session");
            return new java.net.URI("https", "reader.invalid",
                    urlPrefix + path.substring(rootPrefix.length()).replace(File.separatorChar, '/'),
                    null, null).toASCIIString();
        }

        private File resolve(String url) {
            try {
                java.net.URI uri = new java.net.URI(url);
                if (!"https".equalsIgnoreCase(uri.getScheme()) || !"reader.invalid".equals(uri.getRawAuthority())
                        || uri.getPath() == null || !uri.getPath().startsWith(urlPrefix)) return null;
                File file = new File(root, uri.getPath().substring(urlPrefix.length())
                        .replace('/', File.separatorChar)).getCanonicalFile();
                return file.getPath().startsWith(rootPrefix) && file.isFile() ? file : null;
            } catch (Exception e) {
                return null;
            }
        }

        @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return navigate(url);
        }

        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return request.isForMainFrame() && "GET".equals(request.getMethod())
                    ? navigate(request.getUrl().toString()) : true;
        }

        private boolean navigate(String url) {
            File target = resolve(url);
            ReaderEngine current = engine;
            if (target != null && current instanceof TextBookEngine) {
                int index = textIndexOf(target, (TextBookEngine) current);
                if (index >= 0) navigation.accept(index);
            }
            return true;
        }

        @Override public WebResourceResponse shouldInterceptRequest(WebView view, String url) {
            return serve(url);
        }

        @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            return "GET".equals(request.getMethod()) ? serve(request.getUrl().toString()) : blocked();
        }

        private WebResourceResponse serve(String url) {
            File file = resolve(url);
            if (file == null) return blocked();
            try {
                String html = ReaderStore.readTextFile(file, 16L * 1024 * 1024);
                String styled = html.replace("<!--READER_STYLE-->", style);
                return new WebResourceResponse("text/html", "UTF-8", 200, "OK",
                        Collections.singletonMap("Content-Security-Policy",
                                "default-src 'none'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; "
                                        + "font-src 'self'; media-src 'self'; script-src 'none'; "
                                        + "connect-src 'none'; frame-src 'none'; object-src 'none'; "
                                        + "base-uri 'none'; form-action 'none'"),
                        new ByteArrayInputStream(styled.getBytes(StandardCharsets.UTF_8)));
            } catch (Exception e) {
                return blocked();
            }
        }

        private WebResourceResponse blocked() {
            return new WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden",
                    Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
        }
    }

    // ---------- Navigation ----------

    private void loadChapter(int unit, String fragment, float fraction) {
        ReaderEngine session = engine;
        if (destroyed || session == null || unit < 0 || unit >= session.unitCount()) return;
        long generation = ++loadGeneration;
        currentUnit = unit;
        currentFraction = fraction;
        stopTtsIfPlaying();
        String style = settings.readingStyle(themePalette());
        GeneratedBookClient textClient = generatedBookClient;
        if (textClient != null) textClient.setStyle(style);
        AppExecutors.io().execute(() -> {
            String url;
            try {
                File display;
                if (session instanceof EpubEngine) {
                    display = wrapQuotesInChapter(
                            ((EpubEngine) session).prepareChapter(unit, style), unit);
                    url = ((EpubEngine) session).resourceUrl(display);
                } else {
                    if (textClient == null) throw new java.io.IOException("webview unavailable");
                    display = wrapQuotesInChapter(session.chapterFile(unit), unit);
                    url = textClient.urlFor(display);
                }
            } catch (Exception e) {
                AppExecutors.mainHandler().post(() -> {
                    if (isCurrentLoad(session, generation)) feedback(getString(R.string.cannot_open_item));
                });
                return;
            }
            AppExecutors.mainHandler().post(() -> {
                if (!isCurrentLoad(session, generation) || webView == null) return;
                Uri.Builder uri = Uri.parse(url).buildUpon();
                if (!(session instanceof EpubEngine)) {
                    uri.appendQueryParameter("v", Integer.toHexString(style.hashCode()));
                }
                if (fragment != null) uri.fragment(fragment);
                webView.loadUrl(uri.build().toString());
                webView.setBackgroundColor(themePalette().background);
                if (fraction > 0f) restoreScrollWhenReady(session, generation, fraction, 0);
                updateProgressUi();
                savePosition();
            });
        });
    }

    /**
     * Returns a copy of the chapter HTML with this unit's quote texts wrapped
     * in mark elements (styled by the reading stylesheet), or the source
     * file unchanged when the chapter has no quotes. The copy is
     * content-addressed by its own hash, so style changes never go stale.
     */
    private File wrapQuotesInChapter(File source, int unit) throws Exception {
        if (source == null || bookState == null) return source;
        List<ReaderStore.Quote> quotes = new ArrayList<>();
        for (ReaderStore.Quote quote : bookState.quotes) {
            if (quote.unit == unit && quote.text != null && !quote.text.isEmpty()) {
                quotes.add(quote);
            }
        }
        if (quotes.isEmpty()) return source;
        String html = ReaderStore.readTextFile(source, 16L * 1024 * 1024);
        String wrapped = wrapQuoteTexts(html, quotes);
        if (wrapped.equals(html)) return source;
        File dir = source.getParentFile();
        if (dir == null) return source;
        File out = new File(dir, "chapter-" + unit + "-q"
                + Integer.toHexString(wrapped.hashCode()) + ".html");
        if (!out.isFile()) {
            File tmp = new File(out.getAbsolutePath() + ".part");
            try (java.io.OutputStreamWriter writer = new java.io.OutputStreamWriter(
                    new java.io.FileOutputStream(tmp), StandardCharsets.UTF_8)) {
                writer.write(wrapped);
            }
            if (!tmp.renameTo(out)) {
                tmp.delete();
                return source;
            }
        }
        return out;
    }

    static String wrapQuoteTexts(String html, List<ReaderStore.Quote> quotes) {
        List<ReaderStore.Quote> sorted = new ArrayList<>(quotes);
        sorted.sort((a, b) -> Integer.compare(b.text.length(), a.text.length()));
        String result = html;
        String open = "<mark class=\"reader-quote\">";
        for (ReaderStore.Quote quote : sorted) {
            String[] variants = {quote.text, ReaderEngine.escapeHtml(quote.text)};
            for (String variant : variants) {
                if (variant.isEmpty()) continue;
                int from = 0;
                int wrappedCount = 0;
                while (wrappedCount < 10) {
                    int at = result.indexOf(variant, from);
                    if (at < 0) break;
                    if (insideMark(result, at)) {
                        from = at + variant.length();
                        continue;
                    }
                    result = result.substring(0, at) + open + variant + "</mark>"
                            + result.substring(at + variant.length());
                    from = at + open.length() + variant.length() + "</mark>".length();
                    wrappedCount++;
                }
                if (wrappedCount > 0) break;
            }
        }
        return result;
    }

    private static boolean insideMark(String html, int at) {
        int open = html.lastIndexOf("<mark", at);
        if (open < 0) return false;
        int close = html.lastIndexOf("</mark>", at);
        return open > close;
    }

    private void restoreScrollWhenReady(ReaderEngine session, long generation, float fraction, int attempt) {
        if (!isCurrentLoad(session, generation) || webView == null) return;
        int maxScroll = Math.max(0, webView.getContentHeight() - webView.getHeight());
        int targetY = Math.round(maxScroll * fraction);
        webView.scrollTo(0, Math.min(targetY, maxScroll));
        if (Math.abs(webView.getScrollY() - targetY) > 4 && attempt < 50) {
            webView.postDelayed(() -> restoreScrollWhenReady(session, generation, fraction, attempt + 1), 100);
        }
    }

    private float webFraction() {
        if (webView == null || webView.getHeight() <= 0) return currentFraction;
        int maxScroll = Math.max(1, webView.getContentHeight() - webView.getHeight());
        return ReaderSettings.clamp(Math.round(webView.getScrollY() * 1000f / maxScroll), 0, 1000) / 1000f;
    }

    private boolean isCurrentLoad(ReaderEngine session, long generation) {
        return !destroyed && AppExecutors.isActivityAlive(this) && engine == session
                && loadGeneration == generation;
    }

    private boolean isCurrentOpen(long generation) {
        return !destroyed && generation == openGeneration && AppExecutors.isActivityAlive(this);
    }

    private void goToUnit(int unit, float fraction, String fragment) {
        ReaderEngine session = engine;
        if (session == null || unit < 0 || unit >= session.unitCount()) return;
        if (session.isFixedPage()) {
            currentUnit = unit;
            currentFraction = fraction;
            if (settings.pageMode() == ReaderSettings.PageMode.PAGED && viewPager != null) {
                viewPager.setCurrentItem(unit, true);
            } else if (pageList != null) {
                listManager.scrollToPosition(unit);
            }
            updateProgressUi();
            savePosition();
        } else {
            loadChapter(unit, fragment, fraction);
        }
    }

    private void goRelative(int delta) {
        ReaderEngine session = engine;
        if (session == null) return;
        int target = ReaderSettings.clamp(currentUnit + delta, 0, session.unitCount() - 1);
        goToUnit(target, delta > 0 ? 0f : 0f, null);
    }

    private void seekToPermille(int permille) {
        ReaderEngine session = engine;
        if (session == null || session.unitCount() == 0) return;
        if (session.isFixedPage()) {
            int unit = ReaderSettings.clamp(permille * session.unitCount() / 1000, 0, session.unitCount() - 1);
            goToUnit(unit, 0f, null);
        } else {
            int unit = ReaderSettings.clamp(permille * session.unitCount() / 1000, 0, session.unitCount() - 1);
            float inUnit = session.unitCount() == 0 ? 0f
                    : (permille / 1000f * session.unitCount()) - unit;
            loadChapter(unit, null, ReaderSettings.clamp(Math.round(inUnit * 1000), 0, 1000) / 1000f);
        }
    }

    private int progressPermille() {
        ReaderEngine session = engine;
        if (session == null || session.unitCount() == 0) return 0;
        if (session.isFixedPage()) {
            return (int) ((currentUnit + 1) * 1000L / session.unitCount());
        }
        float total = currentUnit + currentFraction;
        return ReaderSettings.clamp(Math.round(total * 1000f / session.unitCount()), 0, 1000);
    }

    private void updateProgressUi() {
        ReaderEngine session = engine;
        if (session == null) return;
        updateLabelsForPermille(progressSeek.getProgress());
        if (!scrubbing) progressSeek.setProgress(progressPermille());
        boolean multi = session.unitCount() > 1;
        prevButton.setEnabled(multi && currentUnit > 0);
        nextButton.setEnabled(multi && currentUnit < session.unitCount() - 1);
        unitLabel.setText(session.isFixedPage()
                ? getString(R.string.reader_page_label, currentUnit + 1, session.unitCount())
                : getString(R.string.reader_chapter_label, currentUnit + 1, session.unitCount()));
        percentLabel.setText(getString(R.string.reader_progress_percent, progressPermille() / 10));
    }

    private void updateLabelsForPermille(int permille) {
        ReaderEngine session = engine;
        if (session == null || session.unitCount() == 0) return;
        int unit = ReaderSettings.clamp(permille * session.unitCount() / 1000, 0, session.unitCount() - 1);
        unitLabel.setText(session.isFixedPage()
                ? getString(R.string.reader_page_label, unit + 1, session.unitCount())
                : getString(R.string.reader_chapter_label, unit + 1, session.unitCount()));
        percentLabel.setText(getString(R.string.reader_progress_percent, permille / 10));
    }

    private void savePosition() {
        ReaderEngine session = engine;
        if (session == null || bookState == null || bookFile == null) return;
        bookState.unit = currentUnit;
        bookState.fraction = session.isFixedPage() ? 0f : currentFraction;
        store.save(bookFile, bookState);
        if (session.format() == ReaderFormat.EPUB) {
            PreferenceManager.getDefaultSharedPreferences(this).edit()
                    .putInt("epub_progress_" + bookFile.getAbsolutePath(), currentUnit).apply();
        }
    }

    // ---------- Fixed-page adapter ----------

    private final class PageAdapter extends RecyclerView.Adapter<PageAdapter.Holder> {
        private final boolean pagerMode;

        PageAdapter(boolean pagerMode) {
            this.pagerMode = pagerMode;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            FrameLayout wrapper = new FrameLayout(parent.getContext());
            PdfZoomImageView image = new PdfZoomImageView(parent.getContext());
            image.setAdjustViewBounds(true);
            wrapper.addView(image, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            PdfHighlightOverlay overlay = new PdfHighlightOverlay(parent.getContext(), image);
            wrapper.addView(overlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            wrapper.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    pagerMode ? ViewGroup.LayoutParams.MATCH_PARENT : dp(800)));
            return new Holder(wrapper, image, overlay);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            bindPage(holder, position, engine, pagerMode);
        }

        @Override public int getItemCount() {
            ReaderEngine session = engine;
            return session == null ? 0 : session.unitCount();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final PdfZoomImageView image;
            final PdfHighlightOverlay overlay;

            Holder(FrameLayout wrapper, PdfZoomImageView imageView, PdfHighlightOverlay overlay) {
                super(wrapper);
                image = imageView;
                this.overlay = overlay;
            }
        }
    }

    private void bindPage(PageAdapter.Holder holder, int position, ReaderEngine session, boolean pagerMode) {
        boolean dark = isDarkPalette(themePalette());
        holder.image.setNightMode(dark);
        holder.image.setContrast(settings.contrast() / 100f);
        holder.image.setFitPage(settings.fitMode() == ReaderSettings.FitMode.PAGE);
        holder.overlay.setBitmapRects(Collections.emptyList());
        holder.image.setScaleChangeListener(scale -> {
            holder.overlay.invalidate();
            if (pagerMode && viewPager != null) {
                viewPager.setUserInputEnabled(scale <= 1.05f);
            }
        });
        if (!pagerMode) {
            // Scroll list: size the item from the page aspect and list width.
            holder.image.post(() -> fitScrollItemHeight(holder, position, session));
        }
        Bitmap cached = bitmapCache.get(position);
        if (cached != null && !cached.isRecycled()) {
            holder.image.setImageBitmap(cached);
            updateOverlay(holder, position, session, cached);
            return;
        }
        holder.image.setImageBitmap(null);
        renderExecutor.execute(() -> {
            Bitmap bitmap;
            try {
                int target = getResources().getDisplayMetrics().widthPixels;
                int targetW = Math.min((int) (target * 1.5f), 2048);
                bitmap = session.renderPage(position, targetW);
            } catch (Exception e) {
                bitmap = null;
            }
            if (bitmap != null && !destroyed) bitmapCache.put(position, bitmap);
            final Bitmap rendered = bitmap;
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (destroyed || engine != session) {
                    if (rendered != null && bitmapCache.get(position) != rendered) rendered.recycle();
                    return;
                }
                if (holder.getBindingAdapterPosition() == position) {
                    holder.image.setImageBitmap(rendered);
                    updateOverlay(holder, position, session, rendered);
                }
            });
        });
    }

    private void fitScrollItemHeight(PageAdapter.Holder holder, int position, ReaderEngine session) {
        if (pageList == null) return;
        int width = pageList.getWidth();
        int[] aspect = session.pageAspect(position);
        if (width <= 0 || aspect == null || aspect[0] <= 0) return;
        int height = Math.max(dp(240), (int) ((long) width * aspect[1] / aspect[0]));
        ViewGroup.LayoutParams params = holder.itemView.getLayoutParams();
        if (params != null && params.height != height) {
            params.height = height;
            holder.itemView.setLayoutParams(params);
        }
    }

    private void updateOverlay(PageAdapter.Holder holder, int position,
                               ReaderEngine session, Bitmap bitmap) {
        List<float[]> points = session == null ? Collections.emptyList() : session.searchQuads(position);
        if (points.isEmpty() || bitmap == null) {
            holder.overlay.setBitmapRects(Collections.emptyList());
            return;
        }
        int[] aspect = session.pageAspect(position);
        if (aspect == null || aspect[0] <= 0 || aspect[1] <= 0) {
            holder.overlay.setBitmapRects(Collections.emptyList());
            return;
        }
        float scaleX = (float) bitmap.getWidth() / aspect[0];
        float scaleY = (float) bitmap.getHeight() / aspect[1];
        List<float[]> rects = new ArrayList<>(points.size());
        for (float[] rect : points) {
            rects.add(new float[]{rect[0] * scaleX, rect[1] * scaleY,
                    rect[2] * scaleX, rect[3] * scaleY});
        }
        holder.overlay.setBitmapRects(rects);
    }

    private void refreshFixedPages() {
        if (pagerAdapter != null) pagerAdapter.notifyDataSetChanged();
        if (listAdapter != null) listAdapter.notifyDataSetChanged();
    }

    // ---------- Chrome, touch, keys ----------

    private void applyChromeVisibility() {
        toolbar.setVisibility(chromeVisible ? View.VISIBLE : View.GONE);
        bottomBar.setVisibility(chromeVisible ? View.VISIBLE : View.GONE);
        loadingBar.setVisibility(engine == null ? View.VISIBLE : View.GONE);
    }

    private void toggleChrome() {
        chromeVisible = !chromeVisible;
        applyChromeVisibility();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = ev.getX();
            downY = ev.getY();
            downTime = ev.getEventTime();
            downPointers = ev.getPointerCount();
            brightnessSwipe = false;
            brightnessSwipeStart = settings.brightness();
        } else if (action == MotionEvent.ACTION_MOVE) {
            downPointers = Math.max(downPointers, ev.getPointerCount());
            if (downPointers <= 1 && engine != null && !selectionActive && !isZoomedFixedPage()) {
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                if (!brightnessSwipe && downX < dp(56) && Math.abs(dy) > dp(28) && Math.abs(dy) > Math.abs(dx)) {
                    brightnessSwipe = true;
                }
                if (brightnessSwipe) {
                    int next = ReaderSettings.clamp(
                            brightnessSwipeStart - Math.round(dy / dp(6)), ReaderSettings.BRIGHTNESS_MIN, 100);
                    if (next != settings.brightness()) {
                        settings.setBrightness(next);
                        applyBrightnessOverlay();
                        applyWindowBrightness();
                    }
                    return true;
                }
            }
        } else if (action == MotionEvent.ACTION_UP) {
            float dx = ev.getX() - downX;
            float dy = ev.getY() - downY;
            long dt = ev.getEventTime() - downTime;
            boolean tap = !brightnessSwipe && downPointers <= 1
                    && Math.abs(dx) < dp(14) && Math.abs(dy) < dp(14) && dt < 400;
            boolean longPress = !brightnessSwipe && downPointers <= 1
                    && Math.abs(dx) < dp(14) && Math.abs(dy) < dp(14) && dt >= 600;
            brightnessSwipe = false;
            if (longPress && engine instanceof PdfPageEngine && !selectionActive
                    && isInContentArea(ev.getY()) && !isZoomedFixedPage()) {
                handlePdfLongPress(ev.getX(), ev.getY());
            } else if (tap && engine != null && !selectionActive && isInContentArea(ev.getY()) && !isZoomedFixedPage()) {
                handleTap(ev.getX(), ev.getY());
            }
        } else if (action == MotionEvent.ACTION_CANCEL) {
            brightnessSwipe = false;
        }
        return super.dispatchTouchEvent(ev);
    }

    private boolean isInContentArea(float y) {
        int top = chromeVisible ? toolbar.getHeight() + loadingBar.getHeight() : 0;
        int bottom = rootView.getHeight() - (chromeVisible ? bottomBar.getHeight() : 0);
        return y >= top && y <= bottom;
    }

    private boolean isZoomedFixedPage() {
        ReaderEngine session = engine;
        if (session == null || !session.isFixedPage()) return false;
        if (settings.pageMode() == ReaderSettings.PageMode.PAGED && viewPager != null) {
            RecyclerView rv = (RecyclerView) viewPager.getChildAt(0);
            if (rv != null) {
                RecyclerView.ViewHolder holder = rv.findViewHolderForAdapterPosition(viewPager.getCurrentItem());
                if (holder instanceof PageAdapter.Holder) {
                    return ((PageAdapter.Holder) holder).image.getCurrentScale() > 1.05f;
                }
            }
        }
        return false;
    }

    /**
     * PDF word selection: a long-press hit-tests a word via MuPDF char
     * quads, then offers it as a quote whose stored rect re-renders through
     * the highlight overlay. Needs the MuPDF pack (texts gate it in search).
     */
    private void handlePdfLongPress(float windowX, float windowY) {
        PdfPageEngine pdf = (PdfPageEngine) engine;
        if (pdf == null || bookFile == null || !MupdfPack.isInstalled(this)) return;
        PageAdapter.Holder holder = findPageHolderAt(windowX, windowY);
        if (holder == null || holder.image.getDrawable() == null) return;
        int position = holder.getBindingAdapterPosition();
        if (position < 0) return;
        int[] aspect = pdf.pageAspect(position);
        if (aspect == null) return;
        float[] pagePoint = viewPointToPagePoints(holder, windowX, windowY, aspect);
        if (pagePoint == null) return;
        AppExecutors.io().execute(() -> {
            MupdfPack.WordHit hit;
            try {
                hit = MupdfPack.wordAtPoint(this, bookFile, position, pagePoint[0], pagePoint[1]);
            } catch (Exception e) {
                hit = null;
            }
            MupdfPack.WordHit result = hit;
            AppExecutors.mainHandler().post(() -> {
                if (destroyed || engine != pdf || result == null || result.text.isEmpty()) return;
                showAddQuoteDialog(result.text, result.rect, position);
            });
        });
    }

    private PageAdapter.Holder findPageHolderAt(float windowX, float windowY) {
        if (settings.pageMode() == ReaderSettings.PageMode.PAGED && viewPager != null) {
            RecyclerView rv = (RecyclerView) viewPager.getChildAt(0);
            if (rv == null) return null;
            RecyclerView.ViewHolder vh = rv.findViewHolderForAdapterPosition(
                    viewPager.getCurrentItem());
            return vh instanceof PageAdapter.Holder ? (PageAdapter.Holder) vh : null;
        }
        if (pageList == null) return null;
        int[] listLoc = new int[2];
        pageList.getLocationOnScreen(listLoc);
        int[] decorLoc = new int[2];
        rootView.getLocationOnScreen(decorLoc);
        float localX = windowX + decorLoc[0] - listLoc[0];
        float localY = windowY + decorLoc[1] - listLoc[1];
        View child = pageList.findChildViewUnder(localX, localY);
        if (child == null) return null;
        RecyclerView.ViewHolder vh = pageList.getChildViewHolder(child);
        return vh instanceof PageAdapter.Holder ? (PageAdapter.Holder) vh : null;
    }

    private float[] viewPointToPagePoints(PageAdapter.Holder holder, float windowX,
                                          float windowY, int[] aspect) {
        int[] decorLoc = new int[2];
        rootView.getLocationOnScreen(decorLoc);
        int[] imageLoc = new int[2];
        holder.image.getLocationOnScreen(imageLoc);
        float[] points = {windowX + decorLoc[0] - imageLoc[0],
                windowY + decorLoc[1] - imageLoc[1]};
        android.graphics.Matrix inverse = new android.graphics.Matrix();
        if (!holder.image.getImageMatrix().invert(inverse)) return null;
        inverse.mapPoints(points);
        android.graphics.drawable.Drawable drawable = holder.image.getDrawable();
        if (drawable == null || drawable.getIntrinsicWidth() <= 0
                || drawable.getIntrinsicHeight() <= 0) {
            return null;
        }
        float scaleX = (float) aspect[0] / drawable.getIntrinsicWidth();
        float scaleY = (float) aspect[1] / drawable.getIntrinsicHeight();
        return new float[]{points[0] * scaleX, points[1] * scaleY};
    }

    private Map<Integer, List<float[]>> collectQuoteRects() {
        Map<Integer, List<float[]>> rects = new HashMap<>();
        if (bookState != null) {
            for (ReaderStore.Quote quote : bookState.quotes) {
                if (quote.hasRect()) {
                    rects.computeIfAbsent(quote.unit, key -> new ArrayList<>())
                            .add(quote.rect());
                }
            }
        }
        return rects;
    }

    private void handleTap(float x, float y) {
        ReaderEngine session = engine;
        if (session == null) return;
        float width = Math.max(1, rootView.getWidth());
        float left = width * 0.22f;
        float right = width * 0.78f;
        if (!settings.tapZones()) {
            toggleChrome();
            return;
        }
        if (x < left) {
            pageByTap(-1);
        } else if (x > right) {
            pageByTap(1);
        } else {
            toggleChrome();
        }
    }

    private void pageByTap(int direction) {
        ReaderEngine session = engine;
        if (session == null) return;
        if (session.isFixedPage()) {
            if (settings.pageMode() == ReaderSettings.PageMode.PAGED) {
                goRelative(direction);
            } else if (pageList != null) {
                pageList.smoothScrollBy(0, direction * Math.max(1, pageList.getHeight() - dp(48)));
            }
            return;
        }
        if (webView == null) return;
        int maxScroll = Math.max(0, webView.getContentHeight() - webView.getHeight());
        int step = Math.max(1, webView.getHeight() - dp(48));
        if (direction > 0) {
            if (webView.getScrollY() < maxScroll) {
                webView.scrollBy(0, Math.min(step, maxScroll - webView.getScrollY()));
            } else {
                goRelative(1);
            }
        } else {
            if (webView.getScrollY() > 0) {
                webView.scrollBy(0, -Math.min(step, webView.getScrollY()));
            } else {
                goRelative(-1);
            }
        }
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (settings != null && settings.volumeKeys() && engine != null
                && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            goRelative(keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ? 1 : -1);
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        if (fullscreen) {
            toggleFullscreen();
            return;
        }
        super.onBackPressed();
    }

    // ---------- Menus / dialogs ----------

    private boolean onToolbarMenu(MenuItem item) {
        int id = item.getItemId();
        if (id == MENU_CONTENTS) { showContents(); return true; }
        if (id == MENU_SEARCH) { showSearchDialog(); return true; }
        if (id == MENU_THEME) { cycleTheme(); return true; }
        if (id == MENU_BOOKMARKS) { showBookmarks(); return true; }
        if (id == MENU_ADD_BOOKMARK) { addBookmark(); return true; }
        if (id == MENU_QUOTES) { showQuotes(); return true; }
        if (id == MENU_ADD_QUOTE) { showAddQuoteDialog(); return true; }
        if (id == MENU_QUOTE_SELECTION) {
            if (webView != null) captureSelectionThenQuote(null);
            else showAddQuoteDialog();
            return true;
        }
        if (id == MENU_TTS) { toggleTts(); return true; }
        if (id == MENU_SETTINGS) { showSettingsDialog(); return true; }
        if (id == MENU_FULLSCREEN) { toggleFullscreen(); return true; }
        if (id == MENU_SHARE) { shareBook(); return true; }
        if (id == MENU_OFFICE_MODE) { toggleOfficeViewMode(); return true; }
        if (id == MENU_OFFICE_EXPORT) { exportOfficePageImage(); return true; }
        if (id == MENU_OPEN_WITH) { openWithExternal(); return true; }
        if (id == MENU_ABOUT) { showAbout(); return true; }
        return false;
    }

    private void showContents() {
        ReaderEngine session = engine;
        if (session == null) return;
        List<ReaderEngine.TocEntry> toc = session.toc();
        if (toc.isEmpty()) {
            feedback(getString(R.string.reader_no_results));
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        LinearLayout box = dialogBox(builder.getContext());
        ListView list = new ListView(botoContext(box));
        String[] labels = new String[toc.size()];
        for (int i = 0; i < toc.size(); i++) labels[i] = toc.get(i).title;
        list.setAdapter(new android.widget.ArrayAdapter<>(botoContext(box),
                android.R.layout.simple_list_item_1, labels));
        list.setOnItemClickListener((parent, view, position, id) -> {
            ReaderEngine.TocEntry entry = toc.get(position);
            goToUnit(entry.unit, entry.fraction, null);
        });
        box.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(420)));
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.reader_contents)
                .setView(box)
                .setPositiveButton(R.string.done, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
    }

    private Context botoContext(View v) {
        return v.getContext();
    }

    private void showSearchDialog() {
        ReaderEngine session = engine;
        if (session == null) return;
        if (session.format() == ReaderFormat.PDF && !((PdfPageEngine) session).hasPageTexts()) {
            if (!MupdfPack.isInstalled(this)) {
                showPdfTextPackConsent(() -> showSearchDialog());
                return;
            }
            feedback(getString(R.string.reader_pack_failed));
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        LinearLayout box = dialogBox(builder.getContext());
        com.google.android.material.textfield.TextInputLayout field = MpFields.outlinedText(
                botoContext(box), getString(R.string.reader_search_hint), "", false);
        box.addView(field);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.reader_search)
                .setView(box)
                .setPositiveButton(R.string.search, (d, which) -> {
                    String query = textOf(field);
                    if (!query.isEmpty()) runSearch(query);
                })
                .setNegativeButton(android.R.string.cancel, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    private void runSearch(String query) {
        ReaderEngine session = engine;
        if (session == null) return;
        loadingBar.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            List<ReaderEngine.SearchHit> hits;
            try {
                hits = session.search(query);
            } catch (Exception e) {
                hits = Collections.emptyList();
            }
            List<ReaderEngine.SearchHit> results = hits;
            AppExecutors.mainHandler().post(() -> {
                if (destroyed || engine != session) return;
                loadingBar.setVisibility(View.GONE);
                if (session instanceof PdfPageEngine && ((PdfPageEngine) session).hasPageTexts()) {
                    loadPdfSearchQuads((PdfPageEngine) session, query);
                }
                showSearchResults(query, results);
            });
        });
    }

    private void showSearchResults(String query, List<ReaderEngine.SearchHit> hits) {
        if (hits.isEmpty()) {
            feedback(getString(R.string.reader_no_results));
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        LinearLayout box = dialogBox(builder.getContext());
        ListView list = new ListView(botoContext(box));
        String[] labels = new String[hits.size()];
        for (int i = 0; i < hits.size(); i++) {
            labels[i] = (hits.get(i).unit + 1) + ": " + hits.get(i).context;
        }
        list.setAdapter(new android.widget.ArrayAdapter<>(botoContext(box),
                android.R.layout.simple_list_item_1, labels));
        list.setOnItemClickListener((parent, view, position, id) -> {
            ReaderEngine.SearchHit hit = hits.get(position);
            goToUnit(hit.unit, hit.fraction, null);
            if (webView != null) highlightInWebView(query);
        });
        box.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(420)));
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.reader_search)
                .setView(box)
                .setPositiveButton(R.string.done, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
    }

    private void loadPdfSearchQuads(PdfPageEngine pdf, String query) {
        if (query == null || query.isEmpty()) return;
        activePdfSearchQuery = query;
        pdf.setSearchQuads(java.util.Collections.emptyMap());
        AppExecutors.io().execute(() -> {
            java.util.Map<Integer, List<float[]>> quads;
            try {
                quads = MupdfPack.extractSearchQuads(this, bookFile, query);
            } catch (Exception | LinkageError e) {
                quads = java.util.Collections.emptyMap();
            }
            java.util.Map<Integer, List<float[]>> results = quads;
            AppExecutors.mainHandler().post(() -> {
                if (destroyed || engine != pdf || !query.equals(activePdfSearchQuery)) return;
                pdf.setSearchQuads(results);
                refreshFixedPages();
            });
        });
    }

    private void highlightInWebView(String query) {
        if (webView == null || query == null || query.isEmpty()) return;
        webView.postDelayed(() -> {
            try {
                java.lang.reflect.Method find = WebView.class.getMethod("findAllAsync", String.class);
                find.invoke(webView, query);
            } catch (Exception ignored) {
            }
        }, 350);
    }

    private void addBookmark() {
        if (engine == null || bookState == null) return;
        String label = (engine.isFixedPage()
                ? getString(R.string.reader_page_label, currentUnit + 1, engine.unitCount())
                : getString(R.string.reader_chapter_label, currentUnit + 1, engine.unitCount()))
                + " · " + displayName;
        bookState.bookmarks.add(new ReaderStore.Bookmark(
                currentUnit, currentFraction, label, System.currentTimeMillis()));
        savePosition();
        feedback(getString(R.string.reader_bookmark_added));
    }

    private void showBookmarks() {
        if (bookState == null) return;
        if (bookState.bookmarks.isEmpty()) {
            feedback(getString(R.string.reader_no_bookmarks));
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        LinearLayout box = dialogBox(builder.getContext());
        for (int i = 0; i < bookState.bookmarks.size(); i++) {
            final int index = i;
            ReaderStore.Bookmark bookmark = bookState.bookmarks.get(i);
            LinearLayout row = new LinearLayout(botoContext(box));
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = new TextView(botoContext(box));
            label.setText(bookmark.label);
            label.setMinHeight(dp(48));
            label.setGravity(Gravity.CENTER_VERTICAL);
            AppFont.applyTo(label);
            label.setOnClickListener(v -> {
                goToUnit(bookmark.unit, bookmark.fraction, null);
            });
            row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button delete = UiButtons.create(botoContext(box), R.string.reader_delete, UiButtons.Variant.TEXT);
            delete.setOnClickListener(v -> {
                bookState.bookmarks.remove(index);
                savePosition();
                showBookmarks();
            });
            row.addView(delete);
            box.addView(row);
        }
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.reader_bookmarks)
                .setView(new ScrollView(botoContext(box)) {{
                    addView(box);
                }})
                .setPositiveButton(R.string.done, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
    }

    private void showAddQuoteDialog() {
        showAddQuoteDialog(currentExcerpt());
    }

    private void showAddQuoteDialog(String selectedText) {
        showAddQuoteDialog(selectedText, null, -1);
    }

    private void showAddQuoteDialog(String selectedText, float[] rect, int unitArg) {
        if (engine == null || bookState == null) return;
        String chosen = selectedText == null ? ""
                : selectedText.replaceAll("\\s+", " ").trim();
        if (chosen.isEmpty()) chosen = currentExcerpt();
        final String excerpt = chosen;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        LinearLayout box = dialogBox(builder.getContext());
        TextView quoteText = new TextView(botoContext(box));
        quoteText.setText(excerpt);
        AppFont.applyTo(quoteText);
        box.addView(quoteText);
        com.google.android.material.textfield.TextInputLayout note = MpFields.outlinedText(
                botoContext(box), getString(R.string.archive_password_note), "", true);
        box.addView(note);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.reader_add_quote)
                .setView(box)
                .setPositiveButton(R.string.save, (d, which) -> {
                    int quoteUnit = unitArg >= 0 ? unitArg : currentUnit;
                    String[] anchor = quoteAnchor(excerpt, quoteUnit);
                    ReaderStore.Quote quote = rect != null
                            ? new ReaderStore.Quote(quoteUnit, excerpt, textOf(note), 0,
                                    System.currentTimeMillis(), anchor[0], anchor[1], rect)
                            : new ReaderStore.Quote(quoteUnit, excerpt, textOf(note), 0,
                                    System.currentTimeMillis(), anchor[0], anchor[1]);
                    bookState.quotes.add(quote);
                    savePosition();
                    feedback(getString(R.string.reader_quote_added));
                    if (engine instanceof PdfPageEngine) {
                        ((PdfPageEngine) engine).setQuoteRects(collectQuoteRects());
                        refreshFixedPages();
                    }
                    reloadChapterKeepingPosition();
                })
                .setNegativeButton(android.R.string.cancel, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    private String[] quoteAnchor(String quoteText) {
        return quoteAnchor(quoteText, currentUnit);
    }

    private String[] quoteAnchor(String quoteText, int unit) {
        ReaderEngine session = engine;
        if (session == null || quoteText == null || quoteText.isEmpty()
                || unit < 0 || unit >= session.unitCount()) {
            return new String[]{"", ""};
        }
        String text = session.unitText(unit);
        if (text == null || text.isEmpty()) return new String[]{"", ""};
        int index = text.indexOf(quoteText);
        if (index < 0) {
            index = text.toLowerCase(java.util.Locale.ROOT)
                    .indexOf(quoteText.toLowerCase(java.util.Locale.ROOT));
        }
        if (index < 0) return new String[]{"", ""};
        String prefix = text.substring(Math.max(0, index - 40), index);
        int end = index + quoteText.length();
        String suffix = text.substring(end, Math.min(text.length(), end + 40));
        return new String[]{prefix, suffix};
    }

    private String currentExcerpt() {
        ReaderEngine session = engine;
        if (session == null) return "";
        String text = session.unitText(currentUnit);
        if (text == null || text.isEmpty()) {
            return session.isFixedPage()
                    ? getString(R.string.reader_page_label, currentUnit + 1, session.unitCount())
                    : "";
        }
        int center = (int) (currentFraction * text.length());
        int start = Math.max(0, center - 120);
        int end = Math.min(text.length(), center + 200);
        return text.substring(start, end).replaceAll("\\s+", " ").trim();
    }

    private void showQuotes() {
        if (bookState == null) return;
        if (bookState.quotes.isEmpty()) {
            feedback(getString(R.string.reader_no_quotes));
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        LinearLayout box = dialogBox(builder.getContext());
        for (int i = 0; i < bookState.quotes.size(); i++) {
            final int index = i;
            ReaderStore.Quote quote = bookState.quotes.get(i);
            LinearLayout row = new LinearLayout(botoContext(box));
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = new TextView(botoContext(box));
            String text = quote.text + (quote.note.isEmpty() ? "" : "\n" + quote.note);
            label.setText(text);
            label.setMinHeight(dp(48));
            label.setGravity(Gravity.CENTER_VERTICAL);
            AppFont.applyTo(label);
            label.setOnClickListener(v -> goToUnit(quote.unit, 0f, null));
            row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button delete = UiButtons.create(botoContext(box), R.string.reader_delete, UiButtons.Variant.TEXT);
            delete.setOnClickListener(v -> {
                bookState.quotes.remove(index);
                savePosition();
                showQuotes();
            });
            row.addView(delete);
            box.addView(row);
        }
        ScrollView scroll = new ScrollView(botoContext(box));
        scroll.addView(box);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.reader_quotes)
                .setView(scroll)
                .setPositiveButton(R.string.done, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
    }

    private void showAbout() {
        ReaderEngine session = engine;
        if (session == null || bookFile == null) return;
        String size = android.text.format.Formatter.formatFileSize(this, bookFile.length());
        String message = session.title() + "\n\n"
                + format.name() + " · " + size + "\n"
                + getString(session.isFixedPage() ? R.string.reader_page_label : R.string.reader_chapter_label,
                        currentUnit + 1, session.unitCount()) + "\n"
                + getString(R.string.reader_progress_percent, progressPermille() / 10);
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.reader_about_book)
                .setMessage(message)
                .setPositiveButton(R.string.done, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
    }

    // ---------- Settings dialog ----------

    private void showSettingsDialog() {
        if (engine == null) return;
        boolean fixed = engine.isFixedPage();
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        LinearLayout box = dialogBox(builder.getContext());
        Context ctx = botoContext(box);

        addRadioRow(box, ctx, R.string.reader_theme, new String[]{
                        getString(R.string.reader_theme_system), getString(R.string.reader_theme_day),
                        getString(R.string.reader_theme_night), getString(R.string.reader_theme_sepia),
                        getString(R.string.reader_theme_console)},
                settings.themeMode().ordinal(), index -> {
                    settings.setThemeMode(ReaderSettings.ThemeMode.values()[index]);
                    applyTheme(true);
                });

        if (!fixed) {
            addRadioRow(box, ctx, R.string.reader_font_family, new String[]{
                            getString(R.string.reader_font_serif), getString(R.string.reader_font_sans),
                            getString(R.string.reader_font_mono), getString(R.string.reader_font_system)},
                    settings.fontFamily().ordinal(), index -> {
                        settings.setFontFamily(ReaderSettings.FontFamily.values()[index]);
                        reloadChapterKeepingPosition();
                    });
            addSliderRow(box, ctx, R.string.reader_font_size, ReaderSettings.FONT_SIZE_MIN,
                    ReaderSettings.FONT_SIZE_MAX, settings.fontSize(), v -> "" + v, value -> {
                        settings.setFontSize(value);
                        reloadChapterKeepingPosition();
                    });
            addSliderRow(box, ctx, R.string.reader_line_spacing, ReaderSettings.LINE_SPACING_MIN_X10,
                    ReaderSettings.LINE_SPACING_MAX_X10, settings.lineSpacingX10(), v -> (v * 10) + "%", value -> {
                        settings.setLineSpacingX10(value);
                        reloadChapterKeepingPosition();
                    });
            addSliderRow(box, ctx, R.string.reader_margins, ReaderSettings.MARGIN_MIN,
                    ReaderSettings.MARGIN_MAX, settings.marginDp(), v -> "" + v, value -> {
                        settings.setMarginDp(value);
                        reloadChapterKeepingPosition();
                    });
            addRadioRow(box, ctx, R.string.reader_alignment, new String[]{
                            getString(R.string.reader_align_start), getString(R.string.reader_align_justify),
                            getString(R.string.reader_align_center)},
                    settings.alignment().ordinal(), index -> {
                        settings.setAlignment(ReaderSettings.Alignment.values()[index]);
                        reloadChapterKeepingPosition();
                    });
            box.addView(switchRow(ctx, R.string.reader_bold_text, settings.boldText(), value -> {
                settings.setBoldText(value);
                reloadChapterKeepingPosition();
            }));
        }

        addSliderRow(box, ctx, R.string.pdf_settings_brightness, ReaderSettings.BRIGHTNESS_MIN, 100,
                settings.brightness(), v -> v + "%", value -> {
                    settings.setBrightness(value);
                    applyBrightnessOverlay();
                    applyWindowBrightness();
                });
        if (fixed) {
            addSliderRow(box, ctx, R.string.pdf_settings_contrast, ReaderSettings.CONTRAST_MIN,
                    ReaderSettings.CONTRAST_MAX, settings.contrast(), v -> v + "%", value -> {
                        settings.setContrast(value);
                        applyContrastToVisible();
                    });
            addRadioRow(box, ctx, R.string.pdf_settings_fit, new String[]{
                            getString(R.string.pdf_settings_fit_width), getString(R.string.pdf_settings_fit_page)},
                    settings.fitMode().ordinal(), index -> {
                        settings.setFitMode(ReaderSettings.FitMode.values()[index]);
                        applyFitToVisible();
                    });
            addRadioRow(box, ctx, R.string.reader_page_mode, new String[]{
                            getString(R.string.reader_mode_scroll), getString(R.string.reader_mode_paged)},
                    settings.pageMode().ordinal(), index -> {
                        settings.setPageMode(ReaderSettings.PageMode.values()[index]);
                        applyPageModeVisibility();
                        goToUnit(currentUnit, 0f, null);
                    });
        }
        addRadioRow(box, ctx, R.string.reader_orientation, new String[]{
                        getString(R.string.reader_orient_auto), getString(R.string.reader_orient_portrait),
                        getString(R.string.reader_orient_landscape)},
                settings.orientation().ordinal(), index -> {
                    settings.setOrientation(ReaderSettings.Orientation.values()[index]);
                    applyWindowSettings();
                });
        box.addView(switchRow(ctx, R.string.reader_keep_screen_on, settings.keepScreenOn(), value -> {
            settings.setKeepScreenOn(value);
            applyWindowSettings();
        }));
        box.addView(switchRow(ctx, R.string.reader_tap_zones, settings.tapZones(),
                value -> settings.setTapZones(value)));
        box.addView(switchRow(ctx, R.string.reader_volume_keys, settings.volumeKeys(),
                value -> settings.setVolumeKeys(value)));
        box.addView(switchRow(ctx, R.string.reader_eye_protection, settings.eyeProtection(), value -> {
            settings.setEyeProtection(value);
            applyEyeOverlay();
        }));
        addSliderRow(box, ctx, R.string.reader_eye_intensity, 0, 100, settings.eyeIntensity(), v -> v + "%", value -> {
            settings.setEyeIntensity(value);
            applyEyeOverlay();
        });
        addSliderRow(box, ctx, R.string.reader_tts_rate, 5, 20,
                Math.round(settings.ttsRate() * 10), v -> (v * 10) + "%", value -> {
                    settings.setTtsRateX10(value);
                    applyTtsPace();
                });
        addSliderRow(box, ctx, R.string.reader_tts_pitch, 5, 20,
                Math.round(settings.ttsPitch() * 10), v -> (v * 10) + "%", value -> {
                    settings.setTtsPitchX10(value);
                    applyTtsPace();
                });

        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(box);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.pdf_reader_settings)
                .setView(scroll)
                .setPositiveButton(R.string.done, null)
                .setNeutralButton(R.string.pdf_settings_reset, (d, which) -> {
                    settings.resetAll();
                    applyWindowSettings();
                    applyBrightnessOverlay();
                    applyEyeOverlay();
                    applyTheme(true);
                    if (fixed) refreshFixedPages();
                    feedback(getString(R.string.pdf_settings_reset));
                    handler.postDelayed(this::showSettingsDialog, 150);
                }));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    /**
     * One-line settings row: label (weighted, ellipsized) + switch. Using the
     * switch's own text label wraps to two lines in narrow dialogs; this
     * row layout keeps every switch row on a single 48dp line.
     */
    private LinearLayout switchRow(Context ctx, int labelRes, boolean checked,
                                   MpFields.ValueListener<Boolean> onChanged) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));
        TextView label = new TextView(ctx);
        label.setText(labelRes);
        label.setTextSize(14f);
        label.setSingleLine(true);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        AppFont.applyTo(label);
        row.addView(label, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(MpFields.switchControl(ctx, null, checked, onChanged));
        return row;
    }

    private void addSliderRow(LinearLayout box, Context ctx, int labelRes, int min, int max,
                              int value, java.util.function.IntFunction<String> format,
                              java.util.function.IntConsumer onChange) {
        TextView label = new TextView(ctx);
        label.setTextSize(14f);
        label.setPadding(0, dp(10), 0, 0);
        label.setText(getString(labelRes) + "  " + format.apply(value));
        AppFont.applyTo(label);
        box.addView(label);
        Slider slider = MpFields.integerSlider(ctx, min, max, value, v -> {
            label.setText(getString(labelRes) + "  " + format.apply(v));
            onChange.accept(v);
        });
        slider.setId(View.generateViewId());
        label.setLabelFor(slider.getId());
        slider.setContentDescription(getString(labelRes));
        slider.setMinimumHeight(dp(48));
        box.addView(slider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void addRadioRow(LinearLayout box, Context ctx, int labelRes, String[] options,
                             int current, java.util.function.IntConsumer onChange) {
        TextView label = new TextView(ctx);
        label.setText(labelRes);
        label.setTextSize(14f);
        label.setPadding(0, dp(12), 0, dp(2));
        AppFont.applyTo(label);
        box.addView(label);
        boolean vertical = options.length > 3;
        RadioGroup group = new RadioGroup(ctx);
        group.setId(View.generateViewId());
        group.setOrientation(vertical ? LinearLayout.VERTICAL : RadioGroup.HORIZONTAL);
        label.setLabelFor(group.getId());
        int checkedId = View.NO_ID;
        for (int i = 0; i < options.length; i++) {
            MaterialRadioButton option = new MaterialRadioButton(ctx);
            option.setId(View.generateViewId());
            option.setText(options[i]);
            option.setMinimumHeight(dp(48));
            option.setSingleLine(vertical);
            if (vertical) option.setEllipsize(android.text.TextUtils.TruncateAt.END);
            AppFont.applyTo(option);
            group.addView(option, vertical
                    ? new RadioGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    : new RadioGroup.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (i == current) checkedId = option.getId();
        }
        if (checkedId != View.NO_ID) group.check(checkedId);
        group.setOnCheckedChangeListener((g, checkedId1) -> {
            for (int i = 0; i < g.getChildCount(); i++) {
                if (g.getChildAt(i).getId() == checkedId1) {
                    onChange.accept(i);
                    break;
                }
            }
        });
        box.addView(group, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void reloadChapterKeepingPosition() {
        ReaderEngine session = engine;
        if (session == null || session.isFixedPage()) return;
        float fraction = webView != null ? webFraction() : currentFraction;
        loadChapter(currentUnit, null, fraction);
    }

    // ---------- Theme / window application ----------

    private ReaderSettings.Palette themePalette() {
        ReaderSettings.Palette base = settings.palette(isSystemNight());
        if (settings.themeMode() == ReaderSettings.ThemeMode.SYSTEM
                && ThemePacks.active(this) != null) {
            int bg = ThemeRegistry.packColor(this, "colorSurface", base.background);
            int fg = ThemeRegistry.packColor(this, "colorOnSurface", base.foreground);
            int muted = ThemeRegistry.packColor(this, "colorOnSurfaceVariant", base.muted);
            int link = ThemeRegistry.packColor(this, "colorPrimary", base.link);
            int selection = ThemeRegistry.packColor(this, "colorPrimaryContainer", base.selection);
            return new ReaderSettings.Palette(bg, fg, muted, link, selection);
        }
        return base;
    }

    private boolean isSystemNight() {
        return ThemeRegistry.isDarkTheme(this);
    }

    private boolean isDarkPalette(ReaderSettings.Palette palette) {
        int r = Color.red(palette.background);
        int g = Color.green(palette.background);
        int b = Color.blue(palette.background);
        double luminance = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0;
        return luminance < DARK_LUMINANCE;
    }

    private void applyTheme(boolean reloadChapter) {
        ReaderSettings.Palette palette = themePalette();
        applyPalette(palette);
        if (engine != null && engine.isFixedPage()) {
            refreshFixedPages();
        } else if (reloadChapter && engine != null) {
            reloadChapterKeepingPosition();
        }
    }

    private void applyPalette(ReaderSettings.Palette palette) {
        if (contentContainer != null) contentContainer.setBackgroundColor(palette.background);
        if (webView != null) webView.setBackgroundColor(palette.background);
        if (ThemePacks.active(this) != null) {
            Integer packSurface = ThemeRegistry.packColorOrNull(this, "colorSurface");
            Integer packOnSurface = ThemeRegistry.packColorOrNull(this, "colorOnSurface");
            Integer packMuted = ThemeRegistry.packColorOrNull(this, "colorOnSurfaceVariant");
            if (toolbar != null && packSurface != null) toolbar.setBackgroundColor(packSurface);
            if (toolbar != null && packOnSurface != null) {
                toolbar.setTitleTextColor(packOnSurface);
                if (toolbar.getNavigationIcon() != null) {
                    toolbar.getNavigationIcon().mutate().setTint(packOnSurface);
                }
                if (toolbar.getOverflowIcon() != null) {
                    toolbar.getOverflowIcon().mutate().setTint(packOnSurface);
                }
            }
            if (bottomBar != null && packSurface != null) bottomBar.setBackgroundColor(packSurface);
            if (unitLabel != null && packOnSurface != null) unitLabel.setTextColor(packOnSurface);
            if (percentLabel != null && packMuted != null) percentLabel.setTextColor(packMuted);
        }
        if (brightnessOverlay != null) applyBrightnessOverlay();
    }

    private void applyWindowSettings() {
        int keep = settings.keepScreenOn() ? WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON : 0;
        getWindow().addFlags(keep);
        if (keep == 0) getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        switch (settings.orientation()) {
            case PORTRAIT:
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                break;
            case LANDSCAPE:
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
                break;
            default:
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                break;
        }
        applyWindowBrightness();
    }

    private void applyWindowBrightness() {
        WindowManager.LayoutParams params = getWindow().getAttributes();
        int brightness = settings.brightness();
        params.screenBrightness = brightness >= 100
                ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                : Math.max(0.02f, brightness / 100f);
        getWindow().setAttributes(params);
    }

    private void applyBrightnessOverlay() {
        if (brightnessOverlay == null) return;
        int brightness = settings.brightness();
        if (brightness >= 100) {
            brightnessOverlay.setVisibility(View.GONE);
            return;
        }
        int alpha = Math.round((100 - brightness) * 2.55f);
        brightnessOverlay.setBackgroundColor(Color.argb(alpha, 0, 0, 0));
        brightnessOverlay.setVisibility(View.VISIBLE);
    }

    private void applyEyeOverlay() {
        if (eyeOverlay == null) return;
        if (!settings.eyeProtection()) {
            eyeOverlay.setVisibility(View.GONE);
            return;
        }
        int alpha = (int) (settings.eyeIntensity() * 2.55f);
        alpha = ReaderSettings.clamp(alpha, 35, 190);
        eyeOverlay.setBackgroundColor(Color.argb(alpha, 245, 178, 84));
        eyeOverlay.setVisibility(View.VISIBLE);
    }

    private void applyContrastToVisible() {
        applyToVisibleImages(image -> image.setContrast(settings.contrast() / 100f));
    }

    private void applyFitToVisible() {
        applyToVisibleImages(image -> image.setFitPage(
                settings.fitMode() == ReaderSettings.FitMode.PAGE));
    }

    private interface ImageAction {
        void apply(PdfZoomImageView image);
    }

    private void applyToVisibleImages(ImageAction action) {
        if (viewPager != null) {
            RecyclerView rv = (RecyclerView) viewPager.getChildAt(0);
            if (rv != null) {
                for (int i = 0; i < rv.getChildCount(); i++) {
                    applyToImageTree(rv.getChildAt(i), action);
                }
            }
        }
        if (pageList != null) {
            for (int i = 0; i < pageList.getChildCount(); i++) {
                applyToImageTree(pageList.getChildAt(i), action);
            }
        }
    }

    private void applyToImageTree(View view, ImageAction action) {
        if (view instanceof PdfZoomImageView) {
            action.apply((PdfZoomImageView) view);
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyToImageTree(group.getChildAt(i), action);
            }
        }
    }

    private void toggleFullscreen() {
        fullscreen = !fullscreen;
        if (fullscreen) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.view.WindowInsetsController controller = getWindow().getInsetsController();
                if (controller != null) {
                    controller.hide(android.view.WindowInsets.Type.statusBars()
                            | android.view.WindowInsets.Type.navigationBars());
                    controller.setSystemBarsBehavior(
                            android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } else {
                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.view.WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.show(android.view.WindowInsets.Type.statusBars()
                        | android.view.WindowInsets.Type.navigationBars());
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        }
    }

    // ---------- Share / open-with ----------

    private String mimeForBook() {
        if (format == null) return "*/*";
        switch (format) {
            case PDF: return "application/pdf";
            case EPUB: return "application/epub+zip";
            case MOBI: return "application/x-mobipocket-ebook";
            case FB2: return "application/x-fictionbook+xml";
            case DOCX: return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case XLSX: return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            case PPTX: return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            case ODT: return "application/vnd.oasis.opendocument.text";
            case RTF: return "application/rtf";
            case CBZ: return "application/x-cbr";
            case CBR: return "application/vnd.comicbook-rar";
            case DJVU: return "image/vnd.djvu";
            default: return "text/plain";
        }
    }

    private void shareBook() {
        if (bookFile == null) return;
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", bookFile);
            Intent intent = new Intent(Intent.ACTION_SEND)
                    .setType(mimeForBook())
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri(uri.toString(), uri));
            startActivity(Intent.createChooser(intent, getString(R.string.share)));
        } catch (Exception e) {
            feedback(getString(R.string.cannot_open_item));
        }
    }

    private void openWithExternal() {
        if (bookFile == null) return;
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", bookFile);
            Intent intent = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mimeForBook())
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri(uri.toString(), uri));
            startActivity(Intent.createChooser(intent, getString(R.string.open_with)));
        } catch (Exception e) {
            feedback(getString(R.string.cannot_open_item));
        }
    }

    // ---------- PDF text pack ----------

    private void maybeLoadPdfTextsAsync(ReaderEngine opened) {
        if (!(opened instanceof PdfPageEngine)) return;
        PdfPageEngine pdf = (PdfPageEngine) opened;
        String[] cached = loadCachedPdfTexts();
        if (cached != null && cached.length == opened.unitCount()) {
            pdf.setPageTexts(cached);
            return;
        }
        if (!MupdfPack.isInstalled(this)) return;
        AppExecutors.io().execute(() -> {
            try {
                String[] texts = extractPdfTextsWithOutline(pdf);
                if (texts != null) {
                    saveCachedPdfTexts(texts);
                    AppExecutors.mainHandler().post(() -> {
                        if (!destroyed && engine == pdf) pdf.setPageTexts(texts);
                    });
                }
            } catch (Exception | LinkageError ignored) {
            }
        });
    }

    private String[] extractPdfTextsWithOutline(PdfPageEngine pdf) throws Exception {
        String[] texts = MupdfPack.extractPageTexts(this, bookFile);
        try {
            java.util.List<ReaderEngine.TocEntry> outline = MupdfPack.pdfOutline(this, bookFile);
            if (!outline.isEmpty()) {
                handler.post(() -> {
                    if (!destroyed && engine == pdf) pdf.setOutline(outline);
                });
            }
        } catch (Exception ignored) {
        }
        return texts;
    }

    private File pdfTextCacheFile() {
        String id = store.contentId(bookFile);
        if (id == null) id = store.bookId(bookFile);
        return new File(getCacheDir(), "reader-text/" + id + ".txt");
    }

    private String[] loadCachedPdfTexts() {
        try {
            File file = pdfTextCacheFile();
            if (!file.isFile()) return null;
            String joined = ReaderStore.readTextFile(file, 256L * 1024 * 1024);
            return joined.split("\f", -1);
        } catch (Exception e) {
            return null;
        }
    }

    private void saveCachedPdfTexts(String[] texts) {
        try {
            File file = pdfTextCacheFile();
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory()) parent.mkdirs();
            String joined = String.join("\f", texts);
            try (OutputStreamWriter out = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
                out.write(joined);
            }
        } catch (Exception ignored) {
        }
    }

    private void showPdfTextPackConsent(Runnable onReady) {
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.reader_pack_title)
                .setMessage(R.string.reader_pack_message_pdftext)
                .setPositiveButton(R.string.reader_pack_install, (d, which) -> {
                    downloadPack(true, onReady);
                })
                .setNegativeButton(android.R.string.cancel, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    private void showDjvuPackConsent() {
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.reader_pack_title)
                .setMessage(R.string.reader_pack_message_djvu)
                .setPositiveButton(R.string.reader_pack_install, (d, which) -> {
                    downloadPack(false, this::openBook);
                })
                .setNegativeButton(android.R.string.cancel, (d, which) -> finish()));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    private void downloadPack(boolean pdfText, Runnable onReady) {
        ProgressManager pm = new ProgressManager(this, true)
                .setCancellable(true)
                .setOperation(R.string.reader_pack_title)
                .setText(getString(R.string.reader_pack_downloading))
                .show();
        Future<?> future = packExecutor.submit(() -> {
            boolean ok;
            try {
                ReaderPackDownloader.Progress progress = (done, total) -> {
                    if (total > 0) pm.setBytes(done, total);
                };
                if (pdfText) {
                    MupdfPack.ensureInstalled(this, progress);
                } else {
                    DjvuPack.ensureInstalled(this, progress);
                }
                ok = true;
            } catch (Exception e) {
                ok = false;
            }
            boolean cancelled = pm.isCancelling() || Thread.currentThread().isInterrupted();
            boolean success = ok && !cancelled;
            handler.post(() -> {
                pm.onFinished();
                pm.dismiss();
                if (destroyed) return;
                if (!success) {
                    if (!cancelled) feedback(getString(R.string.reader_pack_failed));
                    if (!pdfText) finish();
                    return;
                }
                if (!pdfText) {
                    // DJVU format was the gate on entry; reopen with the pack present.
                    openBook();
                } else {
                    ReaderEngine session = engine;
                    if (session instanceof PdfPageEngine) {
                        PdfPageEngine pdf = (PdfPageEngine) session;
                        AppExecutors.io().execute(() -> {
                            try {
                                String[] texts = extractPdfTextsWithOutline(pdf);
                                saveCachedPdfTexts(texts);
                                handler.post(() -> {
                                    if (!destroyed && engine == pdf) pdf.setPageTexts(texts);
                                    if (onReady != null) onReady.run();
                                });
                            } catch (Exception | LinkageError e) {
                                handler.post(() -> feedback(getString(R.string.reader_pack_failed)));
                            }
                        });
                    } else if (onReady != null) {
                        onReady.run();
                    }
                }
            });
        });
        packFuture = future;
        pm.bindFuture(future);
    }

    // ---------- Text to speech ----------

    private void toggleTts() {
        if (ttsPlaying) {
            stopTtsIfPlaying();
            feedback(getString(R.string.reader_tts_stop));
            return;
        }
        ReaderEngine session = engine;
        if (session == null) return;
        String text = session.unitText(currentUnit);
        if (text == null || text.trim().isEmpty()) {
            if (session.format() == ReaderFormat.PDF && !MupdfPack.isInstalled(this)) {
                showPdfTextPackConsent(this::toggleTts);
                return;
            }
            feedback(getString(R.string.reader_tts_unavailable));
            return;
        }
        ensureTts(() -> speakCurrentUnit());
    }

    private void ensureTts(Runnable onReady) {
        if (ttsReady && tts != null) {
            onReady.run();
            return;
        }
        if (tts != null) return;
        long initGen = ++ttsGeneration;
        tts = new TextToSpeech(getApplicationContext(), status -> handler.post(() -> {
            if (destroyed || tts == null) return;
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true;
                applyTtsPace();
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String utteranceId) { }

                    @Override public void onDone(String utteranceId) {
                        handler.post(() -> {
                            if (!ttsPlaying || destroyed) return;
                            if (utteranceId == null || !utteranceId.equals(ttsExpectedUtteranceId)) return;
                            if (ttsChunkIndex + 1 < ttsChunks.size()) {
                                ttsChunkIndex++;
                                speakCurrentTtsChunk();
                                return;
                            }
                            ReaderEngine session = engine;
                            if (session == null) {
                                stopTtsIfPlaying();
                                return;
                            }
                            int nextUnit = currentUnit + 1;
                            while (nextUnit < session.unitCount()) {
                                String nextText = session.unitText(nextUnit);
                                if (nextText != null && !nextText.trim().isEmpty()) break;
                                nextUnit++;
                            }
                            if (nextUnit >= session.unitCount()) {
                                stopTtsIfPlaying();
                                return;
                            }
                            goToUnit(nextUnit, 0f, null);
                            speakCurrentUnit();
                        });
                    }

                    @Override public void onError(String utteranceId) {
                        handler.post(() -> {
                            if (utteranceId != null && utteranceId.equals(ttsExpectedUtteranceId)) {
                                stopTtsIfPlaying();
                            }
                        });
                    }

                    @Override public void onError(String utteranceId, int errorCode) {
                        onError(utteranceId);
                    }
                });
                if (ttsGeneration == initGen) onReady.run();
            } else {
                try {
                    tts.shutdown();
                } catch (Exception ignored) {
                }
                tts = null;
                ttsReady = false;
                feedback(getString(R.string.reader_tts_unavailable));
            }
        }));
    }

    private void applyTtsPace() {
        if (tts != null && ttsReady) {
            tts.setSpeechRate(settings.ttsRate());
            tts.setPitch(settings.ttsPitch());
        }
    }

    private void speakCurrentUnit() {
        ReaderEngine session = engine;
        if (session == null || tts == null || !ttsReady) return;
        String text = session.unitText(currentUnit);
        if (text == null || text.trim().isEmpty()) {
            stopTtsIfPlaying();
            feedback(getString(R.string.reader_tts_unavailable));
            return;
        }
        int offset = (int) (currentFraction * text.length());
        offset = ReaderSettings.clamp(offset, 0, text.length());
        while (offset > 0 && offset < text.length() && !Character.isWhitespace(text.charAt(offset - 1))) {
            offset--;
        }
        String speak = text.substring(offset).trim();
        if (speak.isEmpty()) speak = text.trim();
        int maxChars = Math.min(1500, Math.max(200, TextToSpeech.getMaxSpeechInputLength() - 200));
        List<String> chunks = ReaderEngine.splitSpeechChunks(speak, maxChars);
        if (chunks.isEmpty()) {
            stopTtsIfPlaying();
            feedback(getString(R.string.reader_tts_unavailable));
            return;
        }
        ttsGeneration++;
        ttsChunks = chunks;
        ttsChunkIndex = 0;
        ttsPlaying = true;
        speakCurrentTtsChunk();
    }

    private void speakCurrentTtsChunk() {
        if (!ttsPlaying || tts == null || !ttsReady || ttsChunkIndex < 0 || ttsChunkIndex >= ttsChunks.size()) {
            ttsPlaying = false;
            ttsExpectedUtteranceId = null;
            return;
        }
        String utteranceId = "reader-tts-" + ttsGeneration + "-" + currentUnit + "-" + ttsChunkIndex;
        ttsExpectedUtteranceId = utteranceId;
        int result = tts.speak(ttsChunks.get(ttsChunkIndex), TextToSpeech.QUEUE_FLUSH, null, utteranceId);
        if (result == TextToSpeech.ERROR) {
            stopTtsIfPlaying();
            feedback(getString(R.string.reader_tts_unavailable));
        }
    }

    private void stopTtsIfPlaying() {
        ++ttsGeneration;
        ttsChunks = Collections.emptyList();
        ttsChunkIndex = 0;
        ttsExpectedUtteranceId = null;
        if (ttsPlaying && tts != null) {
            tts.stop();
        }
        ttsPlaying = false;
    }

    /**
     * Draws MuPDF search-match rectangles over a rendered PDF page.
     * Rectangles are stored in bitmap pixels and mapped through the page
     * image's own matrix, so they track pinch zoom and pan exactly.
     */
    static final class PdfHighlightOverlay extends View {
        private final PdfZoomImageView image;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private List<float[]> bitmapRects = Collections.emptyList();

        PdfHighlightOverlay(Context context, PdfZoomImageView image) {
            super(context);
            this.image = image;
            fillPaint.setColor(0x66FFC107);
            fillPaint.setStyle(Paint.Style.FILL);
            strokePaint.setColor(0xCCFF8F00);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(2f);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            setClickable(false);
            setFocusable(false);
        }

        void setBitmapRects(List<float[]> rects) {
            bitmapRects = rects == null ? Collections.emptyList() : rects;
            invalidate();
        }

        List<float[]> getBitmapRects() {
            return bitmapRects;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (bitmapRects.isEmpty() || image.getDrawable() == null) return;
            android.graphics.Matrix matrix = image.getImageMatrix();
            float[] points = new float[8];
            for (float[] rect : bitmapRects) {
                points[0] = rect[0];
                points[1] = rect[1];
                points[2] = rect[2];
                points[3] = rect[1];
                points[4] = rect[2];
                points[5] = rect[3];
                points[6] = rect[0];
                points[7] = rect[3];
                matrix.mapPoints(points);
                path.reset();
                path.moveTo(points[0], points[1]);
                path.lineTo(points[2], points[3]);
                path.lineTo(points[4], points[5]);
                path.lineTo(points[6], points[7]);
                path.close();
                canvas.drawPath(path, fillPaint);
                canvas.drawPath(path, strokePaint);
            }
        }
    }

    // ---------- Lifecycle ----------

    @Override
    protected void onPause() {
        super.onPause();
        stopTtsIfPlaying();
        savePosition();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null && engine != null && !engine.isFixedPage()) {
            currentFraction = webFraction();
        }
        outState.putInt(KEY_UNIT, currentUnit);
        outState.putFloat(KEY_FRACTION, currentFraction);
        outState.putBoolean(KEY_CHROME, chromeVisible);
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        ++openGeneration;
        ++loadGeneration;
        stopTtsIfPlaying();
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
        Future<?> future = packFuture;
        if (future != null) future.cancel(true);
        packExecutor.shutdownNow();
        renderExecutor.shutdown();
        bitmapCache.evictAll();
        ReaderEngine closing = engine;
        engine = null;
        generatedBookClient = null;
        if (webView != null) {
            webView.stopLoading();
            webView.setWebViewClient(new WebViewClient());
            webView.destroy();
            webView = null;
        }
        if (closing != null) AppExecutors.io().execute(closing::close);
        super.onDestroy();
    }

    // ---------- Small helpers ----------

    private LinearLayout dialogBox(android.content.Context context) {
        int pad = UiButtons.dp(context, 20);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, UiButtons.dp(context, 8), pad, UiButtons.dp(context, 8));
        return box;
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, bottomBar);
    }

    private int dp(int value) {
        return UiButtons.dp(this, value);
    }

    private static String textOf(com.google.android.material.textfield.TextInputLayout field) {
        android.widget.EditText input = field.getEditText();
        return input == null ? "" : input.getText().toString().trim();
    }
}
