package io.github.abdurazaaqmohammed.feature.files;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.navigation.NavigationBarView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.SettingsPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;

public class MainSettingsActivity extends BaseActivity {

    /** One layout per bottom-navigation tab, in menu order. */
    private static final int[] PAGE_LAYOUTS = {
            R.layout.settings_page_files,
            R.layout.settings_page_root,
            R.layout.settings_page_general,
            R.layout.settings_page_behavior,
            R.layout.settings_page_other,
    };

    /** Tab index shown on open (General, the middle tab). */
    private static final int DEFAULT_TAB = 2;

    private SettingsController controller;
    private ViewPager2 pager;
    private BottomNavigationView nav;
    private MultiRootView viewFinder;
    private final List<View> pages = new ArrayList<>();
    private final View[] inflatedPages = new View[PAGE_LAYOUTS.length];
    private final boolean[] pageAttached = new boolean[PAGE_LAYOUTS.length];
    private boolean syncingFromPager;

    private Consumer<ActivityResult> pendingExternalSetting;
    private final ActivityResultLauncher<Intent> externalSettingLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                Consumer<ActivityResult> cb = pendingExternalSetting;
                pendingExternalSetting = null;
                if (cb != null) {
                    try {
                        cb.accept(result);
                    } catch (Exception ignored) {
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Each tab owns its ScrollView; the scaffold supplies only the chrome.
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        pager = new ViewPager2(this);
        pager.setId(R.id.settingsPager);
        body.addView(pager, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        nav = new BottomNavigationView(this);
        nav.setId(R.id.settingsBottomNav);
        nav.setLabelVisibilityMode(NavigationBarView.LABEL_VISIBILITY_LABELED);
        nav.inflateMenu(R.menu.settings_bottom_nav);
        body.addView(nav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        SettingsPageScaffold scaffold = SettingsPageScaffold.bind(
                this, getString(R.string.settings), body);
        scaffold.root().setId(R.id.settingsActivityRoot);
        scaffold.actions().setVisibility(View.GONE);
        MaterialToolbar toolbar = scaffold.toolbar();
        toolbar.setId(R.id.settingsToolbar);
        toolbar.setNavigationIcon(R.drawable.ic_left_arrow_mt);
        toolbar.setNavigationIconTint(scaffold.onSurfaceColor());
        toolbar.setNavigationContentDescription(
                androidx.appcompat.R.string.abc_action_bar_up_description);
        toolbar.setNavigationOnClickListener(v -> finish());

        for (int i = 0; i < PAGE_LAYOUTS.length; i++) {
            FrameLayout placeholder = new FrameLayout(this);
            placeholder.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            pages.add(placeholder);
        }
        pager.setAdapter(new PagesAdapter());
        // Each page is one statically wired container, so no page may ever be
        // recycled and rebound: keep every container attached while inflating
        // page XML lazily (visible tab immediately, remaining tabs staggered).
        pager.setOffscreenPageLimit(PAGE_LAYOUTS.length - 1);

        String[] themeTabKeys = {"tab.files", "tab.root", "tab.general", "tab.behavior", "tab.other"};
        for (int i = 0; i < themeTabKeys.length; i++) {
            var item = nav.getMenu().getItem(i);
            item.setTitle(ThemeRegistry.packLabel(this, themeTabKeys[i], item.getTitle()));
        }
        nav.setOnItemSelectedListener(item -> {
            if (syncingFromPager) return true;
            for (int i = 0; i < nav.getMenu().size(); i++) {
                if (nav.getMenu().getItem(i).getItemId() == item.getItemId()) {
                    ensurePageAttached(i);
                    pager.setCurrentItem(i, true);
                    break;
                }
            }
            return true;
        });
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                if (position < 0 || position >= nav.getMenu().size()) return;
                ensurePageAttached(position);
                syncingFromPager = true;
                nav.getMenu().getItem(position).setChecked(true);
                syncingFromPager = false;
            }
        });

        MainActivity host = resolveHost();
        viewFinder = new MultiRootView(pages);
        controller = new SettingsController(this, host, this::launchExternalSetting);

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        // "_v2": the tab order changed once, so old saved indices are stale.
        int last = prefs.getInt("main_settings_tab_v2", DEFAULT_TAB);
        int initialTab = Math.max(0, Math.min(last, PAGE_LAYOUTS.length - 1));
        syncingFromPager = true;
        nav.getMenu().getItem(initialTab).setChecked(true);
        syncingFromPager = false;
        pager.setCurrentItem(initialTab, false);

        ensurePageAttached(initialTab);
        scheduleRemainingPages(initialTab);
    }

