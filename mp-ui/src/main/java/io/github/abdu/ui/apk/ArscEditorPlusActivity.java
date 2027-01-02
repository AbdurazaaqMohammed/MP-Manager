package io.github.abdu.ui.apk;
import io.github.abdu.feature.apk.ApkEditorSwitchTargets;
import io.github.abdu.domain.editor.arsc.ArscDataPort;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdu.ui.common.util.MinimizedEditors;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.view.GravityCompat;
import io.github.abdu.ui.common.base.BaseActivity;
import io.github.abdu.ui.common.views.MyDrawerLayout;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.tabs.TabLayout;
import io.github.abdu.ui.common.util.AppFont;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.model.ResourceEntry;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.apk.translation.TranslationExportDialog;










public class ArscEditorPlusActivity extends BaseActivity {

    public static final String MODE_PLUS = "plus";
    public static final String MODE_EDITOR = "editor";
    public static final String MODE_TRANSLATE = "translate";
    public static final String MODE_QUERIER = "querier";


    static {
    }

    // Legacy in-package querier reads activity.data as the concrete session type.
    io.github.abdu.domain.editor.arsc.ArscDataPort data;
    String mode = MODE_PLUS;
    boolean dirty = false;
    long dirtyVersion;
    boolean batchRemove = false;
    boolean savedThisSession = false;
    String sourceFilePath;

    MaterialToolbar toolbar;
    TabLayout tabs;
    ViewPager2 pager;
    static final int REQ_TEXT = 1757;
    ArscTreeAdapter explorerAdapter;
    RecyclerView explorerRv;
    RecyclerView historyRv;
    HistoryAdapter historyAdapter;
    TextView searchInfo;
    RecyclerView searchResultsRv;
    SearchAdapter searchAdapter;
    String lastSearchQuery = "";
    String lastSearchType = "XML";
    String lastSearchPath = "";
    boolean lastSearchSubfolders = true;
    boolean lastMatchCase = false;
    boolean lastIsRegex = false;
    RecyclerView stringsRv;
    StringsAdapter stringsAdapter;
    TextView stringsApplyBtn;
    String stringsFilterQuery = "";
    boolean stringsMatchCase;
    boolean stringsRegex;
    boolean stringsExact;
    View explorerPage;
    View historyPage;
    View searchPage;
    View stringsPage;
    LinearLayout batchBar;
    TextView batchLabel;
    MyDrawerLayout drawerLayout;
    MaterialToolbar drawerToolbar;
    ApkEditorSwitchTargets.Target dexSwitchTarget;
    /** Registered once in buildShell(); building it on a click would hit the STARTED-state rule. */
    TranslationExportDialog translationExportDialog;

    ParkedArscPlusState takeParkedStateCompat() {
        return takeParkedState(ParkedArscPlusState.class);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ArscPlusLifecycleOps.onCreate(this, savedInstanceState);
    }

    private void buildShell(String fileName) { ArscPlusChromeOps.buildShell(this, fileName); }

















    @SuppressLint("SetTextI18n")
    private void showStringsFilterDialog() {
        ArscPlusStringsPageOps.showStringsFilterDialog(this);
    }



    private void showStageDialog(ResourceEntry re) { ArscPlusStringsStageOps.showStageDialog(this, re); }
    void rebuildTree() { ArscPlusDocLifecycleOps.rebuildTree(this); }
    void markDirty() { ArscPlusDocLifecycleOps.markDirty(this); }
    private void saveNow() { ArscPlusDocLifecycleOps.saveNow(this); }
    private void saveNow(Runnable onDone) { ArscPlusDocLifecycleOps.saveNow(this, onDone); }
    private void showMainMenu() { ArscPlusDocLifecycleOps.showMainMenu(this); }

    static final long DOUBLE_PRESS_INTERVAL = 2000L;
    long lastBackPressTime = 0L;

    private void confirmExit() { ArscPlusDocLifecycleOps.confirmExit(this); }
    private void confirmExit(boolean fromBack) { ArscPlusDocLifecycleOps.confirmExit(this, fromBack); }
    private void promptDoublePressExit() { ArscPlusDocLifecycleOps.promptDoublePressExit(this); }

