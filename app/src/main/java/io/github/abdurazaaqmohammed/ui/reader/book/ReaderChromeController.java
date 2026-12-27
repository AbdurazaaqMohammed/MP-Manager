package io.github.abdurazaaqmohammed.ui.reader.book;

import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/** Top/bottom chrome views, toolbar menu, progress bar and chrome visibility. */
public final class ReaderChromeController {
    static final int MENU_CONTENTS = 1;
    static final int MENU_SEARCH = 2;
    static final int MENU_BOOKMARKS = 3;
    static final int MENU_ADD_BOOKMARK = 4;
    static final int MENU_QUOTES = 5;
    static final int MENU_ADD_QUOTE = 6;
    static final int MENU_TTS = 7;
    static final int MENU_SETTINGS = 8;
    static final int MENU_FULLSCREEN = 9;
    static final int MENU_SHARE = 10;
    static final int MENU_OPEN_WITH = 11;
    static final int MENU_ABOUT = 12;
    static final int MENU_QUOTE_SELECTION = 13;
    static final int MENU_THEME = 14;
    static final int MENU_ID_SELECTION_QUOTE = 1001;

    private final UnifiedReaderActivity host;
    private final ReaderSessionCoordinator session;

    Toolbar toolbar;
    View topChrome;
    View bottomBar;
    TextView unitLabel;
    TextView percentLabel;
    SeekBar progressSeek;
    Button prevButton;
    Button nextButton;
    ProgressBar loadingBar;
    FrameLayout contentContainer;
    FrameLayout rootView;
    LinearLayout rootColumn;
    boolean chromeVisible = true;
    boolean scrubbing;

    ReaderChromeController(UnifiedReaderActivity host, ReaderSessionCoordinator session) {
        this.host = host;
        this.session = session;
    }

    void buildChrome() {
        rootView = new FrameLayout(host);
        rootColumn = new LinearLayout(host);
        rootColumn.setOrientation(LinearLayout.VERTICAL);
        rootView.addView(rootColumn, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        toolbar = new Toolbar(host);
        toolbar.setTitle(session.displayName);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        topChrome = toolbar;
        rootColumn.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        loadingBar = new ProgressBar(host, null, android.R.attr.progressBarStyleHorizontal);
        loadingBar.setIndeterminate(true);
        loadingBar.setVisibility(View.GONE);
        rootColumn.addView(loadingBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, host.dp(3)));

        contentContainer = new FrameLayout(host);
        rootColumn.addView(contentContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        bottomBar = buildBottomBar();
        rootColumn.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        host.theme.eyeOverlay = new View(host);
        host.theme.eyeOverlay.setVisibility(View.GONE);
        rootView.addView(host.theme.eyeOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        host.theme.applyEyeOverlay();
    }

    /**
     * Populates the support-action-bar menu. Must run from
     * onCreateOptionsMenu: AppCompat creates the panel menu when the
     * activity starts and discards items added directly to
     * toolbar.getMenu() before that point.
     */
    void populateToolbarMenu(Menu menu) {
        menu.add(Menu.NONE, MENU_SEARCH, Menu.NONE, R.string.reader_search)
                .setIcon(R.drawable.baseline_search_24)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_ALWAYS)
                .setContentDescription(host.getString(R.string.reader_search));
        menu.add(Menu.NONE, MENU_THEME, Menu.NONE, R.string.reader_theme_action)
                .setIcon(R.drawable.ic_night_mode)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_ALWAYS)
                .setContentDescription(host.getString(R.string.reader_theme_action));
        menu.add(Menu.NONE, MENU_SETTINGS, Menu.NONE, R.string.pdf_reader_settings)
                .setIcon(R.drawable.baseline_settings_24)
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_ALWAYS)
                .setContentDescription(host.getString(R.string.pdf_reader_settings));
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

    boolean onToolbarMenu(MenuItem item) {
        int id = item.getItemId();
        if (id == MENU_CONTENTS) { host.search.showContents(); return true; }
        if (id == MENU_SEARCH) { host.search.showSearchDialog(); return true; }
        if (id == MENU_THEME) { host.theme.cycleTheme(); return true; }
        if (id == MENU_BOOKMARKS) { host.marks.showBookmarks(); return true; }
        if (id == MENU_ADD_BOOKMARK) { host.marks.addBookmark(); return true; }
        if (id == MENU_QUOTES) { host.marks.showQuotes(); return true; }
        if (id == MENU_ADD_QUOTE) { host.marks.showAddQuoteDialog(); return true; }
        if (id == MENU_QUOTE_SELECTION) {
            if (host.web.webView != null) host.selection.captureSelectionThenQuote(null);
            else host.marks.showAddQuoteDialog();
            return true;
        }
        if (id == MENU_TTS) { host.tts.toggleTts(); return true; }
        if (id == MENU_SETTINGS) { host.settingsDialog.showSettingsDialog(); return true; }
        if (id == MENU_FULLSCREEN) { host.theme.toggleFullscreen(); return true; }
        if (id == MENU_SHARE) { host.share.shareBook(); return true; }
        if (id == MENU_OPEN_WITH) { host.share.openWithExternal(); return true; }
        if (id == MENU_ABOUT) { host.marks.showAbout(); return true; }
        return false;
    }