    private void ensurePageAttached(int index) {
        if (index < 0 || index >= PAGE_LAYOUTS.length) return;
        View inflated = inflatedPages[index];
        if (inflated == null) {
            FrameLayout container = (FrameLayout) pages.get(index);
            inflated = getLayoutInflater().inflate(PAGE_LAYOUTS[index], container, false);
            container.addView(inflated);
            inflatedPages[index] = inflated;
        }
        if (!pageAttached[index] && controller != null) {
            pageAttached[index] = true;
            controller.attachPage(index, new SingleRootView(inflated));
        }
    }

    private void scheduleRemainingPages(int initialTab) {
        final int[] order = new int[PAGE_LAYOUTS.length - 1];
        int k = 0;
        for (int i = 0; i < PAGE_LAYOUTS.length; i++) {
            if (i != initialTab) order[k++] = i;
        }
        final int[] step = {0};
        Runnable next = new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed()) return;
                while (step[0] < order.length && pageAttached[order[step[0]]]) {
                    step[0]++;
                }
                if (step[0] < order.length) {
                    ensurePageAttached(order[step[0]++]);
                    if (pager != null && step[0] < order.length) pager.post(this);
                }
            }
        };
        if (pager != null) pager.post(next);
    }

    private static final class SingleRootView implements SettingsController.ViewFinder {
        private final View root;

        SingleRootView(View root) {
            this.root = root;
        }

        @Nullable
        @Override
        public <T extends View> T findViewById(int id) {
            return root.findViewById(id);
        }
    }

    /**
         * Looks views up across every page, since the sections live inside the
         * ViewPager2 instead of one inflated layout.
         */
        private record MultiRootView(List<View> pages) implements SettingsController.ViewFinder {

        @Nullable
            @Override
            public <T extends View> T findViewById(int id) {
                for (View page : pages) {
                    T v = page.findViewById(id);
                    if (v != null) return v;
                }
                return null;
            }
        }

    private final class PagesAdapter extends RecyclerView.Adapter<PagesAdapter.PageHolder> {

        /**
         * The static page for each position. onCreateViewHolder receives a
         * view type, not a position — without this override every holder
         * would be handed page 0's already-attached view.
         */
        @Override
        public int getItemViewType(int position) {
            return position;
        }

        @NonNull
        @Override
        public PageHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new PageHolder(pages.get(viewType));
        }

        @Override
        public void onBindViewHolder(@NonNull PageHolder holder, int position) {
        }

        @Override
        public int getItemCount() {
            return pages.size();
        }

        static final class PageHolder extends RecyclerView.ViewHolder {
            PageHolder(@NonNull View itemView) {
                super(itemView);
            }
        }
    }

    private MainActivity resolveHost() {
        MainActivity host = MainActivity.current();
        return host != null && !host.isFinishing() && !host.isDestroyed() ? host : null;
    }

    private void launchExternalSetting(Intent intent, Consumer<ActivityResult> callback) {
        try {
            pendingExternalSetting = callback;
            externalSettingLauncher.launch(intent);
        } catch (Exception ignored) {
            pendingExternalSetting = null;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (controller != null && viewFinder != null) {
            controller.persist(viewFinder);
        }
        if (pager != null) {
            PreferenceManager.getDefaultSharedPreferences(this)
                    .edit().putInt("main_settings_tab_v2", pager.getCurrentItem()).apply();
        }
    }
}
