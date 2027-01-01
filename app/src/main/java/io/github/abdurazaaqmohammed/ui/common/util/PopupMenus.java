package io.github.abdurazaaqmohammed.ui.common.util;

import android.os.Build;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.GestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ImageView;
import android.widget.ListAdapter;
import android.widget.ListView;
import android.widget.PopupMenu;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.appcompat.view.menu.ActionMenuItemView;
import androidx.appcompat.view.menu.MenuPopupHelper;
import androidx.appcompat.view.menu.MenuPresenter;
import androidx.appcompat.widget.ActionMenuView;
import androidx.appcompat.widget.Toolbar;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/**
 * PopupMenu and Toolbar overflow helpers. Extracted from MainActivity.forceShowIcons.
 */
public final class PopupMenus {

    private PopupMenus() {
    }

    /**
     * Shows an anchored menu using the anchor's applied theme and the shared popup overlay.
     * Populate the menu before showing so icons can use the existing on-surface tint policy.
     * The returned popup retains normal dismissal and drag-to-open APIs; toolbar hooks are separate.
     */
    @NonNull
    public static androidx.appcompat.widget.PopupMenu show(
            @NonNull View anchor, @NonNull Consumer<Menu> populate,
            @NonNull androidx.appcompat.widget.PopupMenu.OnMenuItemClickListener onItemClick) {
        ContextThemeWrapper context = new ContextThemeWrapper(anchor.getContext(),
                R.style.AppTheme_PopupOverlay);
        androidx.appcompat.widget.PopupMenu popup =
                new androidx.appcompat.widget.PopupMenu(context, anchor);
        populate.accept(popup.getMenu());
        ThemeRegistry.tintMenuIcons(context, popup.getMenu());
        popup.setForceShowIcon(true);
        popup.setOnMenuItemClickListener(onItemClick);
        popup.show();
        return popup;
    }

