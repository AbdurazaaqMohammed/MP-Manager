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
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarButtonId;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItem;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarKind;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarOverflowMode;
import io.github.abdurazaaqmohammed.feature.files.BottomBarButtonCatalog;
import io.github.abdurazaaqmohammed.feature.files.BottomBarButtonCatalog.BarScope;
import io.github.abdurazaaqmohammed.feature.files.BottomBarFileActionExecutor;
import io.github.abdurazaaqmohammed.feature.files.BottomBarShortcutExecutor;
import io.github.abdurazaaqmohammed.feature.files.MultiSelectController;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

/**
 * Lays out the active bottom bar independently for normal mode and selection mode,
 * honoring user button lists, per-button short/long press bindings, and >5 overflow
 * layouts (horizontal scroll, two rows, or shrink to fit).
 */
public final class BottomBarViewBinder {

    private static final int MIN_TOUCH_DP = 48;
    private static final int SHRINK_MIN_TOUCH_DP = 24;
    private static final int BUTTON_HEIGHT_DP = 44;
    private static final int DEFAULT_ROW_SIDE_PAD_DP = 12;
    private static final int COMPACT_ROW_SIDE_PAD_DP = 4;
    private static final int DEFAULT_ICON_PAD_DP = 8;
    private static final int COMPACT_ICON_PAD_DP = 4;

    private final MainActivity activity;
    private final Map<BottomBarButtonId, View> navViews = new EnumMap<>(BottomBarButtonId.class);
    private final Map<String, ImageView> dynamicViews = new HashMap<>();
    private int bindGeneration;

    public BottomBarViewBinder(MainActivity activity) {
        this.activity = activity;
    }

    private void feedback(CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(activity.getString(resId));
    }

    public void bind() {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        LinearLayout bar = activity.findViewById(R.id.bottomBar);
        if (bar == null) return;
        LinearLayout extraRow = activity.findViewById(R.id.bottomBarExtraRow);
        View scroll = activity.findViewById(R.id.bottomBarScroll);
        final int generation = ++bindGeneration;

        BarScope scope = activity.isSelectionModeActive() ? BarScope.SELECTION : BarScope.NORMAL;
        List<BottomBarItem> items = ServiceLocator.get().bottomBarItems().load(scope == BarScope.SELECTION);
        BottomBarOverflowMode overflow = ServiceLocator.get().bottomBarItems().loadOverflowMode();

        // Cache every classic nav view so detached buttons keep listeners and findViewById targets.
        for (BottomBarButtonId button : BottomBarButtonId.values()) navView(button);

        float density = activity.getResources().getDisplayMetrics().density;
        final int savedScrollX = scroll instanceof HorizontalScrollView barScroll
                ? barScroll.getScrollX() : 0;
        int windowWidth = scroll != null && scroll.getWidth() > 0
                ? scroll.getWidth()
                : activity.getResources().getDisplayMetrics().widthPixels;

        boolean shrinkDense = overflow == BottomBarOverflowMode.SHRINK && items.size() > 6;
        int sidePadPx = dp(shrinkDense ? COMPACT_ROW_SIDE_PAD_DP : DEFAULT_ROW_SIDE_PAD_DP, density);
        int topBotPadPx = dp(4, density);
        bar.setPadding(sidePadPx, topBotPadPx, sidePadPx, topBotPadPx);
        if (extraRow != null) {
            extraRow.setPadding(sidePadPx, topBotPadPx, sidePadPx, dp(2, density));
        }

        int availableWidth = Math.max(0, windowWidth - sidePadPx * 2);
        boolean twoRows = overflow.usesTwoRows(items.size()) && extraRow != null;
        int bottomCount = overflow.bottomRowCount(items.size());
        int cellWidth = overflow.cellWidthPx(
                availableWidth,
                bottomCount,
                dp(MIN_TOUCH_DP, density),
                dp(SHRINK_MIN_TOUCH_DP, density)
        );
        int height = dp(BUTTON_HEIGHT_DP, density);
        int iconPadPx = dp(shrinkDense ? COMPACT_ICON_PAD_DP : DEFAULT_ICON_PAD_DP, density);

        List<View> bottomViews = new ArrayList<>(bottomCount);
        List<View> topViews = new ArrayList<>(Math.max(0, items.size() - bottomCount));
        Set<String> usedKeys = new HashSet<>();
        MultiSelectController selection = activity.getMultiSelectController();
        boolean rotationTargetBound = false;

        for (int i = 0; i < items.size(); i++) {
            BottomBarItem item = items.get(i);
            View view = resolveView(scope, item, usedKeys, iconPadPx);
            if (view == null) continue;
            view.setLayoutParams(new LinearLayout.LayoutParams(cellWidth, height));
            view.setVisibility(View.VISIBLE);
            view.setOnTouchListener(activity.bottomBarTouchListener());
            if (selection != null && view instanceof ImageView image) {
                if (scope == BarScope.NORMAL && item.isNav()
                        && ServiceLocator.get().bottomBarItems().navButton(item.id()) == BottomBarButtonId.ADD) {
                    selection.bindAddRotation(image, 0);
                    rotationTargetBound = true;
                } else if (scope == BarScope.SELECTION && item.kind() == BottomBarKind.SEL
                        && "exit".equals(item.id())) {
                    selection.bindAddRotation(
                            image, MultiSelectController.ADD_ROTATION_MAX_LEVEL);
                    rotationTargetBound = true;
                }
            }
            if (twoRows && i >= bottomCount) {
                topViews.add(view);
            } else {
                bottomViews.add(view);
            }
        }
        if (selection != null && !rotationTargetBound) selection.resetAddRotation();
        dynamicViews.keySet().removeIf(key -> !usedKeys.contains(key));

        if (extraRow != null) {
            extraRow.removeAllViews();
        }
        bar.removeAllViews();

        if (extraRow != null) {
            if (twoRows && !topViews.isEmpty()) {
                extraRow.setGravity(Gravity.CENTER);
                for (View v : topViews) extraRow.addView(v);
                extraRow.setVisibility(View.VISIBLE);
            } else {
                extraRow.setVisibility(View.GONE);
            }
        }

        bar.setGravity(Gravity.CENTER);
        for (View view : bottomViews) bar.addView(view);

        // Keep unused classic XML views attached (0x0 GONE) so findViewById & nav state updates stay intact.
        for (BottomBarButtonId button : BottomBarButtonId.values()) {
            View view = navViews.get(button);
            if (view == null || view.getParent() != null) continue;
            view.setLayoutParams(new LinearLayout.LayoutParams(0, 0));
            view.setVisibility(View.GONE);
            bar.addView(view);
        }

        if (scroll instanceof HorizontalScrollView scrollView) {
            final int targetScrollX = overflow == BottomBarOverflowMode.SCROLL ? savedScrollX : 0;
            scrollView.scrollTo(targetScrollX, 0);
            if (targetScrollX > 0) {
                final ViewTreeObserver observer = scrollView.getViewTreeObserver();
                observer.addOnGlobalLayoutListener(
                        new ViewTreeObserver.OnGlobalLayoutListener() {
                            @Override
                            public void onGlobalLayout() {
                                observer.removeOnGlobalLayoutListener(this);
                                if (generation != bindGeneration) return;
                                scrollView.scrollTo(targetScrollX, 0);
                            }
                        });
                scrollView.post(() -> {
                    if (generation != bindGeneration) return;
                    scrollView.scrollTo(targetScrollX, 0);
                });
            }
        }
    }

