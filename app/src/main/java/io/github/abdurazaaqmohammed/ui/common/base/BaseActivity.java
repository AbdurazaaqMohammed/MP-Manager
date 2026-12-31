package io.github.abdurazaaqmohammed.ui.common.base;


import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.i18n.LanguagePacks;
import io.github.abdurazaaqmohammed.i18n.LocalizedResources;
import io.github.abdurazaaqmohammed.i18n.LocalizingLayoutInflater;
import io.github.abdurazaaqmohammed.i18n.LocalizingMenuInflater;
import io.github.abdurazaaqmohammed.i18n.TranslationViews;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemePackPalette;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.SmartTitleHelper;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.EditorTasks;

/**
 * Single place for activity-wide UI behaviour.
 * All feature activities should extend this instead of AppCompatActivity
 * so theme switching, dynamic colors and edge-to-edge change in one file.
 */
public abstract class BaseActivity extends AppCompatActivity {

    private int appliedFontEpoch = -1;
    private int appliedThemeEpoch = -1;
    private int appliedLangGeneration = -1;
    private String editorOwnerId;
    private Runnable themeListener;
    private volatile boolean resumed;
    private boolean explicitFinish;
    private boolean dialogOwnsIme;
    private boolean minimizedFinish;
    private boolean lastAppliedImePadding;
    private boolean imeSuppressedWhileUnfocused;
    private MinimizedEditors.ParkedState pendingParkedState;
    private volatile Resources localizedResources;
    private volatile int localizedLoaderGen = -1;
    private Resources.Theme baseTheme;
    private int baseThemeResId;
    private volatile LayoutInflater localizedInflater;
    private MenuInflater localizedMenuInflater;

    @Override
    public Resources getResources() {
        Resources base = super.getResources();
        if (base instanceof LocalizedResources) return base;
        int gen = ThemePackPalette.loaderGeneration();
        Resources wrapped = localizedResources;
        if (wrapped instanceof LocalizedResources lr
                && lr.getBase() == base
                && lr.getAssets() == base.getAssets()
                && localizedLoaderGen == gen) {
            return wrapped;
        }
        synchronized (this) {
            gen = ThemePackPalette.loaderGeneration();
            if (!(localizedResources instanceof LocalizedResources lr)
                    || lr.getBase() != base
                    || lr.getAssets() != base.getAssets()
                    || localizedLoaderGen != gen) {
                localizedResources = new LocalizedResources(base);
                localizedLoaderGen = gen;
            }
            return localizedResources;
        }
    }

    @Override
    public void setTheme(int resid) {
        baseThemeResId = resid;
        super.setTheme(resid);
        if (baseTheme != null) {
            Resources base = super.getResources();
            if (!(base instanceof LocalizedResources)) {
                baseTheme = base.newTheme();
                baseTheme.applyStyle(resid, true);
            }
        }
    }

    @Override
    public Resources.Theme getTheme() {
        Resources base = super.getResources();
        if (base instanceof LocalizedResources) {
            return super.getTheme();
        }
        if (baseTheme == null) {
            baseTheme = base.newTheme();
            if (baseThemeResId != 0) {
                baseTheme.applyStyle(baseThemeResId, true);
            } else {
                Resources.Theme fallback = super.getTheme();
                if (fallback != null) baseTheme.setTo(fallback);
            }
        }
        return baseTheme;
    }

    @Override
    public Object getSystemService(String name) {
        Object service = super.getSystemService(name);
        if (LAYOUT_INFLATER_SERVICE.equals(name) && service instanceof LayoutInflater inflater) {
            LayoutInflater wrapped = localizedInflater;
            if (wrapped == null) {
                wrapped = LocalizingLayoutInflater.wrap(inflater, this);
                localizedInflater = wrapped;
            }
            return wrapped;
        }
        return service;
    }

    @Override
    public MenuInflater getMenuInflater() {
        MenuInflater inflater = localizedMenuInflater;
        if (inflater == null) {
            inflater = new LocalizingMenuInflater(this);
            localizedMenuInflater = inflater;
        }
        return inflater;
    }