    public static void forceShowIcons(PopupMenu popupMenu) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            popupMenu.setForceShowIcon(true);
            return;
        }
        try {
            Field field = popupMenu.getClass().getDeclaredField("mPopup");
            field.setAccessible(true);
            Object menuPopupHelper = field.get(popupMenu);
            Method setForceIcons = menuPopupHelper.getClass().getDeclaredMethod("setForceShowIcon",
                    boolean.class);
            setForceIcons.invoke(menuPopupHelper, true);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Installs a long-press handler on {@code toolbar}'s overflow popup so holding the row
     * belonging to {@code targetMenuItemId} runs {@code onLongPress} instead of triggering click.
     */
    public static void installOverflowItemLongClick(@NonNull Toolbar toolbar,
                                                    int targetMenuItemId,
                                                    @NonNull Runnable onLongPress) {
        ActionMenuView menuView = findActionMenuView(toolbar);
        if (menuView == null) {
            if (!Boolean.TRUE.equals(toolbar.getTag(targetMenuItemId))) {
                toolbar.setTag(targetMenuItemId, Boolean.TRUE);
                toolbar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                    ActionMenuView amv = findActionMenuView(toolbar);
                    if (amv != null) hookOverflowButtonTouch(toolbar, amv, targetMenuItemId, onLongPress);
                });
            }
            toolbar.post(() -> {
                ActionMenuView amv = findActionMenuView(toolbar);
                if (amv != null) hookOverflowButtonTouch(toolbar, amv, targetMenuItemId, onLongPress);
            });
            return;
        }
        if (!Boolean.TRUE.equals(menuView.getTag(targetMenuItemId))) {
            menuView.setTag(targetMenuItemId, Boolean.TRUE);
            menuView.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                    hookOverflowButtonTouch(toolbar, menuView, targetMenuItemId, onLongPress));
        }
        hookOverflowButtonTouch(toolbar, menuView, targetMenuItemId, onLongPress);
    }

    /** Re-attaches the long-press listener whenever the overflow popup opens via menu key or button. */
    public static void attachOpenOverflowItemLongClick(@NonNull Toolbar toolbar,
                                                       int targetMenuItemId,
                                                       @NonNull Runnable onLongPress) {
        tryAttachOverflowPopup(toolbar, targetMenuItemId, onLongPress, 0);
    }

    /**
     * Installs a long-press listener on {@code toolbar}'s 3-dots overflow button
     * (either an explicit {@code R.id.action_more}/{@code R.id.arsc_menu_more} item
     * or AppCompat's generated overflow button inside {@link ActionMenuView}).
     */
    public static void installOverflowButtonLongClick(@NonNull Toolbar toolbar,
                                                      @NonNull Runnable onLongPress) {
        toolbar.setTag(R.id.tag_overflow_button_long_press, onLongPress);
        if (!Boolean.TRUE.equals(toolbar.getTag(R.id.tag_overflow_touch_hooked))) {
            toolbar.setTag(R.id.tag_overflow_touch_hooked, Boolean.TRUE);
            toolbar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                    attachOverflowButtonLongClick(toolbar));
        }
        toolbar.post(() -> {
            attachOverflowButtonLongClick(toolbar);
            ActionMenuView menuView = findActionMenuView(toolbar);
            if (menuView != null && !Boolean.TRUE.equals(menuView.getTag(R.id.tag_overflow_button_long_press))) {
                menuView.setTag(R.id.tag_overflow_button_long_press, Boolean.TRUE);
                menuView.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                        attachOverflowButtonLongClick(toolbar));
            }
        });
    }

    private static boolean isExplicitMoreButton(View child) {
        int id = child.getId();
        return id == R.id.action_more || id == R.id.arsc_menu_more;
    }

    private static boolean isOverflowButton(View child) {
        if (child instanceof ActionMenuItemView) return false;
        if (child.getClass().getSimpleName().contains("Overflow")) return true;
        ViewGroup.LayoutParams lp = child.getLayoutParams();
        if (lp instanceof ActionMenuView.LayoutParams) {
            Object flag = findFieldValue(lp, "isOverflowButton", null);
            if (flag instanceof Boolean b) return b;
        }
        return child instanceof ImageView;
    }

    private static void attachOverflowButtonLongClick(Toolbar toolbar) {
        View.OnLongClickListener listener = v -> {
            Object tag = toolbar.getTag(R.id.tag_overflow_button_long_press);
            if (!(tag instanceof Runnable cb)) return false;
            Haptics.perform(v, Haptics.Event.LONG_PRESS);
            cb.run();
            return true;
        };
        int[] explicitIds = {R.id.action_more, R.id.arsc_menu_more};
        for (int explicitId : explicitIds) {
            View explicit = toolbar.findViewById(explicitId);
            if (explicit != null) {
                if (!Boolean.TRUE.equals(explicit.getTag(R.id.tag_overflow_button_long_press))) {
                    explicit.setTag(R.id.tag_overflow_button_long_press, Boolean.TRUE);
                    explicit.setOnLongClickListener(listener);
                }
            }
        }
        ActionMenuView menuView = findActionMenuView(toolbar);
        if (menuView == null) return;
        for (int i = 0; i < menuView.getChildCount(); i++) {
            View child = menuView.getChildAt(i);
            if (!isOverflowButton(child)) continue;
            if (!Boolean.TRUE.equals(child.getTag(R.id.tag_overflow_touch_hooked))) {
                // Clear AppCompat ForwardingListener so long-pressing ⋮ fires
                // OnLongClickListener instead of popping open the menu on hold;
                // normal taps still go through OverflowMenuButton.performClick().
                child.setOnTouchListener(null);
                child.setTag(R.id.tag_overflow_touch_hooked, Boolean.TRUE);
            }
            if (!Boolean.TRUE.equals(child.getTag(R.id.tag_overflow_button_long_press))) {
                child.setTag(R.id.tag_overflow_button_long_press, Boolean.TRUE);
                child.setOnLongClickListener(listener);
            }
        }
    }

    private static void hookOverflowButtonTouch(Toolbar toolbar,
                                                ActionMenuView menuView,
                                                int targetMenuItemId,
                                                Runnable onLongPress) {
        for (int i = 0; i < menuView.getChildCount(); i++) {
            View child = menuView.getChildAt(i);
            if (!isOverflowButton(child) && !isExplicitMoreButton(child)) continue;
            if (Boolean.TRUE.equals(child.getTag(targetMenuItemId))) continue;
            child.setTag(targetMenuItemId, Boolean.TRUE);
            if (isExplicitMoreButton(child)) {
                GestureDetector detector = new GestureDetector(child.getContext(), new GestureDetector.SimpleOnGestureListener() {
                    @Override public boolean onDown(MotionEvent event) { return true; }
                    @Override public boolean onSingleTapUp(MotionEvent event) {
                        child.performClick();
                        toolbar.post(() -> tryAttachOverflowPopup(toolbar, targetMenuItemId, onLongPress, 0));
                        return true;
                    }
                    @Override public void onLongPress(MotionEvent event) {
                        Object callback = toolbar.getTag(R.id.tag_overflow_button_long_press);
                        if (callback instanceof Runnable action) action.run();
                    }
                });
                // Consume the full gesture before AppCompat forwards the submenu touch.
                child.setOnTouchListener((view, event) -> { detector.onTouchEvent(event); return true; });
                continue;
            }
            child.setTag(R.id.tag_overflow_touch_hooked, Boolean.TRUE);
            child.setOnTouchListener((v, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN
                        || event.getActionMasked() == MotionEvent.ACTION_UP) {
                    toolbar.post(() -> tryAttachOverflowPopup(toolbar, targetMenuItemId, onLongPress, 0));
                }
                return false;
            });
        }
    }

    @Nullable
    private static ActionMenuView findActionMenuView(Toolbar toolbar) {
        for (int i = 0; i < toolbar.getChildCount(); i++) {
            View child = toolbar.getChildAt(i);
            if (child instanceof ActionMenuView amv) return amv;
        }
        return null;
    }

    private static void tryAttachOverflowPopup(Toolbar toolbar,
                                               int targetMenuItemId,
                                               Runnable onLongPress,
                                               int attempt) {
        if (!toolbar.isAttachedToWindow()) return;
        ListView listView = findOverflowListView(toolbar);
        if (listView == null) {
            if (attempt < 5) {
                toolbar.postDelayed(() ->
                        tryAttachOverflowPopup(toolbar, targetMenuItemId, onLongPress, attempt + 1), 25L);
            }
            return;
        }
        if (Boolean.TRUE.equals(listView.getTag(targetMenuItemId))) return;
        listView.setTag(targetMenuItemId, Boolean.TRUE);
        final AdapterView.OnItemLongClickListener existing = listView.getOnItemLongClickListener();
        listView.setOnItemLongClickListener((parent, view, position, id) -> {
            ListAdapter adapter = parent != null && parent.getAdapter() instanceof ListAdapter la ? la : null;
            Object entry = adapter != null && position >= 0 && position < adapter.getCount()
                    ? adapter.getItem(position) : null;
            if (entry instanceof MenuItem menuItem && menuItem.getItemId() == targetMenuItemId) {
                Haptics.perform(view, Haptics.Event.LONG_PRESS);
                toolbar.dismissPopupMenus();
                onLongPress.run();
                return true;
            }
            return existing != null && existing.onItemLongClick(parent, view, position, id);
        });
    }

    @Nullable
    private static ListView findOverflowListView(Toolbar toolbar) {
        ActionMenuView menuView = findActionMenuView(toolbar);
        if (menuView == null) return null;
        try {
            Object presenter = findFieldValue(menuView, "mPresenter", MenuPresenter.class);
            if (presenter == null) {
                presenter = findFieldByTypeName(menuView, "ActionMenuPresenter");
            }
            if (presenter == null) return null;
            MenuPopupHelper helper = findShowingMenuPopupHelper(presenter);
            if (helper == null) return null;
            Object popup = helper.getPopup();
            Method getListView = popup.getClass().getMethod("getListView");
            Object lv = getListView.invoke(popup);
            return lv instanceof ListView listView ? listView : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable
    private static MenuPopupHelper findShowingMenuPopupHelper(Object presenter) {
        String[] fieldNames = {"mOverflowPopup", "mActionButtonPopup"};
        for (String name : fieldNames) {
            Object raw = findFieldValue(presenter, name, null);
            if (raw instanceof MenuPopupHelper mph && mph.isShowing()) return mph;
        }
        for (Class<?> c = presenter.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (!MenuPopupHelper.class.isAssignableFrom(f.getType())) continue;
                try {
                    f.setAccessible(true);
                    Object raw = f.get(presenter);
                    if (raw instanceof MenuPopupHelper mph && mph.isShowing()) return mph;
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    @Nullable
    private static Object findFieldValue(Object target, String name, @Nullable Class<?> expectedType) {
        for (Class<?> c = target.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException ignored) {
            } catch (Throwable t) {
                return null;
            }
        }
        if (expectedType != null) {
            for (Class<?> c = target.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (expectedType.isAssignableFrom(f.getType())) {
                        try {
                            f.setAccessible(true);
                            return f.get(target);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
        }
        return null;
    }

    @Nullable
    private static Object findFieldByTypeName(Object target, String typeSimpleName) {
        for (Class<?> c = target.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (f.getType().getSimpleName().contains(typeSimpleName)) {
                    try {
                        f.setAccessible(true);
                        return f.get(target);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return null;
    }
}
