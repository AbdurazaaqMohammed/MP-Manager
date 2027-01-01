package io.github.abdurazaaqmohammed.ui.system.appops;

import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsItemInfo;
import io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPort;
import io.github.abdurazaaqmohammed.util.misc.PackageMetaCache;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

public class AppOpsActivity extends BaseActivity {

    private final Handler mainHandler = AppExecutors.mainHandler();
    private final AppOpsPort appOpsPort = ServiceLocator.get().toolAppOpsPort();

    private MaterialToolbar toolbar;
    private ChipGroup chipGroup;
    private EditText searchInput;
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
        setContentView(R.layout.activity_app_ops);

        toolbar = findViewById(R.id.app_ops_toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        chipGroup = findViewById(R.id.chip_group_filters);
        searchInput = findViewById(R.id.app_ops_search);
        progressBar = findViewById(R.id.app_ops_progress);
        emptyText = findViewById(R.id.app_ops_empty);
        recyclerView = findViewById(R.id.app_ops_recycler);

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setHasFixedSize(true);
        recyclerView.setSaveEnabled(false);
        recyclerView.setItemViewCacheSize(25);
        adapter = new AppAdapter();
        recyclerView.setAdapter(adapter);

        setupListeners();
        loadApps();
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