    @Override
    public boolean onCreatePanelMenu(int featureId, Menu menu) {
        boolean shown = super.onCreatePanelMenu(featureId, menu);
        TranslationViews.translateMenu(menu, getResources());
        return shown;
    }

    @Override
    protected void attachBaseContext(android.content.Context base) {
        // Choose night mode before AppCompat wraps the context. A later
        // onCreate configuration change would reapply the base style over
        // the plugin and accent overlays installed before super.onCreate.
        try {
            getDelegate().setLocalNightMode(
                    ThemeRegistry.modeFor(base, ThemeRegistry.appliedBaseId(base)));
        } catch (Exception ignored) {
            // Keep applySaved's defensive handling of external theme plugins.
        }
        super.attachBaseContext(base);
        LanguagePacks.sync(this);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        LanguagePacks.registerActivity(this);
        LanguagePacks.ensureInitialized(this);
        appliedLangGeneration = LanguagePacks.generation();
        // Theme must be set before super.onCreate so inflation uses it.
        ThemeRegistry.applySaved(this);
        // Stacked accent overlay (also before super.onCreate).
        ThemeRegistry.applyAccent(this);
        // Font factory must also wrap AppCompat's, so install before super.onCreate.
        AppFont.installFactory(this);
        appliedFontEpoch = AppFont.currentEpoch();
        super.onCreate(savedInstanceState);
        if (savedInstanceState == null) {
            pendingParkedState = MinimizedEditors.takePendingParkedState(getIntent());
        }
        // Capture the shared theme revision once the theme is fully applied;
        // later bumps (selection change, import/refresh, accent) recreate us.
        appliedThemeEpoch = ThemeRegistry.currentEpoch();
        // Weakly held by the registry; unregistered in onDestroy. The
        // listener only acts while foregrounded — backgrounded activities
        // catch up through the resume epoch check below.
        themeListener = this::handleThemeChanged;
        ThemeRegistry.addActivityListener(themeListener);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        editorOwnerId = EditorTasks.bind(this, savedInstanceState);
        EditorTasks.syncActivityTaskRecents(this);
        MinimizedEditors.rebind(this);
        View content = getWindow().getDecorView().findViewById(android.R.id.content);
        if (content != null) {
            ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
                Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                        | WindowInsetsCompat.Type.displayCutout());
                Insets ime = dialogOwnsIme ? Insets.NONE : insets.getInsets(WindowInsetsCompat.Type.ime());
                Insets sys = Insets.max(bars, ime);
                boolean hasSettingsBottomNav = findViewById(R.id.settingsBottomNav) != null;
                boolean applyIme = !hasSettingsBottomNav && hasWindowFocus();
                int bottomPad = hasSettingsBottomNav ? 0 : (applyIme ? sys.bottom : bars.bottom);
                lastAppliedImePadding = applyIme && ime.bottom > 0;
                imeSuppressedWhileUnfocused = !hasSettingsBottomNav && !applyIme && ime.bottom > 0;
                v.setPadding(sys.left, sys.top, sys.right, bottomPad);
                if (themeAppliesSystemBars()) {
                    int bottomScrim = (ime.bottom > 0 || hasSettingsBottomNav) ? 0 : bars.bottom;
                    ThemeRegistry.updateSystemBarScrimInsets(this, bars.top, bottomScrim);
                }
                v.post(() -> KeyboardUtil.notifyHostImeChanged(this));
                return insets;
            });
            ViewCompat.requestApplyInsets(content);
        }
        // System bars + scoped wallpaper background for every themed
        // activity; activities with their own wrapper override
        // themeAppliesSystemBars() (MainActivity keeps its wrapper).
        if (themeAppliesSystemBars()) {
            ThemeRegistry.applySystemBars(this);
            ThemeRegistry.applyWindowBackground(this);
        }
        ThemeRegistry.applyActivityBackgroundSmart(this);
    }

    public final void setDialogOwnsIme(boolean ownsIme) {
        dialogOwnsIme = ownsIme;
        ViewCompat.requestApplyInsets(getWindow().getDecorView());
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && imeSuppressedWhileUnfocused) {
            View focused = getCurrentFocus();
            if (focused != null && focused.onCheckIsTextEditor()) {
                imeSuppressedWhileUnfocused = false;
                View content = getWindow() == null ? null
                        : getWindow().getDecorView().findViewById(android.R.id.content);
                if (content != null) ViewCompat.requestApplyInsets(content);
            }
        } else if (!hasFocus && lastAppliedImePadding) {
            View content = getWindow() == null ? null
                    : getWindow().getDecorView().findViewById(android.R.id.content);
            if (content != null) ViewCompat.requestApplyInsets(content);
        }
    }

    @Override
    protected void onPostCreate(@Nullable Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
        View decor = getWindow() == null ? null : getWindow().getDecorView();
        if (decor != null) decor.post(() -> {
            applyToolbarTitleFonts(decor);
            TranslationViews.translateDecorMenus(decor, getResources());
        });
    }

    @Override
    public void setSupportActionBar(@Nullable Toolbar toolbar) {
        super.setSupportActionBar(toolbar);
        if (toolbar != null) toolbar.post(() -> applyToolbarTitleFonts(toolbar));
    }

    /**
     * Toolbar creates its title/subtitle TextViews internally, so the
     * inflater factory never reaches them; apply the app font after
     * layout. Identity is by text match against the toolbar's own
     * title/subtitle, styles preserved by AppFont.applyTo.
     */
    private void applyToolbarTitleFonts(View view) {
        if (view instanceof Toolbar toolbar) {
            CharSequence title = toolbar.getTitle();
            CharSequence subtitle = toolbar.getSubtitle();
            TextView titleView = null;
            for (int i = 0; i < toolbar.getChildCount(); i++) {
                View child = toolbar.getChildAt(i);
                if (child instanceof TextView textView) {
                    boolean matchesTitle = !TextUtils.isEmpty(title) && TextUtils.equals(title, textView.getText());
                    boolean matchesSub = !TextUtils.isEmpty(subtitle) && TextUtils.equals(subtitle, textView.getText());
                    if (matchesTitle || matchesSub) {
                        AppFont.applyTo(textView);
                        if (matchesTitle && titleView == null) {
                            titleView = textView;
                        }
                    }
                }
            }
            if (titleView != null) {
                SmartTitleHelper.fitToolbar(toolbar, titleView);
            }
        }
        if (view instanceof RecyclerView) return; // toolbars are never list items; keep resume walks cheap
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) applyToolbarTitleFonts(group.getChildAt(i));
        }
    }

    /**
     * Foreground-only theme change entry point. The shared revision is
     * refreshed BEFORE the hook so a recreate triggered here cannot re-trigger
     * itself through the resume check.
     */
    private void handleThemeChanged() {
        if (!resumed || isFinishing() || isDestroyed()
                || appliedThemeEpoch == ThemeRegistry.currentEpoch()) return;
        appliedThemeEpoch = ThemeRegistry.currentEpoch();
        onThemeChanged();
    }

    /**
     * Called when the applied theme changed while this activity was
     * foregrounded. Default recreates; editors may override for an in-place
     * refresh (only where state restoration is verified).
     */
    protected void onThemeChanged() {
        recreate();
    }

    /**
     * Override to false when the activity applies system bar colors itself
     * (MainActivity's wrapper) so tinting is not applied twice.
     */
    protected boolean themeAppliesSystemBars() {
        return true;
    }

    protected final boolean wasExplicitlyFinished() {
        return explicitFinish;
    }

    protected final boolean wasMinimizedFinish() {
        return minimizedFinish;
    }

    protected final boolean shouldDiscardStateOnDestroy() {
        return !minimizedFinish && explicitFinish;
    }

    protected final <T extends MinimizedEditors.ParkedState> T takeParkedState(Class<T> type) {
        if (type != null && type.isInstance(pendingParkedState)) {
            T state = type.cast(pendingParkedState);
            pendingParkedState = null;
            return state;
        }
        return null;
    }

    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        return null;
    }

    protected String getMinimizeTitle() {
        CharSequence title = getTitle();
        return title != null ? title.toString() : null;
    }

    public final String resolveMinimizeTitle() {
        return getMinimizeTitle();
    }

    /** Called if a companion-editor switch rolled back after parking state. */
    public void onCompanionSwitchRollback() {
    }

    protected boolean shouldAutoMinimize() {
        return EditorTasks.isSecondaryTaskRoot(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        LanguagePacks.registerActivity(this);
        EditorTasks.syncActivityTaskRecents(this);
        MinimizedEditors.unregister(this);
        ProgressManager.onActivityResumed(this);
        if (getIntent() != null && getIntent().getBooleanExtra("restore_progress", false)) {
            getIntent().removeExtra("restore_progress");
            ProgressManager.restoreHidden();
        }
        // Pick up a font or language pack changed in background before returning.
        if (appliedFontEpoch != AppFont.currentEpoch()) {
            appliedFontEpoch = AppFont.currentEpoch();
            recreate();
            return;
        }
        LanguagePacks.sync(this);
        LanguagePacks.ensureInitialized(this);
        if (appliedLangGeneration != LanguagePacks.generation()) {
            appliedLangGeneration = LanguagePacks.generation();
            recreate();
            return;
        }
        // Pick up a theme change that happened while backgrounded (the live
        // listener only fires while foregrounded).
        if (appliedThemeEpoch != ThemeRegistry.currentEpoch()) {
            handleThemeChanged();
        }
        // Covers title/subtitle views first created after resume in some
        // activities; font/theme changes recreate anyway.
        if (appliedFontEpoch == AppFont.currentEpoch()
                && appliedThemeEpoch == ThemeRegistry.currentEpoch()) {
            View decor = getWindow() == null ? null : getWindow().getDecorView();
            if (decor != null) decor.post(() -> {
                applyToolbarTitleFonts(decor);
                TranslationViews.translateDecorMenus(decor, getResources());
            });
        }
        ProgressManager.restoreFromIntent(this, getIntent());
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        int previousNight = getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        super.onConfigurationChanged(newConfig);
        LanguagePacks.sync(this);
        ThemeRegistry.reload(this);
        if (previousNight != (newConfig.uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)) handleThemeChanged();
    }

    @Override
    protected void onPause() {
        resumed = false;
        LanguagePacks.unregisterActivity(this);
        super.onPause();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!explicitFinish && !minimizedFinish && !isFinishing()
                && !isChangingConfigurations() && shouldAutoMinimize()) {
            MinimizedEditors.minimizeSilently(this, getMinimizeTitle());
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        ProgressManager.restoreFromIntent(this, intent);
        MinimizedEditors.ParkedState incoming = MinimizedEditors.takePendingParkedState(intent);
        if (incoming != null) {
            if (pendingParkedState != null && pendingParkedState != incoming) {
                pendingParkedState.discard();
            }
            pendingParkedState = incoming;
        }
    }

    @Override
    protected void onDestroy() {
        // Explicit user exits unregister immediately; OS background evictions keep
        // reopenIntent entries intact, and minimized pops keep their parked state.
        if (explicitFinish && !minimizedFinish) MinimizedEditors.unregister(this);
        if (pendingParkedState != null) {
            pendingParkedState.discard();
            pendingParkedState = null;
        }
        EditorTasks.unbind(editorOwnerId, this);
        ThemeRegistry.removeActivityListener(themeListener);
        themeListener = null;
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        EditorTasks.saveOwner(state, editorOwnerId);
    }

    @Override
    public void startActivityForResult(Intent intent, int requestCode, @Nullable Bundle options) {
        if (EditorTasks.isEditor(intent)) {
            if (EditorTasks.showEditorTasksInRecents(this)) {
                super.startActivityForResult(EditorTasks.prepare(this, intent, editorOwnerId, requestCode), -1, options);
            } else {
                super.startActivityForResult(EditorTasks.prepareSingleTask(intent, requestCode), requestCode, options);
            }
        } else {
            super.startActivityForResult(intent, requestCode, options);
        }
    }

    public final void dispatchEditorResult(int request, int result, Intent data) {
        onActivityResult(request, result, data);
    }

    public final void setEditorResult(int code, Intent data) {
        setResult(code, data);
        EditorTasks.setResult(this, code, data);
    }

    public final void setEditorResult(int code) { setEditorResult(code, null); }

    /** Pops a minimized activity back down to its caller inside the same task without discarding state. */
    public final void finishMinimizedToParent() {
        minimizedFinish = true;
        setResult(RESULT_CANCELED);
        super.finish();
        overridePendingTransition(0, 0);
    }

    /** Finishes without discarding parked state or overwriting a forwarded activity result. */
    public final void finishSwitchedToCompanion() {
        minimizedFinish = true;
        super.finish();
        overridePendingTransition(0, 0);
    }

    /**
     * Switches directly to a companion editor in the same task, preserving any
     * minimize-restore tokens and forwarding the caller's pending activity result.
     */
    public final void launchCompanionEditor(Intent targetIntent) {
        if (targetIntent == null) return;
        EditorTasks.applySingleTaskFlags(targetIntent);
        Intent own = getIntent();
        int inheritedReq = own != null
                ? own.getIntExtra(EditorTasks.EXTRA_SINGLE_TASK_REQUEST, -1) : -1;
        if (inheritedReq >= 0 && !targetIntent.hasExtra(EditorTasks.EXTRA_SINGLE_TASK_REQUEST)) {
            targetIntent.putExtra(EditorTasks.EXTRA_SINGLE_TASK_REQUEST, inheritedReq);
        }
        targetIntent.addFlags(Intent.FLAG_ACTIVITY_FORWARD_RESULT);
        super.startActivityForResult(targetIntent, -1, null);
        finishSwitchedToCompanion();
    }

    /** Closes a background minimized task silently without bringing MainActivity over itself. */
    public final void finishQuietlyFromMinimized() {
        explicitFinish = true;
        MinimizedEditors.unregister(this);
        EditorTasks.finished(this);
        if (EditorTasks.isSecondaryTaskRoot(this)) {
            super.finishAndRemoveTask();
            overridePendingTransition(0, 0);
        } else {
            super.finish();
        }
    }

    @Override
    public void finish() {
        if (minimizedFinish) {
            super.finish();
            return;
        }
        explicitFinish = true;
        MinimizedEditors.unregister(this);
        EditorTasks.finished(this);
        if (EditorTasks.isSecondaryTaskRoot(this)) {
            boolean shouldReturnToMain = EditorTasks.isEditor(this)
                    || (getIntent() != null && getIntent().getBooleanExtra(EditorTasks.EXTRA_RESTORED_FROM_MINIMIZED, false));
            if (shouldReturnToMain) EditorTasks.returnToMain(this);
            super.finishAndRemoveTask();
            overridePendingTransition(0, 0);
        } else {
            super.finish();
        }
    }

    @Override
    public void finishAndRemoveTask() {
        if (!minimizedFinish) {
            explicitFinish = true;
            MinimizedEditors.unregister(this);
        }
        super.finishAndRemoveTask();
    }

    @Override
    public void finishAffinity() {
        if (!minimizedFinish) {
            explicitFinish = true;
            MinimizedEditors.unregister(this);
        }
        super.finishAffinity();
    }

    @Override
    public void finishAfterTransition() {
        if (!minimizedFinish) {
            explicitFinish = true;
            MinimizedEditors.unregister(this);
        }
        super.finishAfterTransition();
    }

    /**
     * Named dpPx (not dp) to avoid clashing with the legacy private dp()
     * helpers still present in migrated activities.
     */
    protected int dpPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density + 0.5f);
    }
}
