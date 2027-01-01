package io.github.abdurazaaqmohammed.ui.common.components.gallery;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Parcelable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/**
 * Debug-only reference list for {@link ListPageScaffold}.
 *
 * <p>Declared only in {@code src/debug/AndroidManifest.xml}. It keeps a dummy
 * in-memory list, demonstrates content selection plus a detail header, toggles
 * between empty and populated states from the footer actions, and restores the
 * selection/scroll explicitly across recreation. Nothing here reads or writes
 * production settings or data.
 */
public class ListReferenceActivity extends BaseActivity {

    private static final String STATE_TITLES = "list_reference_titles";
    private static final String STATE_SUPPORTING = "list_reference_supporting";
    private static final String STATE_SELECTED = "list_reference_selected";
    private static final String STATE_SCROLL = "list_reference_scroll";
    private static final String STATE_ADDED_COUNT = "list_reference_added_count";

    private static final String[][] SAMPLES = {
            {"Weekly report", "Draft saved on this device"},
            {"Field notes", "A deliberately long supporting line that must wrap cleanly at large "
                    + "font scales without hiding the primary label"},
            {"Archive", "Read only"},
            {"Invoice March", "Due at the end of the month"},
            {"Contacts", "Shared with the team"},
            {"Photos", "128 items"},
            {"Backups", "Last run yesterday"},
            {"Read me", "Short supporting text"}
    };

    private static final String EMPTY_TEXT =
            "No items yet. Use Add sample below to review the empty and content states.";

    // Debug-only review fixture (locale/font scale only), shared with the
    // component gallery and form reference so the page can be reviewed at
    // RTL/large fonts without overriding real display orientation.
    public static void setReviewConfiguration(@Nullable Configuration configuration) {
        ReviewConfiguration.set(configuration);
    }

    @Override
    public void applyOverrideConfiguration(Configuration overrideConfiguration) {
        ReviewConfiguration.applyTo(overrideConfiguration);
        super.applyOverrideConfiguration(overrideConfiguration);
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(ReviewConfiguration.wrap(base));
    }

    private ListPageScaffold scaffold;
    private TextView detailTitle;
    private TextView detailSupporting;
    private int addedCount;
    private boolean initialEmptyState;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (ReviewConfiguration.current() != null) {
            getWindow().getDecorView().setLayoutDirection(ReviewConfiguration.layoutDirection());
        }
        scaffold = ListPageScaffold.bind(this, "List reference");
        // Capture the factory's fresh, unpopulated state before seeding or
        // restoring so instrumentation can verify bind() initializes it.
        initialEmptyState = scaffold.itemCount() == 0
                && scaffold.emptyView().getVisibility() == View.VISIBLE
                && scaffold.list().getVisibility() == View.GONE;
        scaffold.setOnUp(this::cancel);
        scaffold.setEmptyText(EMPTY_TEXT);

        buildDetailHeader();
        buildActions();
        scaffold.setOnSelectionChangedListener(this::showSelection);

