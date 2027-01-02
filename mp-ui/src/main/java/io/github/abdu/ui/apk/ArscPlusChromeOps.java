// ArscEditorPlusActivity toolbar, pager and drawer shell. Bodies move verbatim from ArscEditorPlusActivity.
package io.github.abdu.ui.apk;

import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import io.github.abdu.feature.apk.ApkEditorSwitchTargets;
import io.github.abdu.ui.apk.translation.TranslationExportDialog;
import io.github.abdu.ui.common.util.PopupMenus;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdu.ui.common.views.MyDrawerLayout;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.util.Arrays;

public final class ArscPlusChromeOps {

    private ArscPlusChromeOps() {
    }

    public static void buildShell(ArscEditorPlusActivity host, String fileName) {
        FrameLayout root = new FrameLayout(host);
        LinearLayout main = new LinearLayout(host);
        main.setOrientation(LinearLayout.VERTICAL);
        host.toolbar = new MaterialToolbar(host);
        host.toolbar.setTitle(modeTitle(host));
        host.toolbar.setSubtitle(fileName);
        host.toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        host.toolbar.setNavigationOnClickListener(v -> host.onBackPressed());
        Menu menu = host.toolbar.getMenu();
        menu.add(0, R.id.arsc_menu_save, 0, "Save").setIcon(R.drawable.save_24px).setShowAsAction(1);
        menu.add(0, R.id.arsc_menu_more, 0, "More").setIcon(R.drawable.baseline_more_vert_24).setShowAsAction(1);
        host.toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.arsc_menu_save) {
                ArscPlusDocLifecycleOps.saveNow(host);
                return true;
            }
            ArscPlusDocLifecycleOps.showMainMenu(host);
            return true;
        });
        PopupMenus.installOverflowButtonLongClick(host.toolbar, () -> ArscPlusDocLifecycleOps.minimizeThis(host));
        main.addView(host.toolbar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        host.tabs = new TabLayout(host);
        main.addView(host.tabs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        host.explorerPage = ArscPlusSearchPageOps.buildExplorerPage(host);
        host.historyPage = ArscPlusSearchPageOps.buildHistoryPage(host);
        host.searchPage = ArscPlusSearchPageOps.buildSearchPage(host);
        host.stringsPage = ArscPlusStringsPageOps.buildStringsPage(host);
        host.pager = new ViewPager2(host);
        host.pager.setOffscreenPageLimit(3);
        host.pager.setAdapter(new ArscEditorPlusActivity.PagesAdapter(Arrays.asList(host.explorerPage, host.historyPage, host.searchPage, host.stringsPage)));
        main.addView(host.pager, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        String[] titles = {host.getString(R.string.explorer), host.getString(R.string.history_tab), host.getString(R.string.search_tab), host.getString(R.string.strings_tab)};
        new TabLayoutMediator(host.tabs, host.pager, (tab, position) -> tab.setText(titles[position])).attach();
        host.batchBar = new LinearLayout(host);
        host.batchBar.setOrientation(LinearLayout.HORIZONTAL);
        host.batchBar.setGravity(Gravity.CENTER_VERTICAL);
        int pad = ArscPlusFeedbackOps.dp(host, 8);
        host.batchBar.setPadding(pad, pad, pad, pad);
        host.batchBar.setVisibility(View.GONE);
        MaterialButton batchCancel = UiButtons.createIcon(
                host, R.drawable.ic_close, android.R.string.cancel);
        batchCancel.setOnClickListener(v -> ArscPlusBatchOps.exitBatchMode(host));
        MaterialButton batchSelect = UiButtons.createIcon(
                host, R.drawable.baseline_select_all_24, R.string.menu_select_all);
        batchSelect.setOnClickListener(v -> {
            host.explorerAdapter.selectAll(true);
            ArscPlusBatchOps.updateBatchLabel(host);
        });
        host.batchLabel = new TextView(host);
        host.batchLabel.setTextSize(14);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        labelParams.leftMargin = pad;
        MaterialButton batchGo = UiButtons.create(
                host, R.string.save, R.drawable.baseline_check_circle_24, UiButtons.Variant.TONAL);
        UiButtons.configureCompactPill(batchGo);
        batchGo.setOnClickListener(v -> ArscPlusBatchOps.onBatchGo(host));
        host.batchBar.addView(batchCancel);
        host.batchBar.addView(batchSelect);
        host.batchBar.addView(host.batchLabel, labelParams);
        host.batchBar.addView(batchGo);
        batchGo.setTag("go");
        main.addView(host.batchBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(main, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        host.drawerLayout = new MyDrawerLayout(host);
        host.drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
        host.drawerLayout.addView(root, new DrawerLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        int surfaceColor = MaterialColors.getColor(
                host, com.google.android.material.R.attr.colorSurface, Color.WHITE);
        int onSurfaceColor = MaterialColors.getColor(
                host, com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int selectedBg = MaterialColors.getColor(
                host, com.google.android.material.R.attr.colorSecondaryContainer, 0xFFD6E3F0);
        int selectedColor = MaterialColors.getColor(
                host, com.google.android.material.R.attr.colorPrimary, onSurfaceColor);

        LinearLayout drawerPanel = new LinearLayout(host);
        drawerPanel.setOrientation(LinearLayout.VERTICAL);
        drawerPanel.setBackgroundColor(surfaceColor);
        drawerPanel.setClickable(true);
        DrawerLayout.LayoutParams drawerLp = new DrawerLayout.LayoutParams(
                ArscPlusFeedbackOps.dp(host, 280), ViewGroup.LayoutParams.MATCH_PARENT);
        drawerLp.gravity = GravityCompat.START;

        host.drawerToolbar = new MaterialToolbar(host);
        host.drawerToolbar.setBackgroundColor(surfaceColor);
        host.drawerToolbar.setTitle(R.string.arsc_editor_plus);
        TypedValue tv = new TypedValue();
        int actionBarHeight = host.getTheme().resolveAttribute(android.R.attr.actionBarSize, tv, true)
                ? TypedValue.complexToDimensionPixelSize(tv.data, host.getResources().getDisplayMetrics())
                : ArscPlusFeedbackOps.dp(host, 56);
        drawerPanel.addView(host.drawerToolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, actionBarHeight));

        LinearLayout dexRow = ApkEditorSwitcher.buildDrawerSwitchRow(
                host, R.string.dex_editor_plus, onSurfaceColor, surfaceColor).root;
        dexRow.setOnClickListener(v -> {
            if (host.dexSwitchTarget == null) return;
            if (host.data == null) {
                ArscPlusFeedbackOps.feedback(host, R.string.loading);
                return;
            }
            host.drawerLayout.closeDrawer(GravityCompat.START);
            ApkEditorSwitcher.switchArscToDex(host, host.dexSwitchTarget);
        });
        drawerPanel.addView(dexRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout arscRow = ApkEditorSwitcher.buildDrawerSwitchRow(
                host, R.string.arsc_editor_plus, selectedColor, selectedBg).root;
        arscRow.setOnClickListener(v -> host.drawerLayout.closeDrawer(GravityCompat.START));
        drawerPanel.addView(arscRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        host.drawerLayout.addView(drawerPanel, drawerLp);
        host.setContentView(host.drawerLayout);
        // registerForActivityResult only works before STARTED, so build it here, never on click.
        host.translationExportDialog = new TranslationExportDialog(host);
        if (host.MODE_TRANSLATE.equals(host.mode)) host.pager.setCurrentItem(3, false);
    }

    public static void enableDexSwitchDrawer(ArscEditorPlusActivity host, ApkEditorSwitchTargets.Target target) {
        host.dexSwitchTarget = target;
        if (host.drawerLayout != null) {
            host.drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED);
        }
        if (host.drawerToolbar != null) {
            host.drawerToolbar.setTitle(target.displayName);
        }
        if (host.toolbar != null) {
            int onSurface = MaterialColors.getColor(
                    host, com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
            Drawable nav = ContextCompat.getDrawable(host, R.drawable.baseline_menu_24);
            if (nav != null) {
                Drawable wrapped = DrawableCompat.wrap(nav.mutate());
                DrawableCompat.setTint(wrapped, onSurface);
                host.toolbar.setNavigationIcon(wrapped);
            }
            host.toolbar.setNavigationOnClickListener(v -> {
                if (host.drawerLayout != null) host.drawerLayout.openDrawer(GravityCompat.START);
            });
        }
    }

    public static String modeTitle(ArscEditorPlusActivity host) {
        if (host.MODE_TRANSLATE.equals(host.mode)) return "Arsc Translation";
        if (host.MODE_EDITOR.equals(host.mode)) return "Arsc Editor";
        return "Arsc Editor plus";
    }

    public static void selectPage(ArscEditorPlusActivity host, int index) {
        if (host.pager != null) host.pager.setCurrentItem(index, false);
    }
}
