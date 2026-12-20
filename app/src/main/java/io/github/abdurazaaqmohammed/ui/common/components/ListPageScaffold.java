package io.github.abdurazaaqmohammed.ui.common.components;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.os.Parcelable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.TextViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;

/**
 * Composition-only page structure for list/detail screens.
 *
 * <p>It reuses {@link PageFrame} for the toolbar, transparent themed root and
 * footer-bar conventions, and the same gutters/colors as
 * {@link SettingsPageScaffold}. Unlike the settings scaffold it owns a real
 * {@link RecyclerView} that fills the page body, so a recycling list is never
 * nested inside the scaffold's {@code ScrollView}. On top of the frame it adds:
 *
 * <ul>
 *   <li>a themed row template with a primary label, an optional supporting
 *       line, a selection indicator and a 56dp minimum touch target;</li>
 *   <li>single-selection tracking with a listener, so screens can render a
 *       detail area without duplicating selection logic;</li>
 *   <li>an empty/content state: the list hides and a centered message shows
 *       when there are no items;</li>
 *   <li>explicit scroll + selection save/restore helpers (the recycler's own
 *       hierarchy state is disabled so restoration is deliberate).</li>
 * </ul>
 *
 * <p>The scaffold keeps a presentation copy of the supplied items only for
 * rendering and selection. It does not own, observe or persist the caller's
 * underlying data; the owning screen remains responsible for its data and for
 * restoring selection/scroll through the normal Android lifecycle. The
 * optional header slot above the list is for a detail/summary panel the caller
 * owns.
 */
public final class ListPageScaffold {

    /** Reports the current single selection; {@code index} is {@link RecyclerView#NO_POSITION} when cleared. */
    public interface OnSelectionChangedListener {
        void onSelectionChanged(int index, @Nullable Item item);
    }

    /** One in-memory row: a required primary label and an optional supporting line. */
    public static final class Item {
        @Nullable private final CharSequence title;
        @Nullable private final CharSequence supporting;

        public Item(@Nullable CharSequence title, @Nullable CharSequence supporting) {
            this.title = title;
            this.supporting = supporting;
        }

        @Nullable
        public CharSequence title() {
            return title;
        }

        @Nullable
        public CharSequence supporting() {
            return supporting;
        }
    }

    private final Activity activity;
    private final LinearLayout root;
    private final MaterialToolbar toolbar;
    private final LinearLayout header;
    private final RecyclerView list;
    private final TextView emptyView;
    private final ResponsiveButtonBar actions;

    private final List<Item> items = new ArrayList<>();
    @Nullable private RowAdapter adapter;
    private int selectedIndex = RecyclerView.NO_POSITION;
    @Nullable private OnSelectionChangedListener selectionListener;
    @Nullable private Runnable onUp;

    private ListPageScaffold(@NonNull Activity activity,
                             @NonNull LinearLayout root,
                             @NonNull MaterialToolbar toolbar,
                             @NonNull LinearLayout header,
                             @NonNull RecyclerView list,
                             @NonNull TextView emptyView,
                             @NonNull ResponsiveButtonBar actions) {
        this.activity = activity;
        this.root = root;
        this.toolbar = toolbar;
        this.header = header;
        this.list = list;
        this.emptyView = emptyView;
        this.actions = actions;
    }

