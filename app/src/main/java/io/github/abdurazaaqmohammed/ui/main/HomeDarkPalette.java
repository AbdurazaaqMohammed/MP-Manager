package io.github.abdurazaaqmohammed.ui.main;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.ImageViewCompat;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/**
 * Muted charcoal palette for the dual-pane home screen in dark mode.
 *
 * <p>This palette applies to the built-in dark appearance only. Light mode,
 * the explicit Black theme and active ThemePacks keep their own colors,
 * wallpapers and icon artwork. The palette restyles the home surfaces,
 * dividers, text and icons only. Drawers and other screens do not change.
 */
public final class HomeDarkPalette {

    public static final int TOP_BAR_BG = 0xFF3F3F3F;
    public static final int PANE_BG = 0xFF303030;
    public static final int BOTTOM_BAR_BG = 0xFF303030;
    public static final int HEADER_PATH = 0xFFD0D0D0;
    public static final int HEADER_SUBTITLE = 0xFFB9B9B9;
    public static final int HEADER_ICON = 0xFFE8E8E8;
    public static final int FILENAME = 0xFFC4C4C4;
    public static final int DATE = 0xFF888888;
    public static final int FOLDER_TILE = 0xFF4B4B4B;
    public static final int FOLDER_GLYPH = 0xFFD8D8D8;
    public static final int FILE_TILE = 0xFF4B636F;
    public static final int FILE_GLYPH = 0xFFD8DDE0;
    public static final int BOTTOM_ICON = 0xFFA3A3A3;
    public static final int BOTTOM_ICON_DISABLED = 0xFF5A5A5A;
    public static final int DIVIDER = 0xFF262626;
    public static final int ROW_SELECTED_BG = 0xFF3F3F3F;
    public static final int HINT_BG = 0xFF3A3A3A;
    public static final int EMPTY_TEXT = 0xFF888888;

    private static ColorStateList sBottomIconTint;

    private HomeDarkPalette() {
    }

    /** Pure applicability rule, kept free of Android calls for unit tests. */
    static boolean shouldApply(boolean darkTheme, String baseThemeId, boolean hasActivePack) {
        if (!darkTheme || hasActivePack) return false;
        return !BuiltInThemes.BLACK_ID.equals(baseThemeId);
    }

    /** True only for the built-in dark theme, excluding Black and every pack. */
    public static boolean appliesTo(Context context) {
        if (context == null) return false;
        return shouldApply(ThemeRegistry.isDarkTheme(context),
                ThemeRegistry.appliedBaseId(context),
                ThemePacks.active(context) != null);
    }

    /** Shared bottom-bar tint: muted gray enabled, dimmer when disabled. */
    public static ColorStateList bottomBarIconTint() {
        ColorStateList tint = sBottomIconTint;
        if (tint == null) {
            tint = new ColorStateList(
                    new int[][]{
                            new int[]{-android.R.attr.state_enabled},
                            new int[]{}
                    },
                    new int[]{BOTTOM_ICON_DISABLED, BOTTOM_ICON});
            sBottomIconTint = tint;
        }
        return tint;
    }

    /** Applies the home-only charcoal palette to the inflated home chrome. */
    public static void applyChrome(Activity activity) {
        if (activity == null || !appliesTo(activity)) return;

        View main = activity.findViewById(R.id.main);
        if (main != null) main.setBackgroundColor(PANE_BG);

        View topBar = activity.findViewById(R.id.topBar);
        View content = activity.findViewById(android.R.id.content);
        if (content != null) {
            HomeBarsBackground background = new HomeBarsBackground(topBar);
            content.setBackground(background);
            background.syncTopInset(content);
            content.addOnLayoutChangeListener(
                    (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom)
                            -> background.syncTopInset(v));
            if (topBar != null) {
                topBar.addOnLayoutChangeListener(
                        (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom)
                                -> background.syncTopInset(content));
            }
        }
        applyWindowBarBackground(activity);

        if (topBar != null) topBar.setBackgroundColor(TOP_BAR_BG);

        TextView path = activity.findViewById(R.id.currentFolderPath);
        if (path != null) path.setTextColor(HEADER_PATH);
        TextView count = activity.findViewById(R.id.folderCount);
        if (count != null) count.setTextColor(HEADER_SUBTITLE);
        tintHeaderIcon(activity.findViewById(R.id.hamburgerMenu));
        tintHeaderIcon(activity.findViewById(R.id.moreOptionsMenu));

        View divider = activity.findViewById(R.id.panesDivider);
        if (divider != null) {
            divider.setBackgroundColor(DIVIDER);
            divider.setAlpha(1f);
        }

        View bottomBar = activity.findViewById(R.id.bottomBarContainer);
        if (bottomBar != null) bottomBar.setBackgroundColor(BOTTOM_BAR_BG);

        styleSamePaneHint(activity);
        styleEmptyPane(activity.findViewById(R.id.emptyPane1));
        styleEmptyPane(activity.findViewById(R.id.emptyPane2));

        applyBottomBarTint(activity.findViewById(R.id.backButton));
        applyBottomBarTint(activity.findViewById(R.id.forwardButton));
        applyBottomBarTint(activity.findViewById(R.id.addButton));
        applyBottomBarTint(activity.findViewById(R.id.syncPaneButton));
        applyBottomBarTint(activity.findViewById(R.id.upButton));
    }