    @Override
    protected String getMinimizeTitle() {
        return MinimizedEditors.composeLabel(this, R.string.arsc_editor_plus,
                MinimizedEditors.archiveOrFileDetail(getIntent()));
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        if (data == null) return null;
        return new ParkedArscPlusState(
                data,
                dirty,
                batchRemove,
                savedThisSession,
                pager != null ? pager.getCurrentItem() : 0,
                lastSearchQuery,
                lastSearchType,
                lastSearchPath,
                lastSearchSubfolders,
                lastMatchCase,
                lastIsRegex,
                stringsFilterQuery,
                stringsMatchCase,
                stringsRegex,
                stringsExact);
    }

    static final class ParkedArscPlusState implements MinimizedEditors.ParkedState {
        final ArscDataPort data;
        final boolean dirty;
        final boolean batchRemove;
        final boolean savedThisSession;
        final int selectedTab;
        final String lastSearchQuery;
        final String lastSearchType;
        final String lastSearchPath;
        final boolean lastSearchSubfolders;
        final boolean lastMatchCase;
        final boolean lastIsRegex;
        final String stringsFilterQuery;
        final boolean stringsMatchCase;
        final boolean stringsRegex;
        final boolean stringsExact;

        ParkedArscPlusState(ArscDataPort data, boolean dirty, boolean batchRemove,
                            boolean savedThisSession, int selectedTab,
                            String lastSearchQuery, String lastSearchType, String lastSearchPath,
                            boolean lastSearchSubfolders, boolean lastMatchCase, boolean lastIsRegex,
                            String stringsFilterQuery, boolean stringsMatchCase,
                            boolean stringsRegex, boolean stringsExact) {
            this.data = data;
            this.dirty = dirty;
            this.batchRemove = batchRemove;
            this.savedThisSession = savedThisSession;
            this.selectedTab = selectedTab;
            this.lastSearchQuery = lastSearchQuery;
            this.lastSearchType = lastSearchType;
            this.lastSearchPath = lastSearchPath;
            this.lastSearchSubfolders = lastSearchSubfolders;
            this.lastMatchCase = lastMatchCase;
            this.lastIsRegex = lastIsRegex;
            this.stringsFilterQuery = stringsFilterQuery;
            this.stringsMatchCase = stringsMatchCase;
            this.stringsRegex = stringsRegex;
            this.stringsExact = stringsExact;
        }

        @Override
        public void discard() {
        }
    }


