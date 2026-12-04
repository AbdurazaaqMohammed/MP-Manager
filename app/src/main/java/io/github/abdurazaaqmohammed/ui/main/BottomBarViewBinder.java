package io.github.abdurazaaqmohammed.ui.main;

import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.core.widget.ImageViewCompat;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems.Item;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts.ButtonId;
import io.github.abdurazaaqmohammed.feature.files.BottomBarButtonCatalog;
import io.github.abdurazaaqmohammed.feature.files.BottomBarFileActionExecutor;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Lays out the configurable primary bottom bar.
 *
 * <p>The five classic navigation views stay inflated from XML (with their
 * existing listeners and long-press shortcuts intact); this binder only
 * reorders, hides or re-adds them and appends generated buttons for file
 * actions. The bar scrolls horizontally when more than five buttons are
 * configured, while each button keeps at least a 48dp touch width.</p>
 */
public final class BottomBarViewBinder {

    /**
     * Re-applies selection helpers after this binder rebuilds the row, so a
     * refresh during multi-select keeps their slots (and the scroll offset).
     */
    public interface SelectionOverlay {
        void reapply(LinearLayout bar);
    }

    private static final int MIN_TOUCH_DP = 48;
    private static final int BUTTON_HEIGHT_DP = 44;
    private static final int SIDE_PADDING_DP = 24;

    private final MainActivity activity;
    private final Map<ButtonId, View> navViews = new EnumMap<>(ButtonId.class);
    private final Map<String, ImageView> extraViews = new HashMap<>();
    private int bindGeneration;

    public BottomBarViewBinder(MainActivity activity) {
        this.activity = activity;
    }

    public void bind() {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        LinearLayout bar = activity.findViewById(R.id.bottomBar);
        if (bar == null) return;
        final int generation = ++bindGeneration;

        List<Item> items = BottomBarButtonCatalog.load(activity);
        if (items.isEmpty()) items = BottomBarItems.defaults();

        // Cache every classic view before detaching anything so a button that is
        // configured out now can be re-added later without losing its listeners.
        for (ButtonId button : ButtonId.values()) navView(button);

        float density = activity.getResources().getDisplayMetrics().density;
        View scroll = activity.findViewById(R.id.bottomBarScroll);
        final int savedScrollX = scroll instanceof HorizontalScrollView barScroll
                ? barScroll.getScrollX() : 0;
        int windowWidth = scroll != null && scroll.getWidth() > 0
                ? scroll.getWidth()
                : activity.getResources().getDisplayMetrics().widthPixels;
        int available = windowWidth - dp(SIDE_PADDING_DP, density);
        int cellWidth = Math.max(dp(MIN_TOUCH_DP, density),
                available / Math.max(5, items.size()));
        int height = dp(BUTTON_HEIGHT_DP, density);

        List<View> ordered = new ArrayList<>(items.size());
        Set<String> used = new HashSet<>();
        for (Item item : items) {
            View view = item.isNav() ? navView(item) : extraView(item);
            if (view == null) continue;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cellWidth, height);
            view.setLayoutParams(lp);
            view.setVisibility(View.VISIBLE);
            view.setOnTouchListener(activity.bottomBarTouchListener());
            ordered.add(view);
            if (!item.isNav()) used.add(item.rawValue());
        }
        extraViews.keySet().removeIf(key -> !used.contains(key));

        bar.removeAllViews();
        bar.setGravity(Gravity.CENTER);
        for (View view : ordered) bar.addView(view);

        // Keep removed classic views attached but collapsed: startup wiring and
        // findViewById must still reach them, and re-adding them later keeps
        // their click/long-press listeners.
        for (ButtonId button : ButtonId.values()) {
            View view = navViews.get(button);
            if (view == null || view.getParent() != null) continue;
            view.setLayoutParams(new LinearLayout.LayoutParams(0, 0));
            view.setVisibility(View.GONE);
            bar.addView(view);
        }

        // Re-attach multi-select helpers to their slots before the next layout
        // pass; their widths are unchanged, so this cannot move any button.
        Object overlay = bar.getTag(R.id.bottomBar);
        if (overlay instanceof SelectionOverlay selection) selection.reapply(bar);

