package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.content.res.ColorStateList;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.graphics.Color;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;


/** Updates the drawer menu and the drawer home row state for the host activity. */
final class DexDrawerStateController {

    private static void setMenuItemColor(MenuItem item, int color) {
        SpannableString s = new SpannableString(item.getTitle());
        s.setSpan(new ForegroundColorSpan(color), 0, s.length(), 0);
        item.setTitle(s);
    }


    private final DexEditorActivity activity;

    DexDrawerStateController(DexEditorActivity activity) {
        this.activity = activity;
    }

    void updateDrawerMenuState() {
        Menu menu = activity.drawerToolbar.getMenu();
        int index = activity.currentTabIndex;
        int count = activity.tabs.size();

        menu.findItem(0).setEnabled(index != -1 && count > 1);
        menu.findItem(1).setEnabled(count > 0);
        menu.findItem(2).setEnabled(count > 0);

        MenuItem closeAbove = menu.findItem(3);
        closeAbove.setEnabled(index > 0);
        setMenuItemColor(closeAbove, closeAbove.isEnabled() ? activity.onSurfaceColor() : Color.GRAY);

        MenuItem closeBelow = menu.findItem(4);
        closeBelow.setEnabled(index != -1 && index < count - 1);
        setMenuItemColor(closeBelow, closeBelow.isEnabled() ? activity.onSurfaceColor() : Color.GRAY);

        // Also update other items color if needed
        setMenuItemColor(menu.findItem(0), menu.findItem(0).isEnabled() ? activity.onSurfaceColor() : Color.GRAY);
        setMenuItemColor(menu.findItem(1), menu.findItem(1).isEnabled() ? activity.onSurfaceColor() : Color.GRAY);
        setMenuItemColor(menu.findItem(2), menu.findItem(2).isEnabled() ? activity.onSurfaceColor() : Color.GRAY);
    }

    void updateDrawerHomeState() {
        if (activity.drawerDexHome == null || activity.drawerDexHomeTitle == null || activity.drawerDexHomeIcon == null) return;
        boolean isHomeSelected = activity.viewPager == null || activity.viewPager.getVisibility() != View.VISIBLE;
        int onSurface = activity.onSurfaceColor();
        int selectedColor = activity.themeColor(com.google.android.material.R.attr.colorPrimary, onSurface);
        int surface = activity.surfaceColor();
        int selectedBg = activity.themeColor(com.google.android.material.R.attr.colorSecondaryContainer, 0xFFD6E3F0);

        activity.drawerDexHomeTitle.setTextColor(isHomeSelected ? selectedColor : onSurface);
        activity.drawerDexHomeIcon.setImageTintList(ColorStateList.valueOf(isHomeSelected ? selectedColor : onSurface));
        activity.drawerDexHome.setBackgroundColor(isHomeSelected ? selectedBg : surface);

        if (activity.drawerArscSwitch != null && activity.drawerArscSwitchTitle != null && activity.drawerArscSwitchIcon != null) {
            activity.drawerArscSwitchTitle.setTextColor(onSurface);
            activity.drawerArscSwitchIcon.setImageTintList(ColorStateList.valueOf(onSurface));
            activity.drawerArscSwitch.setBackgroundColor(surface);
        }
    }
}
