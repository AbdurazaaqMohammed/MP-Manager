package io.github.abdurazaaqmohammed.ui.reader.book;

import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;

import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsReader;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.reader.pdf.PdfZoomImageView;

/** Palette, eye overlay, window flags/orientation, image fit/contrast and fullscreen. */
public final class ReaderThemeController {
    private static final float DARK_LUMINANCE = 0.35f;

    private final UnifiedReaderActivity host;
    private final ReaderSessionCoordinator session;

    View eyeOverlay;
    boolean fullscreen;

    ReaderThemeController(UnifiedReaderActivity host, ReaderSessionCoordinator session) {
        this.host = host;
        this.session = session;
    }

    void cycleTheme() {
        io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.ThemeMode[] modes = io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.ThemeMode.values();
        int next = (session.settings.themeMode().ordinal() + 1) % modes.length;
        session.settings.setThemeMode(modes[next]);
        applyTheme(true);
        int[] labels = {R.string.reader_theme_system, R.string.reader_theme_day,
                R.string.reader_theme_night, R.string.reader_theme_sepia,
                R.string.reader_theme_console};
        host.feedback(host.getString(labels[next]));
    }

    io.github.abdurazaaqmohammed.domain.reader.settings.PaletteColors themePalette() {
        io.github.abdurazaaqmohammed.domain.reader.settings.PaletteColors base = session.settings.palette(isSystemNight());
        if (session.settings.themeMode() == io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.ThemeMode.SYSTEM
                && ThemePacks.active(host) != null) {
            int bg = ThemeRegistry.packColor(host, "colorSurface", base.background);
            int fg = ThemeRegistry.packColor(host, "colorOnSurface", base.foreground);
            int muted = ThemeRegistry.packColor(host, "colorOnSurfaceVariant", base.muted);
            int link = ThemeRegistry.packColor(host, "colorPrimary", base.link);
            int selection = ThemeRegistry.packColor(host, "colorPrimaryContainer", base.selection);
            return new io.github.abdurazaaqmohammed.domain.reader.settings.PaletteColors(bg, fg, muted, link, selection);
        }
        return base;
    }

    private boolean isSystemNight() {
        return ThemeRegistry.isDarkTheme(host);
    }

    boolean isDarkPalette(io.github.abdurazaaqmohammed.domain.reader.settings.PaletteColors palette) {
        int r = Color.red(palette.background);
        int g = Color.green(palette.background);
        int b = Color.blue(palette.background);
        double luminance = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0;
        return luminance < DARK_LUMINANCE;
    }

    void applyTheme(boolean reloadChapter) {
        io.github.abdurazaaqmohammed.domain.reader.settings.PaletteColors palette = themePalette();
        applyPalette(palette);
        if (session.engine != null && session.engine.isFixedPage()) {
            host.pages.refreshFixedPages();
        } else if (reloadChapter && session.engine != null) {
            host.web.reloadChapterKeepingPosition();
        }
    }

    void applyPalette(io.github.abdurazaaqmohammed.domain.reader.settings.PaletteColors palette) {
        if (host.chrome.contentContainer != null) {
            host.chrome.contentContainer.setBackgroundColor(palette.background);
        }
        if (host.web.webView != null) host.web.webView.setBackgroundColor(palette.background);
        if (ThemePacks.active(host) != null) {
            Integer packSurface = ThemeRegistry.packColorOrNull(host, "colorSurface");
            Integer packOnSurface = ThemeRegistry.packColorOrNull(host, "colorOnSurface");
            Integer packMuted = ThemeRegistry.packColorOrNull(host, "colorOnSurfaceVariant");
            if (host.chrome.toolbar != null && packSurface != null) {
                host.chrome.toolbar.setBackgroundColor(packSurface);
            }
            if (host.chrome.toolbar != null && packOnSurface != null) {
                host.chrome.toolbar.setTitleTextColor(packOnSurface);
                if (host.chrome.toolbar.getNavigationIcon() != null) {
                    host.chrome.toolbar.getNavigationIcon().mutate().setTint(packOnSurface);
                }
                if (host.chrome.toolbar.getOverflowIcon() != null) {
                    host.chrome.toolbar.getOverflowIcon().mutate().setTint(packOnSurface);
                }
            }
            if (host.chrome.bottomBar != null && packSurface != null) {
                host.chrome.bottomBar.setBackgroundColor(packSurface);
            }
            if (host.chrome.unitLabel != null && packOnSurface != null) {
                host.chrome.unitLabel.setTextColor(packOnSurface);
            }
            if (host.chrome.percentLabel != null && packMuted != null) {
                host.chrome.percentLabel.setTextColor(packMuted);
            }
        }
    }

    void applyWindowSettings() {
        int keep = session.settings.keepScreenOn() ? WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON : 0;
        host.getWindow().addFlags(keep);
        if (keep == 0) host.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        switch (session.settings.orientation()) {
            case PORTRAIT:
                host.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                break;
            case LANDSCAPE:
                host.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
                break;
            default:
                host.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                break;
        }
    }

    void applyEyeOverlay() {
        if (eyeOverlay == null) return;
        if (!session.settings.eyeProtection()) {
            eyeOverlay.setVisibility(View.GONE);
            return;
        }
        int alpha = (int) (session.settings.eyeIntensity() * 2.55f);
        alpha = UiPortsReader.readerDisplayRules().clamp(alpha, 35, 190);
        eyeOverlay.setBackgroundColor(Color.argb(alpha, 245, 178, 84));
        eyeOverlay.setVisibility(View.VISIBLE);
    }

    void applyContrastToVisible() {
        applyToVisibleImages(image -> image.setContrast(session.settings.contrast() / 100f));
    }

    void applyFitToVisible() {
        applyToVisibleImages(image -> image.setFitPage(
                session.settings.fitMode() == io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.FitMode.PAGE));
    }

    private interface ImageAction {
        void apply(PdfZoomImageView image);
    }

    private void applyToVisibleImages(ImageAction action) {
        if (host.pages.viewPager != null) {
            RecyclerView rv = (RecyclerView) host.pages.viewPager.getChildAt(0);
            if (rv != null) {
                for (int i = 0; i < rv.getChildCount(); i++) {
                    applyToImageTree(rv.getChildAt(i), action);
                }
            }
        }
        if (host.pages.pageList != null) {
            for (int i = 0; i < host.pages.pageList.getChildCount(); i++) {
                applyToImageTree(host.pages.pageList.getChildAt(i), action);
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

    void toggleFullscreen() {
        fullscreen = !fullscreen;
        if (fullscreen) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.view.WindowInsetsController controller = host.getWindow().getInsetsController();
                if (controller != null) {
                    controller.hide(android.view.WindowInsets.Type.statusBars()
                            | android.view.WindowInsets.Type.navigationBars());
                    controller.setSystemBarsBehavior(
                            android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } else {
                host.getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.view.WindowInsetsController controller = host.getWindow().getInsetsController();
            if (controller != null) {
                controller.show(android.view.WindowInsets.Type.statusBars()
                        | android.view.WindowInsets.Type.navigationBars());
            }
        } else {
            host.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        }
    }
}
