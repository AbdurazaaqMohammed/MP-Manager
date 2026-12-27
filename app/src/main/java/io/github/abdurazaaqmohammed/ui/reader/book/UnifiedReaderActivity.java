package io.github.abdurazaaqmohammed.ui.reader.book;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.ActionMode;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.feature.reader.DjvuEngine;
import io.github.abdurazaaqmohammed.feature.reader.ReaderSettings;
import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Unified reader for PDF, EPUB and the other book/document formats.
 * Thin shell: assembles session and UI controllers and forwards lifecycle,
 * menu, action-mode, touch and key events. Session state lives solely in
 * {@link ReaderSessionCoordinator}.
 */
public class UnifiedReaderActivity extends BaseActivity {

    public static final String EXTRA_FILE_PATH = "file_path";
    public static final String EXTRA_FILE_NAME = "file_name";
    public static final String EXTRA_EPUB_FILE_PATH = "epub_file_path";
    public static final String EXTRA_EPUB_FILE_NAME = "epub_file_name";

    private static final String KEY_UNIT = "reader_unit";
    private static final String KEY_FRACTION = "reader_fraction";
    private static final String KEY_CHROME = "reader_chrome_visible";

    ReaderSessionCoordinator session;
    ReaderChromeController chrome;
    ReaderThemeController theme;
    WebChapterController web;
    FixedPageAdapter pages;
    SelectionQuoteController selection;
    ReaderGestureController gestures;
    ReaderSearchController search;
    ReaderMarksDialogController marks;
    ReaderSettingsDialogController settingsDialog;
    ReaderTtsController tts;
    ReaderShareHandler share;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        session = new ReaderSessionCoordinator(this);
        chrome = new ReaderChromeController(this, session);
        theme = new ReaderThemeController(this, session);
        web = new WebChapterController(this, session);
        pages = new FixedPageAdapter(this, session);
        selection = new SelectionQuoteController(this, session);
        gestures = new ReaderGestureController(this, session);
        search = new ReaderSearchController(this, session);
        marks = new ReaderMarksDialogController(this, session);
        settingsDialog = new ReaderSettingsDialogController(this, session);
        tts = new ReaderTtsController(this, session);
        share = new ReaderShareHandler(this, session);
        selection.installSelectionMenuHook();
        String path = getIntent().getStringExtra(EXTRA_FILE_PATH);
        if (path == null) path = getIntent().getStringExtra(EXTRA_EPUB_FILE_PATH);
        session.displayName = getIntent().getStringExtra(EXTRA_FILE_NAME);
        if (session.displayName == null) {
            session.displayName = getIntent().getStringExtra(EXTRA_EPUB_FILE_NAME);
        }
        session.bookFile = path != null ? new File(path) : null;
        if (session.displayName == null || session.displayName.isEmpty()) {
            session.displayName = session.bookFile != null ? session.bookFile.getName() : "Reader";
        }
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        session.settings = new ReaderSettings(prefs);
        session.store = new ReaderStore(new File(getFilesDir(), "reader-store"));

        chrome.buildChrome();
        setContentView(chrome.rootView);
        setSupportActionBar(chrome.toolbar);
        chrome.toolbar.setNavigationOnClickListener(v -> finish());
        // Menu clicks route through onOptionsItemSelected below (support
        // action bar owns the panel menu; see onCreateOptionsMenu).
        theme.applyWindowSettings();

        if (session.bookFile == null || !session.bookFile.isFile()) {
            feedback(getString(R.string.cannot_open_item));
            finish();
            return;
        }
        session.format = ReaderFormat.detect(session.bookFile);
        if (savedInstanceState != null) {
            session.currentUnit = savedInstanceState.getInt(KEY_UNIT, 0);
            session.currentFraction = savedInstanceState.getFloat(KEY_FRACTION, 0f);
            chrome.chromeVisible = savedInstanceState.getBoolean(KEY_CHROME, true);
            chrome.applyChromeVisibility();
        }
        if (session.format == ReaderFormat.DJVU && !DjvuEngine.isInstalled(this)) {
            tts.showDjvuPackConsent();
            return;
        }
        session.openBook();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        chrome.populateToolbarMenu(menu);
        ThemeRegistry.tintMenuIcons(this, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        return chrome.onToolbarMenu(item) || super.onOptionsItemSelected(item);
    }

    @Override
    public void onActionModeStarted(ActionMode mode) {
        super.onActionModeStarted(mode);
        selection.onActionModeStarted(mode);
    }

    @Override
    public void onActionModeFinished(ActionMode mode) {
        selection.onActionModeFinished(mode);
        super.onActionModeFinished(mode);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        gestures.dispatchTouchEvent(ev);
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        return gestures.onKeyUp(keyCode, event) || super.onKeyUp(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        if (theme.fullscreen) {
            theme.toggleFullscreen();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        tts.stopTtsIfPlaying();
        session.savePosition();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (web.webView != null && session.engine != null && !session.engine.isFixedPage()) {
            session.currentFraction = web.webFraction();
        }
        outState.putInt(KEY_UNIT, session.currentUnit);
        outState.putFloat(KEY_FRACTION, session.currentFraction);
        outState.putBoolean(KEY_CHROME, chrome.chromeVisible);
    }

    @Override
    protected void onDestroy() {
        session.destroyed = true;
        ++session.openGeneration;
        ++session.loadGeneration;
        tts.destroy();
        pages.clearBitmapCache();
        ReaderEngine closing = session.engine;
        session.engine = null;
        web.destroyWebView();
        if (closing != null) AppExecutors.io().execute(closing::close);
        super.onDestroy();
    }

    /** Authoritative session state (also used by instrumented tests). */
    ReaderSessionCoordinator session() {
        return session;
    }

    static String wrapQuoteTexts(String html, List<ReaderStore.Quote> quotes) {
        return WebChapterController.wrapQuoteTexts(html, quotes);
    }

    void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, chrome.bottomBar);
    }

    int dp(int value) {
        return UiButtons.dp(this, value);
    }

    LinearLayout dialogBox(android.content.Context context) {
        int pad = UiButtons.dp(context, 20);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, UiButtons.dp(context, 8), pad, UiButtons.dp(context, 8));
        return box;
    }

    static String textOf(TextInputLayout field) {
        android.widget.EditText input = field.getEditText();
        return input == null ? "" : input.getText().toString().trim();
    }
}