    @Override
    public void onBackPressed() {
        if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawer(GravityCompat.START);
            return;
        }
        if (explorerAdapter != null && explorerAdapter.isBatchMode()) {
            exitBatchMode();
            return;
        }
        if (explorerAdapter != null && explorerAdapter.collapseDeepestExpanded()) {
            return;
        }
        confirmExit(true);
    }


    void showEditDialog(ResourceEntry re, boolean translate) { ArscPlusEntryDialogOps.showEditDialog(this, re, translate); }
    private void showFolderMenu(ArscDataPort.Node node, View anchor) { ArscPlusEntryDialogOps.showFolderMenu(this, node, anchor); }
    private void showConfigMenu(ArscDataPort.Node node, TypeBlock tb, View anchor) { ArscPlusEntryDialogOps.showConfigMenu(this, node, tb, anchor); }
    private void onConfigMutated() { ArscPlusEntryDialogOps.onConfigMutated(this); }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent intent) {
        super.onActivityResult(requestCode, resultCode, intent);
        if (requestCode == REQ_TEXT && resultCode == RESULT_OK) {
            markDirty();
            rebuildTree();
            refreshStrings();
            historyAdapter.refresh();
        }
    }

    private void promptAddEntry(String pkgName, String type) { ArscPlusEntryDialogOps.promptAddEntry(this, pkgName, type); }

    private void confirmDeleteType(String pkgName, String type) { ArscPlusTypeOps.confirmDeleteType(this, pkgName, type); }








    void exitBatchMode() { ArscPlusBatchOps.exitBatchMode(this); }



    private void onBatchGo() { ArscPlusBatchOps.onBatchGo(this); }




    void querierStringSearch(String query) { ArscPlusQueryOps.querierStringSearch(this, query); }

    void openTextForEntry(ResourceEntry re) { ArscPlusTextOpenOps.openTextForEntry(this, re); }

    void openTextForHit(ArscDataPort.SearchHit hit) { ArscPlusTextOpenOps.openTextForHit(this, hit); }

    private void refreshStrings() { ArscPlusStringIoOps.refreshStrings(this); }

    private int dp(int v) { return ArscPlusFeedbackOps.dp(this, v); }

    private void feedback(CharSequence message) { ArscPlusFeedbackOps.feedback(this, message); }

    private void feedback(@androidx.annotation.StringRes int resId) { ArscPlusFeedbackOps.feedback(this, resId); }

    @Override
    protected void onDestroy() {
        ArscQuerier.hideFloat(this);
        super.onDestroy();
    }

    static class PagesAdapter extends RecyclerView.Adapter<PagesAdapter.PageHolder> {
        private final List<View> pages;

        PagesAdapter(List<View> pages) {
            this.pages = pages;
        }

        @NonNull
        @Override
        public PageHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            FrameLayout frame = new FrameLayout(parent.getContext());
            frame.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return new PageHolder(frame);
        }

        @Override
        public void onBindViewHolder(@NonNull PageHolder holder, int position) {
            View page = pages.get(position);
            if (page.getParent() instanceof ViewGroup && page.getParent() != holder.frame) {
                ((ViewGroup) page.getParent()).removeView(page);
            }
            if (holder.frame.getChildCount() == 0) {
                holder.frame.addView(page, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
        }

        @Override
        public int getItemCount() {
            return pages.size();
        }

        static class PageHolder extends RecyclerView.ViewHolder {
            final FrameLayout frame;

            PageHolder(@NonNull FrameLayout frame) {
                super(frame);
                this.frame = frame;
            }
        }
    }

    class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.Holder> {
        private List<ArscDataPort.HistoryEntry> items = new ArrayList<>();

        void refresh() {
            items = data == null ? new ArrayList<>() : new ArrayList<>(data.history());
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(ArscEditorPlusActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int pad = ArscPlusFeedbackOps.dp(ArscEditorPlusActivity.this, 12);
            row.setPadding(pad, pad, pad, pad);
            TextView text = new TextView(ArscEditorPlusActivity.this);
            text.setTextSize(14);
            LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            MaterialButton revertBtn = UiButtons.create(
                    ArscEditorPlusActivity.this, R.string.revert, 0, UiButtons.Variant.OUTLINED);
            UiButtons.configureCompactPill(revertBtn);
            row.addView(text, textParams);
            row.addView(revertBtn);
            return new Holder(row, text, revertBtn);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            ArscDataPort.HistoryEntry entry = items.get(position);
            holder.text.setText(new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(entry.time)) + "  " + entry.desc);
            if (entry.revert == null) {
                holder.revert.setVisibility(View.GONE);
            } else {
                holder.revert.setVisibility(View.VISIBLE);
                holder.revert.setOnClickListener(v -> {
                    try {
                        entry.revert.run();
                        markDirty();
                        rebuildTree();
                        ArscPlusStringIoOps.refreshStrings(ArscEditorPlusActivity.this);
                        refresh();
                        ArscPlusFeedbackOps.feedback(ArscEditorPlusActivity.this, getString(R.string.arsc_reverted));
                    } catch (Exception e) {
                        new ErrorUtil(ArscEditorPlusActivity.this).showError(e);
                    }
                });
            }
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class Holder extends RecyclerView.ViewHolder {
            final TextView text;
            final MaterialButton revert;

            Holder(@NonNull View itemView, TextView text, MaterialButton revert) {
                super(itemView);
                this.text = text;
                this.revert = revert;
            }
        }
    }

    class SearchAdapter extends RecyclerView.Adapter<SearchAdapter.Holder> {
        private List<ArscDataPort.SearchHit> hits = new ArrayList<>();

        void setHits(List<ArscDataPort.SearchHit> newHits) {
            hits = newHits == null ? new ArrayList<>() : newHits;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(ArscEditorPlusActivity.this);
            row.setOrientation(LinearLayout.VERTICAL);
            int pad = ArscPlusFeedbackOps.dp(ArscEditorPlusActivity.this, 12);
            row.setPadding(pad, ArscPlusFeedbackOps.dp(ArscEditorPlusActivity.this, 8), pad, ArscPlusFeedbackOps.dp(ArscEditorPlusActivity.this, 8));
            TextView line = new TextView(ArscEditorPlusActivity.this);
            line.setTextSize(15);
            AppFont.bold(line);
            TextView detail = new TextView(ArscEditorPlusActivity.this);
            detail.setTextSize(13);
            detail.setTypeface(Typeface.MONOSPACE);
            row.addView(line);
            row.addView(detail);
            return new Holder(row, line, detail);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            ArscDataPort.SearchHit hit = hits.get(position);
            holder.line.setText(hit.entry.getPackageName() + "/" + hit.line);
            holder.detail.setText(hit.detail == null ? "" : hit.detail);
            holder.itemView.setOnClickListener(v -> ArscPlusTextOpenOps.openTextForHit(ArscEditorPlusActivity.this, hit));
        }

        @Override
        public int getItemCount() {
            return hits.size();
        }

        static class Holder extends RecyclerView.ViewHolder {
            final TextView line;
            final TextView detail;

            Holder(@NonNull View itemView, TextView line, TextView detail) {
                super(itemView);
                this.line = line;
                this.detail = detail;
            }
        }
    }

    class StringsAdapter extends RecyclerView.Adapter<StringsAdapter.Holder> {
        private static final int COLOR_STAGED = 0xFF2E7D32;
        private List<ResourceEntry> items = new ArrayList<>();
        private final Map<ResourceEntry, String> staged = new LinkedHashMap<>();

        void setItems(List<ResourceEntry> newItems) {
            items = newItems == null ? new ArrayList<>() : newItems;
            notifyDataSetChanged();
        }

        void stage(ResourceEntry re, String newValue) {
            String current = data == null ? "" : data.entryDisplay(re);
            if (newValue == null || newValue.equals(current)) staged.remove(re);
            else staged.put(re, newValue);
            notifyDataSetChanged();
        }

        void setStaged(Map<ResourceEntry, String> next) {
            staged.clear();
            if (next != null) staged.putAll(next);
            notifyDataSetChanged();
        }

        boolean hasStaged() {
            return !staged.isEmpty();
        }

        int stagedCount() {
            return staged.size();
        }

        Map<ResourceEntry, String> stagedCopy() {
            return new LinkedHashMap<>(staged);
        }

        void clearStaged() {
            staged.clear();
            notifyDataSetChanged();
        }

        String pendingValue(ResourceEntry re) {
            String v = staged.get(re);
            return v != null ? v : (data == null ? "" : data.entryDisplay(re));
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(ArscEditorPlusActivity.this);
            row.setOrientation(LinearLayout.VERTICAL);
            int pad = ArscPlusFeedbackOps.dp(ArscEditorPlusActivity.this, 12);
            row.setPadding(pad, ArscPlusFeedbackOps.dp(ArscEditorPlusActivity.this, 8), pad, ArscPlusFeedbackOps.dp(ArscEditorPlusActivity.this, 8));
            TextView name = new TextView(ArscEditorPlusActivity.this);
            name.setTextSize(14);
            AppFont.bold(name);
            TextView value = new TextView(ArscEditorPlusActivity.this);
            value.setTextSize(13);
            value.setSingleLine(true);
            value.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(name);
            row.addView(value);
            return new Holder(row, name, value);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            ResourceEntry re = items.get(position);
            holder.name.setText(re.getPackageName() + "/string/" + re.getName());
            boolean isStaged = staged.containsKey(re);
            holder.value.setText(isStaged ? staged.get(re) : data.entryDisplay(re));
            if (holder.value.getTag() == null) holder.value.setTag(holder.value.getCurrentTextColor());
            holder.value.setTextColor(isStaged ? COLOR_STAGED : (int) holder.value.getTag());
            holder.itemView.setOnClickListener(v -> {
                if (MODE_TRANSLATE.equals(mode)) showEditDialog(re, true);
                else showStageDialog(re);
            });
            holder.itemView.setOnLongClickListener(v -> {
                ArscPlusTextOpenOps.openTextForEntry(ArscEditorPlusActivity.this, re);
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class Holder extends RecyclerView.ViewHolder {
            final TextView name;
            final TextView value;

            Holder(@NonNull View itemView, TextView name, TextView value) {
                super(itemView);
                this.name = name;
                this.value = value;
            }
        }
    }
}