    /** Keeps the edge-to-edge system-bar colors aligned with the home chrome. */
    public static void applySystemBars(Activity activity) {
        if (activity == null || !appliesTo(activity)) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                Window window = activity.getWindow();
                window.setStatusBarColor(TOP_BAR_BG);
                window.setNavigationBarColor(BOTTOM_BAR_BG);
            }
        } catch (Exception ignored) {
        }
    }

    private static void tintHeaderIcon(View view) {
        if (view instanceof ImageView image) {
            ImageViewCompat.setImageTintList(image, ColorStateList.valueOf(HEADER_ICON));
        }
    }

    private static void applyBottomBarTint(View view) {
        if (view instanceof ImageView image) {
            ImageViewCompat.setImageTintList(image, bottomBarIconTint());
        }
    }

    private static void styleSamePaneHint(Activity activity) {
        View hint = activity.findViewById(R.id.samePaneModeHint);
        if (hint == null) return;
        hint.setBackgroundColor(HINT_BG);
        if (hint instanceof ViewGroup group && group.getChildCount() > 0
                && group.getChildAt(0) instanceof ImageView icon) {
            tintHeaderIcon(icon);
        }
        View text = activity.findViewById(R.id.samePaneModeHintText);
        if (text instanceof TextView label) label.setTextColor(HEADER_PATH);
        tintHeaderIcon(activity.findViewById(R.id.samePaneModeHintCancel));
    }

    private static void styleEmptyPane(View pane) {
        if (!(pane instanceof ViewGroup group)) return;
        group.setAlpha(1f);
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ImageView image) {
                ImageViewCompat.setImageTintList(image, ColorStateList.valueOf(EMPTY_TEXT));
            } else if (child instanceof TextView label) {
                label.setTextColor(EMPTY_TEXT);
            }
        }
    }

    /**
     * On edge-to-edge windows AppCompat's subdecor consumes the system-bar
     * insets, so the content view starts below the status bar and above the
     * navigation bar. Paint those strips through the window background so they
     * continue the top and bottom bar colors instead of the theme surface.
     */
    private static void applyWindowBarBackground(Activity activity) {
        Window window = activity.getWindow();
        if (window == null) return;
        View decor = window.getDecorView();
        if (decor == null) return;
        WindowBarBackground background = new WindowBarBackground(decor);
        window.setBackgroundDrawable(background);
        background.sync();
        decor.getViewTreeObserver().addOnGlobalLayoutListener(background::sync);
        decor.post(background::sync);
    }

    /**
     * Window background that continues the charcoal palette beneath the
     * system-bar insets: top-bar color behind the status bar, pane color in the
     * middle and bottom-bar color behind the navigation bar.
     */
    private static final class WindowBarBackground extends Drawable {
        private final Paint paint = new Paint();
        private final View decor;
        private int topInset;
        private int bottomInset;

        WindowBarBackground(View decor) {
            this.decor = decor;
            paint.setStyle(Paint.Style.FILL);
        }

        void sync() {
            int nextTop = 0;
            int nextBottom = 0;
            WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(decor);
            if (insets != null) {
                Insets system = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                        | WindowInsetsCompat.Type.displayCutout());
                nextTop = Math.max(0, system.top);
                nextBottom = Math.max(0, system.bottom);
            }
            if (nextTop != topInset || nextBottom != bottomInset) {
                topInset = nextTop;
                bottomInset = nextBottom;
                invalidateSelf();
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds == null || bounds.isEmpty()) return;
            paint.setColor(PANE_BG);
            canvas.drawRect(bounds, paint);
            if (topInset > 0) {
                paint.setColor(TOP_BAR_BG);
                canvas.drawRect(bounds.left, bounds.top, bounds.right,
                        Math.min(bounds.bottom, bounds.top + topInset), paint);
            }
            if (bottomInset > 0) {
                paint.setColor(BOTTOM_BAR_BG);
                canvas.drawRect(bounds.left, Math.max(bounds.top, bounds.bottom - bottomInset),
                        bounds.right, bounds.bottom, paint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.OPAQUE;
        }
    }

    /**
     * Paints the full content background (including the system-bar inset
     * padding applied by BaseActivity) with the top bar color behind the
     * status bar and the pane color everywhere else.
     */
    private static final class HomeBarsBackground extends Drawable {
        private final Paint paint = new Paint();
        private final View topBar;
        private int topBandHeight;

        HomeBarsBackground(View topBar) {
            this.topBar = topBar;
            paint.setStyle(Paint.Style.FILL);
        }

        void syncTopInset(View content) {
            int next = content.getPaddingTop()
                    + (topBar != null ? Math.max(0, topBar.getHeight()) : 0);
            if (next != topBandHeight) {
                topBandHeight = next;
                invalidateSelf();
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds == null || bounds.isEmpty()) return;
            paint.setColor(PANE_BG);
            canvas.drawRect(bounds, paint);
            if (topBandHeight > 0) {
                paint.setColor(TOP_BAR_BG);
                canvas.drawRect(bounds.left, bounds.top, bounds.right,
                        Math.min(bounds.bottom, bounds.top + topBandHeight), paint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.OPAQUE;
        }
    }
}
