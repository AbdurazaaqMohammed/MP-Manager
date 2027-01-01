package io.github.abdurazaaqmohammed.ui.system.appops;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsTools;
import io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsItemInfo;
import io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPort;
import io.github.abdurazaaqmohammed.util.misc.PackageMetaCache;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffold;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

public class AppOpsActivity extends BaseActivity {

    private final Handler mainHandler = AppExecutors.mainHandler();
    private final AppOpsPort appOpsPort = UiPortsTools.toolAppOpsPort();

    private ListPageScaffold scaffold;
    private ChipGroup chipGroup;
    private TextInputEditText searchInput;
    private ProgressBar progressBar;
    private TextView emptyText;
    private RecyclerView recyclerView;
    private AppAdapter adapter;

    private static final String KEY_SCROLL_STATE = "app_ops_scroll_state";
    private static final String KEY_SCROLL_POS = "app_ops_scroll_pos";

    private final List<AppOpsItemInfo> masterList = new ArrayList<>();
    private final List<AppOpsItemInfo> filteredList = new ArrayList<>();
    private String currentQuery = "";
    private int currentFilterId = R.id.chip_all;
    private android.os.Parcelable pendingScrollState;
    private int pendingScrollPosition = -1;
    private String pendingScrollPackage;
    private boolean restoringViews;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            // Search text and chip selection ride framework view state
            // (both views have ids and their listeners re-fire on
            // restore); the list scroll does not survive the async
            // package scan repopulating an empty adapter, so it
            // round-trips explicitly below.
            pendingScrollState = savedInstanceState.getParcelable(KEY_SCROLL_STATE);
            pendingScrollPosition = savedInstanceState.getInt(KEY_SCROLL_POS, -1);
            pendingScrollPackage = savedInstanceState.getString("app_ops_scroll_package");
            restoringViews = true;
        }

        scaffold = ListPageScaffold.bind(this, getString(R.string.app_ops));
        scaffold.setOnUp(this::finish);
        buildHeader();

        // This screen manages its own empty state in filterList(), so pin
        // the scaffold's empty/content defaults to the list-visible shape.
        emptyText = scaffold.emptyView();
        scaffold.setEmptyText(getString(R.string.app_ops_no_apps));
        emptyText.setVisibility(View.GONE);

        recyclerView = scaffold.list();
        recyclerView.setId(R.id.app_ops_recycler);
        recyclerView.setVisibility(View.VISIBLE);
        recyclerView.setHasFixedSize(true);
        recyclerView.setSaveEnabled(false);
        recyclerView.setItemViewCacheSize(25);
        adapter = new AppAdapter();
        recyclerView.setAdapter(adapter);

        setupListeners();
        loadApps();
    }

    /** Programmatic replacement for the old activity_app_ops header XML. */
    private void buildHeader() {
        LinearLayout header = scaffold.header();
        header.setVisibility(View.VISIBLE);

        ContextThemeWrapper themed =
                new ContextThemeWrapper(this, com.google.android.material.R.style.Widget_Material3_Chip_Filter);

        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setPadding(0, 0, 0, dp(6));
        chipGroup = new ChipGroup(themed);
        chipGroup.setId(R.id.chip_group_filters);
        chipGroup.setSingleSelection(true);
        chipGroup.addView(createFilterChip(themed, R.id.chip_all, R.string.app_ops_chip_all, true));
        chipGroup.addView(createFilterChip(themed, R.id.chip_user, R.string.app_ops_chip_user, false));
        chipGroup.addView(createFilterChip(themed, R.id.chip_system, R.string.app_ops_chip_system, false));
        chipGroup.addView(createFilterChip(themed, R.id.chip_disabled, R.string.app_ops_chip_disabled, false));
        chipGroup.addView(createFilterChip(themed, R.id.chip_hidden, R.string.app_ops_chip_hidden, false));
        chipScroll.addView(chipGroup, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        header.addView(chipScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        MaterialCardView searchCard = new MaterialCardView(this);
        searchCard.setRadius(getResources().getDimensionPixelSize(R.dimen.mp_radius_xl));
        searchCard.setCardElevation(0f);
        searchCard.setStrokeWidth(dp(1));
        searchCard.setStrokeColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOutline, Color.TRANSPARENT));
        searchCard.setCardBackgroundColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));

        LinearLayout searchBox = new LinearLayout(this);
        searchBox.setOrientation(LinearLayout.HORIZONTAL);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setPadding(dp(14), 0, dp(14), 0);

        ImageView searchIcon = new ImageView(this);
        searchIcon.setImageResource(R.drawable.baseline_search_24);
        searchIcon.setColorFilter(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT));
        searchIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        searchBox.addView(searchIcon, new LinearLayout.LayoutParams(dp(20), dp(20)));

        searchInput = new TextInputEditText(this);
        searchInput.setId(R.id.app_ops_search);
        searchInput.setHint(R.string.app_ops_search_hint);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchInput.setTextSize(14f);
        searchInput.setBackgroundColor(Color.TRANSPARENT);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        inputLp.setMarginStart(dp(8));
        searchBox.addView(searchInput, inputLp);

        searchCard.addView(searchBox, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        cardLp.bottomMargin = dp(8);
        header.addView(searchCard, cardLp);

        progressBar = new ProgressBar(this);
        progressBar.setId(R.id.app_ops_progress);
        progressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        progressLp.gravity = Gravity.CENTER_HORIZONTAL;
        header.addView(progressBar, progressLp);
    }

    private Chip createFilterChip(@NonNull ContextThemeWrapper themed,
                                  int id, int labelRes, boolean checked) {
        Chip chip = new Chip(themed);
        chip.setId(id);
        chip.setText(labelRes);
        chip.setCheckable(true);
        chip.setChecked(checked);
        return chip;
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private void setupListeners() {
        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds != null && !checkedIds.isEmpty()) {
                currentFilterId = checkedIds.get(0);
            } else {
                currentFilterId = R.id.chip_all;
            }
            filterList();
        });

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = (s != null) ? s.toString().trim().toLowerCase() : "";
                filterList();
            }
            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void loadApps() {
        List<AppOpsItemInfo> cached = appOpsPort.getCachedInstalledApps();
        if (cached != null && !cached.isEmpty()) {
            masterList.clear();
            masterList.addAll(cached);
            progressBar.setVisibility(View.GONE);
            updateChipCounts();
            filterList();
            return;
        }

        progressBar.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            List<AppOpsItemInfo> apps = appOpsPort.loadInstalledApps();
            mainHandler.post(() -> {
                masterList.clear();
                if (apps != null) masterList.addAll(apps);
                progressBar.setVisibility(View.GONE);
                updateChipCounts();
                filterList();
            });
        });
    }

    private void updateChipCounts() {
        int allCount = masterList.size();
        int userCount = 0;
        int systemCount = 0;
        int disabledCount = 0;
        int hiddenCount = 0;

        for (AppOpsItemInfo item : masterList) {
            if (item.isSystem) systemCount++;
            else userCount++;

            if (!item.isEnabled) disabledCount++;
            if (item.isHidden) hiddenCount++;
        }

        Chip chipAll = findViewById(R.id.chip_all);
        if (chipAll != null) chipAll.setText(getString(R.string.app_ops_chip_all) + " (" + allCount + ")");

        Chip chipUser = findViewById(R.id.chip_user);
        if (chipUser != null) chipUser.setText(getString(R.string.app_ops_chip_user) + " (" + userCount + ")");

        Chip chipSystem = findViewById(R.id.chip_system);
        if (chipSystem != null) chipSystem.setText(getString(R.string.app_ops_chip_system) + " (" + systemCount + ")");

        Chip chipDisabled = findViewById(R.id.chip_disabled);
        if (chipDisabled != null) chipDisabled.setText(getString(R.string.app_ops_chip_disabled) + " (" + disabledCount + ")");

        Chip chipHidden = findViewById(R.id.chip_hidden);
        if (chipHidden != null) chipHidden.setText(getString(R.string.app_ops_chip_hidden) + " (" + hiddenCount + ")");
    }

    private void filterList() {
        filteredList.clear();
        for (AppOpsItemInfo item : masterList) {
            // Apply category filter
            if (currentFilterId == R.id.chip_user && item.isSystem) continue;
            if (currentFilterId == R.id.chip_system && !item.isSystem) continue;
            if (currentFilterId == R.id.chip_disabled && item.isEnabled) continue;
            if (currentFilterId == R.id.chip_hidden && !item.isHidden) continue;

            // Apply search query
            if (!TextUtils.isEmpty(currentQuery)) {
                boolean matchesName = item.label != null && item.label.toLowerCase().contains(currentQuery);
                boolean matchesPkg = item.packageName != null && item.packageName.toLowerCase().contains(currentQuery);
                if (!matchesName && !matchesPkg) continue;
            }

            filteredList.add(item);
        }

        adapter.notifyDataSetChanged();
        emptyText.setVisibility(filteredList.isEmpty() ? View.VISIBLE : View.GONE);
        if (!restoringViews && pendingScrollState != null && pendingScrollPosition >= 0
                && filteredList.size() > pendingScrollPosition
                && (pendingScrollPackage == null || pendingScrollPackage.equals(
                        filteredList.get(pendingScrollPosition).packageName))
                && recyclerView != null && recyclerView.getLayoutManager() != null) {
            // Restore through the LayoutManager saved-state path once a
            // populate can reach the saved position; shorter interim
            // lists (e.g. a user-chip scan landing a handful of rows)
            // keep the pending state intact.
            recyclerView.getLayoutManager().onRestoreInstanceState(pendingScrollState);
            pendingScrollState = null;
            pendingScrollPosition = -1;
            recyclerView.requestLayout();
        }
    }

    @Override
    protected void onRestoreInstanceState(@NonNull Bundle state) {
        super.onRestoreInstanceState(state);
        restoringViews = false;
        filterList();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (recyclerView != null
                && recyclerView.getLayoutManager() instanceof LinearLayoutManager manager) {
            outState.putParcelable(KEY_SCROLL_STATE, manager.onSaveInstanceState());
            int position = manager.findFirstVisibleItemPosition();
            outState.putInt(KEY_SCROLL_POS, position);
            if (position >= 0 && position < filteredList.size())
                outState.putString("app_ops_scroll_package", filteredList.get(position).packageName);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }

    private class AppAdapter extends RecyclerView.Adapter<AppAdapter.ViewHolder> {

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_app_ops_app, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            AppOpsItemInfo item = filteredList.get(position);
            holder.nameText.setText(item.label);
            holder.packageText.setText(item.packageName);

            holder.tagType.setText(item.isSystem ? getString(R.string.app_ops_chip_system) : getString(R.string.app_ops_chip_user));
            holder.tagDisabled.setVisibility(item.isEnabled ? View.GONE : View.VISIBLE);
            holder.tagHidden.setVisibility(item.isHidden ? View.VISIBLE : View.GONE);

            // Lazy icon loading via shared PackageMetaCache
            Drawable cached = PackageMetaCache.peekIcon(item.packageName);
            if (cached != null) {
                holder.iconView.setImageDrawable(cached);
            } else {
                holder.iconView.setImageResource(R.drawable.ic_android_24);
                AppExecutors.io().execute(() -> {
                    try {
                        Drawable icon = PackageMetaCache.getOrLoadIcon(getPackageManager(), item.packageName);
                        if (icon == null) return;
                        mainHandler.post(() -> {
                            if (holder.getBindingAdapterPosition() == position) {
                                holder.iconView.setImageDrawable(icon);
                            }
                        });
                    } catch (Exception ignored) {}
                });
            }

            holder.itemView.setOnClickListener(v -> {
                Intent intent = new Intent(AppOpsActivity.this, AppOpsDetailActivity.class);
                intent.putExtra("package_name", item.packageName);
                startActivity(intent);
            });
        }

        @Override
        public int getItemCount() {
            return filteredList.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            final ImageView iconView;
            final TextView nameText;
            final TextView packageText;
            final TextView tagType;
            final TextView tagDisabled;
            final TextView tagHidden;

            ViewHolder(@NonNull View itemView) {
                super(itemView);
                iconView = itemView.findViewById(R.id.item_app_icon);
                nameText = itemView.findViewById(R.id.item_app_name);
                packageText = itemView.findViewById(R.id.item_app_package);
                tagType = itemView.findViewById(R.id.tag_type);
                tagDisabled = itemView.findViewById(R.id.tag_disabled);
                tagHidden = itemView.findViewById(R.id.tag_hidden);
            }
        }
    }
}