    /**
     * Installs the list page structure. Call after {@code super.onCreate()};
     * theme, font and insets are already applied by
     * {@link io.github.abdurazaaqmohammed.ui.common.base.BaseActivity}.
     */
    @NonNull
    public static ListPageScaffold bind(@NonNull Activity activity, @Nullable CharSequence title) {
        int gutter = UiButtons.dimen(activity, R.dimen.mp_screen_padding_horizontal);
        int onSurface = SettingsPageScaffold.resolveOnSurfaceColor(activity);

        PageFrame frame = PageFrame.create(activity, title);

        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPaddingRelative(gutter, gutter, gutter, UiButtons.dimen(activity, R.dimen.mp_space_sm));
        header.setVisibility(View.GONE);
        body.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout listContainer = new FrameLayout(activity);

        RecyclerView list = new RecyclerView(activity);
        list.setId(View.generateViewId());
        list.setLayoutManager(new LinearLayoutManager(activity));
        // The scaffold owns explicit scroll restoration (see saveScrollState);
        // disable the framework's implicit hierarchy state to avoid double restore.
        list.setSaveEnabled(false);
        list.setClipToPadding(false);
        listContainer.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView emptyView = new TextView(activity);
        emptyView.setGravity(Gravity.CENTER);
        TextViewCompat.setTextAppearance(emptyView, R.style.TextAppearance_MPManager_BodyMedium);
        emptyView.setTextColor(MaterialColors.getColor(activity,
                com.google.android.material.R.attr.colorOnSurfaceVariant, onSurface));
        int emptyPad = UiButtons.dimen(activity, R.dimen.mp_space_lg);
        emptyView.setPaddingRelative(emptyPad, emptyPad, emptyPad, emptyPad);
        emptyView.setText(activity.getString(R.string.no_items_to_display));
        emptyView.setVisibility(View.GONE);
        AppFont.applyTo(emptyView);
        listContainer.addView(emptyView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        body.addView(listContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        frame.addBody(body);

        ResponsiveButtonBar actions = UiButtons.createResponsiveBar(activity, false);
        actions.setVisibility(View.GONE);
        frame.finish(actions, title);

        ListPageScaffold scaffold = new ListPageScaffold(activity, frame.root(), frame.toolbar(),
                header, list, emptyView, actions);
        scaffold.adapter = scaffold.new RowAdapter();
        list.setAdapter(scaffold.adapter);
        // A fresh scaffold starts with no rows: show the empty message and hide
        // the recycler immediately, not only after the first setItems() call.
        scaffold.updateEmptyState();

        MaterialToolbar toolbar = frame.toolbar();
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationContentDescription(
                androidx.appcompat.R.string.abc_action_bar_up_description);
        toolbar.setNavigationOnClickListener(v -> scaffold.up());
        return scaffold;
    }

    // ------------------------------------------------------------------
    // Items and selection

    /**
     * Replaces the presentation items.
     *
     * <p>Selection is positional: a still-valid {@link #selectedIndex()} is
     * kept, and the listener is re-invoked with the item now at that position so
     * a caller-owned detail panel refreshes after a replacement. If the new
     * list is too short for the selected position, the selection clears and the
     * listener receives {@code null}.
     */
    public void setItems(@NonNull List<Item> newItems) {
        int previousSelection = selectedIndex;
        items.clear();
        items.addAll(newItems);
        if (previousSelection != RecyclerView.NO_POSITION && previousSelection >= items.size()) {
            selectedIndex = RecyclerView.NO_POSITION;
        }
        notifyAllItemsChanged();
        updateEmptyState();
        // Only a previously selected page needs a detail refresh; a fresh
        // unselected scaffold should not emit a spurious null callback.
        if (previousSelection != RecyclerView.NO_POSITION) notifySelection();
    }

    public void addItem(@NonNull Item item) {
        items.add(item);
        if (adapter != null) adapter.notifyItemInserted(items.size() - 1);
        updateEmptyState();
    }

    /** Removes one item, adjusting or clearing the selection as needed. */
    public void removeItem(int index) {
        if (index < 0 || index >= items.size()) return;
        items.remove(index);
        if (selectedIndex == index) {
            selectedIndex = RecyclerView.NO_POSITION;
        } else if (selectedIndex > index) {
            selectedIndex--;
        }
        notifyAllItemsChanged();
        updateEmptyState();
        notifySelection();
    }

    public void clearItems() {
        if (items.isEmpty() && selectedIndex == RecyclerView.NO_POSITION) return;
        items.clear();
        selectedIndex = RecyclerView.NO_POSITION;
        notifyAllItemsChanged();
        updateEmptyState();
        notifySelection();
    }

    public int itemCount() {
        return items.size();
    }

    @NonNull
    public Item itemAt(int index) {
        return items.get(index);
    }

    /** Selects one item by adapter position and notifies the listener. */
    public void select(int index) {
        if (index < 0 || index >= items.size()) {
            clearSelection();
            return;
        }
        int previous = selectedIndex;
        selectedIndex = index;
        refreshSelection(previous, index);
        notifySelection();
    }

    public void clearSelection() {
        int previous = selectedIndex;
        selectedIndex = RecyclerView.NO_POSITION;
        refreshSelection(previous, RecyclerView.NO_POSITION);
        notifySelection();
    }

    public int selectedIndex() {
        return selectedIndex;
    }

    public void setOnSelectionChangedListener(@Nullable OnSelectionChangedListener listener) {
        this.selectionListener = listener;
    }

    private void refreshSelection(int first, int second) {
        if (adapter == null) return;
        if (first >= 0 && first < items.size()) adapter.notifyItemChanged(first);
        if (second >= 0 && second < items.size()) adapter.notifyItemChanged(second);
    }

    private void notifySelection() {
        if (selectionListener == null) return;
        selectionListener.onSelectionChanged(selectedIndex,
                selectedIndex == RecyclerView.NO_POSITION || selectedIndex >= items.size()
                        ? null : items.get(selectedIndex));
    }

    private void notifyAllItemsChanged() {
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void updateEmptyState() {
        boolean empty = items.isEmpty();
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        list.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    // ------------------------------------------------------------------
    // Empty state, header and footer

    public void setEmptyText(@Nullable CharSequence text) {
        emptyView.setText(text);
    }

    /** Fixed slot above the list for a caller-owned detail/summary panel. */
    @NonNull
    public LinearLayout header() {
        return header;
    }

    /** Adds one footer action and reveals the footer bar on first use. */
    @NonNull
    public MaterialButton addAction(@NonNull CharSequence label,
                                    @NonNull UiButtons.Variant variant,
                                    @NonNull View.OnClickListener onClick) {
        MaterialButton button = UiButtons.create(activity, label, variant);
        button.setOnClickListener(onClick);
        actions.setVisibility(View.VISIBLE);
        actions.addView(button);
        return button;
    }

    // ------------------------------------------------------------------
    // Explicit state and navigation

    /** Captures the recycler's scroll anchor for the caller's saved-instance bundle. */
    @Nullable
    public Parcelable saveScrollState() {
        RecyclerView.LayoutManager manager = list.getLayoutManager();
        return manager == null ? null : manager.onSaveInstanceState();
    }

    /** Restores a previously captured scroll anchor; ignores {@code null}. */
    public void restoreScrollState(@Nullable Parcelable state) {
        if (state == null) return;
        RecyclerView.LayoutManager manager = list.getLayoutManager();
        if (manager != null) manager.onRestoreInstanceState(state);
    }

    public void setOnUp(@Nullable Runnable onUp) {
        this.onUp = onUp;
    }

    /** Runs the toolbar up-navigation behavior; the default finishes the activity. */
    public void up() {
        if (onUp != null) {
            onUp.run();
            return;
        }
        if (!activity.isFinishing()) activity.finish();
    }

    // ------------------------------------------------------------------
    // Accessors

    @NonNull
    public MaterialToolbar toolbar() {
        return toolbar;
    }

    @NonNull
    public LinearLayout root() {
        return root;
    }

    @NonNull
    public RecyclerView list() {
        return list;
    }

    @NonNull
    public TextView emptyView() {
        return emptyView;
    }

    @NonNull
    public ResponsiveButtonBar actions() {
        return actions;
    }

    public int onSurfaceColor() {
        return SettingsPageScaffold.resolveOnSurfaceColor(activity);
    }

    // ------------------------------------------------------------------
    // Row rendering

    private View createRowView(@NonNull Context context) {
        int gutter = UiButtons.dimen(context, R.dimen.mp_screen_padding_horizontal);
        int indicatorWidth = UiButtons.dimen(context, R.dimen.mp_space_xs);
        int textGap = UiButtons.dimen(context, R.dimen.mp_space_md_sm);
        int rowVertical = UiButtons.dimen(context, R.dimen.mp_list_row_vertical_padding);
        int onSurface = SettingsPageScaffold.resolveOnSurfaceColor(activity);

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(UiButtons.dimen(context, R.dimen.mp_list_row_min_height));
        // Give the row explicit recycler params so it fills the list width. A
        // manually created item view otherwise keeps wrap-content width, which
        // right-aligns short rows in RTL and makes labels/strips drift.
        row.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // The leading edge carries the selection strip; content keeps a 16dp
        // gutter on both sides (4dp strip + 12dp gap on the leading side).
        row.setPaddingRelative(0, 0, gutter, 0);
        int background = selectableBackground(context);
        if (background != 0) row.setBackgroundResource(background);
        row.setClickable(true);
        row.setFocusable(true);

        View indicator = new View(context);
        indicator.setBackgroundColor(selectionColor(context));
        indicator.setVisibility(View.INVISIBLE);
        // Decorative: the row itself carries the spoken name and selected state.
        indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(indicator, new LinearLayout.LayoutParams(
                indicatorWidth, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout text = new LinearLayout(context);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setPaddingRelative(textGap, rowVertical, 0, rowVertical);
        row.addView(text, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(context);
        TextViewCompat.setTextAppearance(title, R.style.TextAppearance_MPManager_BodyLarge);
        title.setTextColor(onSurface);
        // Mirror the label to the row's start edge so it stays next to the
        // leading selection strip in RTL as well as LTR.
        title.setGravity(Gravity.START | Gravity.TOP);
        title.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        // The row itself is the accessibility node; child text is decorative
        // to avoid duplicate announcements.
        title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        AppFont.applyTo(title);
        text.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView supporting = new TextView(context);
        TextViewCompat.setTextAppearance(supporting, R.style.TextAppearance_MPManager_BodySmall);
        supporting.setTextColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurfaceVariant, onSurface));
        supporting.setGravity(Gravity.START | Gravity.TOP);
        supporting.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        supporting.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        AppFont.applyTo(supporting);
        LinearLayout.LayoutParams supportingParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        supportingParams.topMargin = UiButtons.dimen(context, R.dimen.mp_space_xxs);
        text.addView(supporting, supportingParams);

        return row;
    }

    private static int selectableBackground(@NonNull Context context) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(
                android.R.attr.selectableItemBackground, value, true)) {
            return value.resourceId;
        }
        return 0;
    }

    private static int selectionColor(@NonNull Context context) {
        int color = MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        if (color == Color.TRANSPARENT) {
            color = MaterialColors.getColor(context,
                    com.google.android.material.R.attr.colorSecondary, Color.TRANSPARENT);
        }
        return color;
    }

    private static CharSequence describe(@Nullable CharSequence title,
                                         @Nullable CharSequence supporting) {
        String primary = title == null ? "" : title.toString();
        String secondary = supporting == null ? "" : supporting.toString();
        return secondary.isEmpty() ? primary : primary + ", " + secondary;
    }

    private final class RowAdapter extends RecyclerView.Adapter<RowHolder> {

        @NonNull
        @Override
        public RowHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new RowHolder(createRowView(parent.getContext()));
        }

        @Override
        public void onBindViewHolder(@NonNull RowHolder holder, int position) {
            holder.bind(items.get(position), position == selectedIndex);
            holder.itemView.setOnClickListener(v -> {
                int current = holder.getBindingAdapterPosition();
                if (current != RecyclerView.NO_POSITION) select(current);
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }

    private static final class RowHolder extends RecyclerView.ViewHolder {
        private final View indicator;
        private final TextView title;
        private final TextView supporting;

        RowHolder(@NonNull View itemView) {
            super(itemView);
            ViewGroup group = itemView instanceof ViewGroup ? (ViewGroup) itemView : null;
            indicator = group == null ? null : group.getChildAt(0);
            View text = group == null ? null : group.getChildAt(1);
            ViewGroup column = text instanceof ViewGroup ? (ViewGroup) text : null;
            title = column != null && column.getChildCount() > 0
                    ? (TextView) column.getChildAt(0) : null;
            supporting = column != null && column.getChildCount() > 1
                    ? (TextView) column.getChildAt(1) : null;
        }

        void bind(@NonNull Item item, boolean selected) {
            if (title != null) title.setText(item.title());
            if (supporting != null) {
                CharSequence text = item.supporting();
                if (text == null || text.length() == 0) {
                    supporting.setVisibility(View.GONE);
                } else {
                    supporting.setVisibility(View.VISIBLE);
                    supporting.setText(text);
                }
            }
            if (indicator != null) {
                indicator.setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
            }
            itemView.setSelected(selected);
            itemView.setContentDescription(describe(item.title(), item.supporting()));
        }
    }
}