    private View resolveView(BarScope scope, BottomBarItem item, Set<String> usedKeys, int iconPadPx) {
        if (scope == BarScope.NORMAL && item.isNav()) {
            View nav = navView(item);
            if (nav != null) {
                nav.setPadding(iconPadPx, iconPadPx, iconPadPx, iconPadPx);
            }
            return nav;
        }
        String cacheKey = scope.name() + ":" + item.rawValue();
        usedKeys.add(cacheKey);
        return dynamicView(cacheKey, scope, item, iconPadPx);
    }

    private View navView(BottomBarItem item) {
        BottomBarButtonId button = ServiceLocator.get().bottomBarItems().navButton(item.id());
        return button == null ? null : navView(button);
    }

    private View navView(BottomBarButtonId button) {
        View cached = navViews.get(button);
        if (cached == null) {
            cached = activity.findViewById(navViewId(button));
            if (cached != null) navViews.put(button, cached);
        }
        return cached;
    }

    private ImageView dynamicView(String cacheKey, BarScope scope, BottomBarItem item, int iconPadPx) {
        ImageView view = dynamicViews.get(cacheKey);
        if (view == null) {
            view = new ImageView(activity);
            view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            view.setBackgroundResource(selectableBorderless());
            dynamicViews.put(cacheKey, view);
        }
        view.setPadding(iconPadPx, iconPadPx, iconPadPx, iconPadPx);
        view.setImageResource(BottomBarButtonCatalog.iconForItem(activity, item));
        view.setContentDescription(BottomBarButtonCatalog.titleForItem(activity, item));
        tintOnSurface(view);

        view.setOnClickListener(v -> executeTap(scope, item));
        view.setOnLongClickListener(v -> executeLongPress(scope, item, v));
        view.setOnTouchListener(activity.bottomBarTouchListener());
        return view;
    }

    private void executeTap(BarScope scope, BottomBarItem item) {
        if (scope == BarScope.SELECTION) {
            MultiSelectController ms = activity.getMultiSelectController();
            if (item.kind() == BottomBarKind.SEL) {
                if (ms != null) ms.executeSelectionAction(item.id());
            } else if (item.kind() == BottomBarKind.FILE) {
                BottomBarFileActionExecutor.execute(activity, item.id());
            }
            return;
        }
        switch (item.kind()) {
            case FILE -> BottomBarFileActionExecutor.execute(activity, item.id());
            case RIGHT -> {
                if (!activity.getRightMenu().executeAction(item.id())) {
                    feedback(R.string.shortcut_action_unavailable);
                }
            }
            case LEFT -> {
                if (!activity.getSidebar().executeShortcut(item.id())) {
                    feedback(R.string.shortcut_action_unavailable);
                }
            }
            default -> {}
        }
    }

    private boolean executeLongPress(BarScope scope, BottomBarItem item, View v) {
        if (scope == BarScope.SELECTION) {
            if (BottomBarShortcutExecutor.handleSelectionLongPress(
                    activity, v, item, activity.getMultiSelectController())) {
                return true;
            }
            return activity.showMsgOnLongPress(v);
        }
        if (BottomBarShortcutExecutor.handleNormalItemLongPress(activity, v, item)) {
            return true;
        }
        return activity.showMsgOnLongPress(v);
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

    private static int dp(int value, float density) {
        return (int) (value * density + 0.5f);
    }

    private static int navViewId(BottomBarButtonId button) {
        return switch (button) {
            case BACK -> R.id.backButton;
            case FORWARD -> R.id.forwardButton;
            case ADD -> R.id.addButton;
            case SYNC -> R.id.syncPaneButton;
            case UP -> R.id.upButton;
        };
    }
}