        if (savedInstanceState != null) {
            restoreState(savedInstanceState);
        } else {
            seedDefaults();
        }
    }

    private void buildDetailHeader() {
        LinearLayout header = scaffold.header();
        int gutter = UiButtons.dp(this, 16);
        int onSurface = scaffold.onSurfaceColor();

        detailTitle = new TextView(this);
        detailTitle.setTextSize(18f);
        detailTitle.setTextColor(onSurface);
        detailTitle.setGravity(Gravity.START | Gravity.TOP);
        AppFont.applyTo(detailTitle);
        header.addView(detailTitle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        detailSupporting = new TextView(this);
        detailSupporting.setTextSize(13f);
        detailSupporting.setTextColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurfaceVariant, onSurface));
        detailSupporting.setGravity(Gravity.START | Gravity.TOP);
        AppFont.applyTo(detailSupporting);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = UiButtons.dp(this, 4);
        header.addView(detailSupporting, params);

        // The scaffold already applies its own gutters; keep a little breathing
        // room between the detail panel and the first row.
        header.setPadding(gutter, gutter, gutter, gutter / 2);
    }

    private void buildActions() {
        scaffold.addAction("Add sample", UiButtons.Variant.TONAL, v -> addSample())
                .setTag("list_add");
        scaffold.addAction("Remove", UiButtons.Variant.OUTLINED, v -> removeSelected())
                .setTag("list_remove");
        scaffold.addAction("Clear", UiButtons.Variant.TEXT, v -> scaffold.clearItems())
                .setTag("list_clear");
    }

    private void seedDefaults() {
        List<ListPageScaffold.Item> items = new ArrayList<>();
        for (String[] sample : SAMPLES) {
            items.add(new ListPageScaffold.Item(sample[0], sample[1]));
        }
        scaffold.setItems(items);
    }

    /** Appends a new in-memory sample, demonstrating the empty to content transition. */
    public void addSample() {
        addedCount++;
        scaffold.addItem(new ListPageScaffold.Item("Added item " + addedCount,
                "In-memory sample appended from the footer"));
    }

    /** Removes the selected row, or does nothing when there is no selection. */
    public void removeSelected() {
        int index = scaffold.selectedIndex();
        if (index != RecyclerView.NO_POSITION) scaffold.removeItem(index);
    }

    private void showSelection(int index, @Nullable ListPageScaffold.Item item) {
        LinearLayout header = scaffold.header();
        if (item == null) {
            header.setVisibility(View.GONE);
            return;
        }
        detailTitle.setText(item.title());
        CharSequence supporting = item.supporting();
        if (supporting == null || supporting.length() == 0) {
            detailSupporting.setVisibility(View.GONE);
        } else {
            detailSupporting.setVisibility(View.VISIBLE);
            detailSupporting.setText(supporting);
        }
        header.setVisibility(View.VISIBLE);
    }

    /** Cancel/up path: discard the in-memory page and report a canceled result. */
    public void cancel() {
        if (isFinishing()) return;
        setResult(Activity.RESULT_CANCELED);
        finish();
    }

    // ------------------------------------------------------------------
    // Explicit state capture/restoration (no persistence)

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (scaffold == null) return;

        int count = scaffold.itemCount();
        ArrayList<String> titles = new ArrayList<>(count);
        ArrayList<String> supporting = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ListPageScaffold.Item item = scaffold.itemAt(i);
            titles.add(text(item.title()));
            supporting.add(text(item.supporting()));
        }
        outState.putStringArrayList(STATE_TITLES, titles);
        outState.putStringArrayList(STATE_SUPPORTING, supporting);
        outState.putInt(STATE_SELECTED, scaffold.selectedIndex());
        outState.putInt(STATE_ADDED_COUNT, addedCount);
        Parcelable scroll = scaffold.saveScrollState();
        if (scroll != null) outState.putParcelable(STATE_SCROLL, scroll);
    }

    private void restoreState(@NonNull Bundle state) {
        ArrayList<String> titles = state.getStringArrayList(STATE_TITLES);
        ArrayList<String> supporting = state.getStringArrayList(STATE_SUPPORTING);
        List<ListPageScaffold.Item> items = new ArrayList<>();
        if (titles != null) {
            for (int i = 0; i < titles.size(); i++) {
                String line = supporting != null && i < supporting.size() ? supporting.get(i) : null;
                items.add(new ListPageScaffold.Item(titles.get(i),
                        line == null || line.isEmpty() ? null : line));
            }
        }
        scaffold.setItems(items);
        addedCount = state.getInt(STATE_ADDED_COUNT, 0);

        int selected = state.getInt(STATE_SELECTED, RecyclerView.NO_POSITION);
        if (selected != RecyclerView.NO_POSITION) {
            scaffold.select(selected);
        } else {
            scaffold.clearSelection();
        }
        scaffold.restoreScrollState(state.getParcelable(STATE_SCROLL));
    }

    private static String text(@Nullable CharSequence value) {
        return value == null ? "" : value.toString();
    }

    // ------------------------------------------------------------------
    // Accessors used by focused instrumentation

    @Nullable
    public ListPageScaffold scaffold() {
        return scaffold;
    }

    public int itemCount() {
        return scaffold == null ? 0 : scaffold.itemCount();
    }

    /** True when a fresh {@link ListPageScaffold#bind} started in the empty state. */
    public boolean initialEmptyStateWasEmpty() {
        return initialEmptyState;
    }

    @Nullable
    public CharSequence detailTitle() {
        return detailTitle == null ? null : detailTitle.getText();
    }

    @Nullable
    public CharSequence detailSupporting() {
        return detailSupporting == null ? null : detailSupporting.getText();
    }

    public boolean detailVisible() {
        return scaffold != null && scaffold.header().getVisibility() == View.VISIBLE;
    }

    @Nullable
    public View findTagged(@NonNull String tag) {
        return scaffold == null ? null : findTagged(scaffold.root(), tag);
    }

    @Nullable
    private static View findTagged(@Nullable View root, @NonNull String tag) {
        if (root == null) return null;
        if (tag.equals(root.getTag())) return root;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findTagged(group.getChildAt(i), tag);
                if (found != null) return found;
            }
        }
        return null;
    }
}