        // A rebuild must not move the user's horizontal position. Re-apply
        // after the new content has been measured as well.
        if (scroll instanceof HorizontalScrollView) {
            final HorizontalScrollView scrollView = (HorizontalScrollView) scroll;
            if (savedScrollX > 0) {
                scrollView.scrollTo(savedScrollX, 0);
                // Rebuilt children trigger a new layout; the immediate call
                // above can clamp before that. Restore once global layout is
                // done, then drop the listener.
                final ViewTreeObserver observer = scrollView.getViewTreeObserver();
                observer.addOnGlobalLayoutListener(
                        new ViewTreeObserver.OnGlobalLayoutListener() {
                            @Override public void onGlobalLayout() {
                                observer.removeOnGlobalLayoutListener(this);
                                if (generation != bindGeneration) return;
                                scrollView.scrollTo(savedScrollX, 0);
                            }
                        });
                scrollView.post(() -> {
                    if (generation != bindGeneration) return;
                    scrollView.scrollTo(savedScrollX, 0);
                });
            }
        }
    }

    private View navView(Item item) {
        ButtonId button = BottomBarItems.navButton(item.id());
        return button == null ? null : navView(button);
    }

    private View navView(ButtonId button) {
        View cached = navViews.get(button);
        if (cached == null) {
            cached = activity.findViewById(navViewId(button));
            if (cached != null) navViews.put(button, cached);
        }
        return cached;
    }

    private ImageView extraView(Item item) {
        ImageView cached = extraViews.get(item.rawValue());
        if (cached != null) {
            cached.setImageResource(BottomBarButtonCatalog.iconForItem(activity, item));
            cached.setContentDescription(BottomBarButtonCatalog.titleForItem(activity, item));
            return cached;
        }

        ImageView view = new ImageView(activity);
        view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        view.setPadding(dp(8, density()), dp(8, density()), dp(8, density()), dp(8, density()));
        view.setBackgroundResource(selectableBorderless());
        view.setImageResource(BottomBarButtonCatalog.iconForItem(activity, item));
        view.setContentDescription(BottomBarButtonCatalog.titleForItem(activity, item));
        tintOnSurface(view);
        view.setOnClickListener(v -> executeExtraItem(item));
        view.setOnLongClickListener(v -> {
            activity.showMsgOnLongPress(v);
            return true;
        });
        view.setOnTouchListener(activity.bottomBarTouchListener());
        extraViews.put(item.rawValue(), view);
        return view;
    }

    private void executeExtraItem(Item item) {
        switch (item.kind()) {
            case FILE -> BottomBarFileActionExecutor.execute(activity, item.id());
            case RIGHT -> {
                if (!activity.getRightMenu().executeAction(item.id())) {
                    Extensions.showMessage(activity, R.string.shortcut_action_unavailable);
                }
            }
            case LEFT -> {
                if (!activity.getSidebar().executeShortcut(item.id())) {
                    Extensions.showMessage(activity, R.string.shortcut_action_unavailable);
                }
            }
            default -> {}
        }
    }

    private void tintOnSurface(ImageView view) {
        TypedValue value = new TypedValue();
        activity.getTheme().resolveAttribute(
                com.google.android.material.R.attr.colorOnSurface, value, true);
        ImageViewCompat.setImageTintList(view, ColorStateList.valueOf(value.data));
    }

    private int selectableBorderless() {
        TypedValue value = new TypedValue();
        activity.getTheme().resolveAttribute(
                android.R.attr.selectableItemBackgroundBorderless, value, true);
        return value.resourceId;
    }

    private float density() {
        return activity.getResources().getDisplayMetrics().density;
    }

    private static int dp(int value, float density) {
        return (int) (value * density + 0.5f);
    }

    private static int navViewId(ButtonId button) {
        return switch (button) {
            case BACK -> R.id.backButton;
            case FORWARD -> R.id.forwardButton;
            case ADD -> R.id.addButton;
            case SYNC -> R.id.syncPaneButton;
            case UP -> R.id.upButton;
        };
    }
}
