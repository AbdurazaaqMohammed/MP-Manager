package io.github.abdurazaaqmohammed.ui.editor.arsc;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;

import java.io.File;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.ApkEditorSwitchTargets;
import io.github.abdurazaaqmohammed.ui.apk.ApkEditorSwitcher;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.util.ToolbarTitlePopup;
import io.github.abdurazaaqmohammed.ui.common.views.MyDrawerLayout;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Owns the ARSC text editor drawer, companion DEX row, and toolbar title popup. */
final class ArscTextDrawerHelper {

    private final BaseActivity activity;
    private final MaterialToolbar toolbar;
    private final MyDrawerLayout drawerLayout;
    private final LinearLayout drawerPanel;
    private final MaterialToolbar drawerToolbar;
    private final ApkEditorSwitcher.DrawerSwitchRow dexRow;
    private final ApkEditorSwitcher.DrawerSwitchRow arscRow;
    private final ToolbarTitlePopup titlePopup;
    private ApkEditorSwitchTargets.Target dexSwitchTarget;

    private ArscTextDrawerHelper(BaseActivity activity, MaterialToolbar toolbar, View mainContent,
                                 Intent launchIntent, File arscFile, File apkFile,
                                 BooleanSupplier textReady, Runnable showLoading,
                                 Runnable onArscRowClick) {
        this.activity = activity;
        this.toolbar = toolbar;
        int onSurface = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int surfaceColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorSurface, Color.WHITE);
        int selectedBg = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorSecondaryContainer, surfaceColor);
        int selectedColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorPrimary, onSurface);

        Drawable nav = ContextCompat.getDrawable(activity, R.drawable.baseline_menu_24);
        if (nav != null) {
            Drawable wrapped = DrawableCompat.wrap(nav.mutate());
            DrawableCompat.setTint(wrapped, onSurface);
            toolbar.setNavigationIcon(wrapped);
        }
        titlePopup = ToolbarTitlePopup.attach(activity, toolbar, toolbar::getTitle);

        drawerLayout = new MyDrawerLayout(activity);
        toolbar.setNavigationOnClickListener(v -> drawerLayout.openDrawer(GravityCompat.START));
        drawerLayout.addView(mainContent, new DrawerLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        drawerPanel = new LinearLayout(activity);
        drawerPanel.setOrientation(LinearLayout.VERTICAL);
        drawerPanel.setBackgroundColor(surfaceColor);
        drawerPanel.setClickable(true);
        DrawerLayout.LayoutParams drawerLp = new DrawerLayout.LayoutParams(
                dp(280), ViewGroup.LayoutParams.MATCH_PARENT);
        drawerLp.gravity = GravityCompat.START;

        drawerToolbar = new MaterialToolbar(activity);
        drawerToolbar.setBackgroundColor(surfaceColor);
        drawerToolbar.setTitle(R.string.arsc_editor_plus);
        TypedValue actionBarTv = new TypedValue();
        int actionBarHeight = activity.getTheme().resolveAttribute(
                android.R.attr.actionBarSize, actionBarTv, true)
                ? TypedValue.complexToDimensionPixelSize(
                        actionBarTv.data, activity.getResources().getDisplayMetrics())
                : dp(56);
        drawerPanel.addView(drawerToolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, actionBarHeight));

        dexRow = ApkEditorSwitcher.buildDrawerSwitchRow(
                activity, R.string.dex_editor_plus, onSurface, surfaceColor);
        dexRow.root.setVisibility(View.GONE);
        dexRow.root.setOnClickListener(v -> {
            if (dexSwitchTarget == null) return;
            if (!textReady.getAsBoolean()) {
                showLoading.run();
                return;
            }
            drawerLayout.closeDrawer(GravityCompat.START);
            ApkEditorSwitcher.switchArscToDex(activity, dexSwitchTarget);
        });
        drawerPanel.addView(dexRow.root, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        arscRow = ApkEditorSwitcher.buildDrawerSwitchRow(
                activity, R.string.arsc_editor_plus, selectedColor, selectedBg);
        arscRow.root.setOnClickListener(v -> {
            drawerLayout.closeDrawer(GravityCompat.START);
            onArscRowClick.run();
        });
        drawerPanel.addView(arscRow.root, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        drawerLayout.addView(drawerPanel, drawerLp);
        applyThemeColors();

        AppExecutors.io().execute(() -> {
            ApkEditorSwitchTargets.Target target = ApkEditorSwitcher.resolveDexFromArsc(
                    launchIntent, arscFile, apkFile);
            if (target != null) {
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    dexSwitchTarget = target;
                    drawerToolbar.setTitle(target.displayName);
                    dexRow.root.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    static ArscTextDrawerHelper attach(BaseActivity activity, MaterialToolbar toolbar,
                                       View mainContent, Intent launchIntent,
                                       File arscFile, File apkFile,
                                       BooleanSupplier textReady, Runnable showLoading,
                                       Runnable onArscRowClick) {
        return new ArscTextDrawerHelper(activity, toolbar, mainContent, launchIntent,
                arscFile, apkFile, textReady, showLoading, onArscRowClick);
    }

    View rootView() {
        return drawerLayout;
    }

    boolean closeDrawerIfOpen() {
        if (!drawerLayout.isDrawerOpen(GravityCompat.START)) return false;
        drawerLayout.closeDrawer(GravityCompat.START);
        return true;
    }

    void onThemeChanged() {
        applyThemeColors();
        titlePopup.dismiss();
    }

    void dismissTitlePopup() {
        titlePopup.dismiss();
    }

    private void applyThemeColors() {
        int onSurface = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int surfaceColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorSurface, Color.WHITE);
        int selectedBg = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorSecondaryContainer, surfaceColor);
        int selectedColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorPrimary, onSurface);
        if (toolbar != null && toolbar.getNavigationIcon() != null) {
            Drawable wrapped = DrawableCompat.wrap(toolbar.getNavigationIcon().mutate());
            DrawableCompat.setTint(wrapped, onSurface);
            toolbar.setNavigationIcon(wrapped);
        }
        drawerPanel.setBackgroundColor(surfaceColor);
        drawerToolbar.setBackgroundColor(surfaceColor);
        drawerToolbar.setTitleTextColor(onSurface);
        dexRow.root.setBackgroundColor(surfaceColor);
        dexRow.title.setTextColor(onSurface);
        dexRow.icon.setImageTintList(ColorStateList.valueOf(onSurface));
        arscRow.root.setBackgroundColor(selectedBg);
        arscRow.title.setTextColor(selectedColor);
        arscRow.icon.setImageTintList(ColorStateList.valueOf(selectedColor));
    }

    private int dp(int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density);
    }
}