    private View buildBottomBar() {
        LinearLayout bar = new LinearLayout(host);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int pad = host.dp(8);
        bar.setPadding(pad, host.dp(4), pad, host.dp(4));

        prevButton = UiButtons.createIcon(host, R.drawable.chevron_left_24px,
                host.getString(R.string.epub_previous));
        prevButton.setOnClickListener(v -> session.goRelative(-1));
        bar.addView(prevButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout center = new LinearLayout(host);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        unitLabel = new TextView(host);
        unitLabel.setGravity(Gravity.CENTER);
        unitLabel.setTextSize(13f);
        AppFont.applyTo(unitLabel);
        percentLabel = new TextView(host);
        percentLabel.setGravity(Gravity.CENTER);
        percentLabel.setTextSize(11f);
        AppFont.applyTo(percentLabel);
        progressSeek = new SeekBar(host);
        progressSeek.setMax(1000);
        progressSeek.setMinimumHeight(host.dp(48));
        progressSeek.setContentDescription(host.getString(R.string.reader_progress_percent, 0));
        progressSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar seekBar) { scrubbing = true; }
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) updateLabelsForPermille(progress);
            }
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                scrubbing = false;
                if (session.engine != null) seekToPermille(seekBar.getProgress());
            }
        });
        center.addView(unitLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        center.addView(progressSeek, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        center.addView(percentLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        bar.addView(center, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        nextButton = UiButtons.createIcon(host, R.drawable.chevron_right_24px,
                host.getString(R.string.epub_next));
        nextButton.setOnClickListener(v -> session.goRelative(1));
        bar.addView(nextButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return bar;
    }

    void applyPageModeVisibility() {
        if (host.pages.viewPager == null || host.pages.pageList == null) return;
        boolean paged = session.settings.pageMode() == io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.PageMode.PAGED;
        host.pages.viewPager.setVisibility(paged ? View.VISIBLE : View.GONE);
        host.pages.pageList.setVisibility(paged ? View.GONE : View.VISIBLE);
    }

    void applyChromeVisibility() {
        toolbar.setVisibility(chromeVisible ? View.VISIBLE : View.GONE);
        bottomBar.setVisibility(chromeVisible ? View.VISIBLE : View.GONE);
        loadingBar.setVisibility(session.engine == null ? View.VISIBLE : View.GONE);
    }

    void toggleChrome() {
        chromeVisible = !chromeVisible;
        applyChromeVisibility();
    }

    void seekToPermille(int permille) {
        ReaderEngine current = session.engine;
        if (current == null || current.unitCount() == 0) return;
        if (current.isFixedPage()) {
            int unit = io.github.abdurazaaqmohammed.app.ServiceLocator.get().readerDisplayRules().clamp(permille * current.unitCount() / 1000, 0, current.unitCount() - 1);
            session.goToUnit(unit, 0f, null);
        } else {
            int unit = io.github.abdurazaaqmohammed.app.ServiceLocator.get().readerDisplayRules().clamp(permille * current.unitCount() / 1000, 0, current.unitCount() - 1);
            float inUnit = current.unitCount() == 0 ? 0f
                    : (permille / 1000f * current.unitCount()) - unit;
            host.web.loadChapter(unit, null, io.github.abdurazaaqmohammed.app.ServiceLocator.get().readerDisplayRules().clamp(Math.round(inUnit * 1000), 0, 1000) / 1000f);
        }
    }

    int progressPermille() {
        ReaderEngine current = session.engine;
        if (current == null || current.unitCount() == 0) return 0;
        if (current.isFixedPage()) {
            return (int) ((session.currentUnit + 1) * 1000L / current.unitCount());
        }
        float total = session.currentUnit + session.currentFraction;
        return io.github.abdurazaaqmohammed.app.ServiceLocator.get().readerDisplayRules().clamp(Math.round(total * 1000f / current.unitCount()), 0, 1000);
    }

    void updateProgressUi() {
        ReaderEngine current = session.engine;
        if (current == null) return;
        updateLabelsForPermille(progressSeek.getProgress());
        if (!scrubbing) progressSeek.setProgress(progressPermille());
        boolean multi = current.unitCount() > 1;
        prevButton.setEnabled(multi && session.currentUnit > 0);
        nextButton.setEnabled(multi && session.currentUnit < current.unitCount() - 1);
        unitLabel.setText(current.isFixedPage()
                ? host.getString(R.string.reader_page_label, session.currentUnit + 1, current.unitCount())
                : host.getString(R.string.reader_chapter_label, session.currentUnit + 1, current.unitCount()));
        percentLabel.setText(host.getString(R.string.reader_progress_percent, progressPermille() / 10));
    }

    void updateLabelsForPermille(int permille) {
        ReaderEngine current = session.engine;
        if (current == null || current.unitCount() == 0) return;
        int unit = io.github.abdurazaaqmohammed.app.ServiceLocator.get().readerDisplayRules().clamp(permille * current.unitCount() / 1000, 0, current.unitCount() - 1);
        unitLabel.setText(current.isFixedPage()
                ? host.getString(R.string.reader_page_label, unit + 1, current.unitCount())
                : host.getString(R.string.reader_chapter_label, unit + 1, current.unitCount()));
        percentLabel.setText(host.getString(R.string.reader_progress_percent, permille / 10));
    }
}
