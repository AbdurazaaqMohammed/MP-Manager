package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.AppCompatEditText;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.api.DartAotParser;
import io.github.abdurazaaqmohammed.re.api.DartObjectPool;
import io.github.abdurazaaqmohammed.re.api.MultiEncodingStringScanner;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.viewer.elf.SOEditorActivity.StringEntry;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Strings tab controller for SOEditorActivity: string scanning, list,
 * search/filter/sort state and popup menus.
 * Extracted from SOEditorActivity. W-13 pass 1.
 */
final class SOEditorStringsTab {

    static final int SSTR_SORT_ADDRESS = 0;
    static final int SSTR_SORT_CONTENT = 1;
    static final int SSTR_SORT_SIZE = 2;

    static final int SSTR_FILTER_ALL = 0;
    static final int SSTR_FILTER_WITH_VA = 1;
    static final int SSTR_FILTER_OFF_ONLY = 2;

    static final int STRING_CAP = 100000;
    static final int STRING_MIN_LEN = 4;
    static final int STRING_SECTION_MAX_BYTES = 64 * 1024 * 1024;

    private List<StringEntry> allStrings = new ArrayList<>();
    private List<StringEntry> filteredStrings = new ArrayList<>();
    private final Handler stringUiHandler = AppExecutors.mainHandler();
    private final AtomicInteger stringQueryGen = new AtomicInteger(0);
    private Runnable pendingStringSearch;
    private int sstrSortMode = SSTR_SORT_ADDRESS;
    private boolean sstrSortReverse = false;
    private int sstrFilterMode = SSTR_FILTER_ALL;

    // String tab UI (built lazily when the Strings tab is first opened). Shell touches these from onTabChanged.
    LinearLayout stringPane;
    private RecyclerView stringRecycler;
    private StringAdapter stringAdapter;
    TextView stringEmptyView;
    private AppCompatEditText stringSearchInput;
    LinearLayout stringFilterToolbar;
    private TextView stringSortLabel;
    private TextView stringFilterLabel;
    private boolean stringUiBuilt = false;
    boolean stringsBuilt = false;
    volatile boolean stringsScanning = false;

    void buildStringTabUi(SOEditorActivity activity) {
        if (stringUiBuilt) return;
        stringUiBuilt = true;
        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        // Pinned pane for the Strings tab (fixed header + virtualized RecyclerView).
        stringPane = new LinearLayout(activity);
        stringPane.setOrientation(LinearLayout.VERTICAL);
        stringPane.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- Search bar ----
        LinearLayout searchBar = new LinearLayout(activity);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurfaceVariant, Color.TRANSPARENT));
        searchBar.setPadding(activity.dp(12), activity.dp(10), activity.dp(12), activity.dp(10));
        searchBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ImageButton searchIcon = new ImageButton(activity);
        searchIcon.setImageResource(R.drawable.baseline_search_24);
        searchIcon.setContentDescription(activity.getString(R.string.cd_search));
        searchIcon.setBackground(null);
        LinearLayout.LayoutParams siLp = new LinearLayout.LayoutParams(activity.dp(40), activity.dp(40));
        siLp.gravity = Gravity.CENTER_VERTICAL;
        siLp.setMarginEnd(activity.dp(4));
        searchIcon.setLayoutParams(siLp);
        DrawableCompat.setTint(searchIcon.getDrawable(), onSurfaceVariant);

        ImageButton searchModeButton = new ImageButton(activity);
        searchModeButton.setImageResource(R.drawable.arrow_drop_down_24px);
        searchModeButton.setContentDescription("Search filter mode");
        searchModeButton.setBackground(null);
        LinearLayout.LayoutParams smLp = new LinearLayout.LayoutParams(activity.dp(40), activity.dp(40));
        smLp.gravity = Gravity.CENTER_VERTICAL;
        smLp.setMarginEnd(activity.dp(8));
        searchModeButton.setLayoutParams(smLp);
        DrawableCompat.setTint(searchModeButton.getDrawable(), onSurfaceVariant);

        stringSearchInput = new AppCompatEditText(activity);
        stringSearchInput.setHint(activity.getString(R.string.so_editor_strings_search_hint));
        stringSearchInput.setHintTextColor(onSurfaceVariant);
        stringSearchInput.setTextColor(onSurface);
        stringSearchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        stringSearchInput.setSingleLine(true);
        stringSearchInput.setBackground(null);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        inputLp.gravity = Gravity.CENTER_VERTICAL;
        inputLp.setMarginEnd(activity.dp(4));
        stringSearchInput.setLayoutParams(inputLp);
        AppFont.applyTo(stringSearchInput);

        stringSearchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                scheduleStringSearch(activity, s == null ? "" : s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        searchBar.addView(searchIcon);
        searchBar.addView(searchModeButton);
        searchBar.addView(stringSearchInput);
        stringPane.addView(searchBar);

        View topDiv = new View(activity);
        topDiv.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        topDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        stringPane.addView(topDiv);

        // ---- Filter & Sort Toolbar Row ----
        stringFilterToolbar = new LinearLayout(activity);
        stringFilterToolbar.setOrientation(LinearLayout.HORIZONTAL);
        stringFilterToolbar.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        stringFilterToolbar.setPadding(activity.dp(12), activity.dp(8), activity.dp(12), activity.dp(8));
        stringFilterToolbar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Left: sort dropdown
        LinearLayout sortRow = new LinearLayout(activity);
        sortRow.setOrientation(LinearLayout.HORIZONTAL);
        sortRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);

        ImageButton sortIcon = new ImageButton(activity);
        sortIcon.setImageResource(R.drawable.ic_format_code_mt);
        sortIcon.setContentDescription(activity.getString(R.string.so_editor_sort_title));
        sortIcon.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        sortIcon.setClickable(true);
        sortIcon.setFocusable(true);
        sortIcon.setOnClickListener(v -> showStringSortMenu(activity));
        LinearLayout.LayoutParams si2 = new LinearLayout.LayoutParams(activity.dp(36), activity.dp(36));
        si2.setMarginEnd(activity.dp(6));
        sortIcon.setLayoutParams(si2);
        DrawableCompat.setTint(sortIcon.getDrawable(), onSurfaceVariant);

        stringSortLabel = new TextView(activity);
        stringSortLabel.setText(activity.getString(R.string.so_editor_sort_address));
        stringSortLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        AppFont.bold(stringSortLabel);
        stringSortLabel.setTextColor(onSurface);
        stringSortLabel.setPadding(activity.dp(4), 0, activity.dp(4), 0);
        AppFont.applyTo(stringSortLabel);
        stringSortLabel.setClickable(true);
        stringSortLabel.setFocusable(true);
        stringSortLabel.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        stringSortLabel.setOnClickListener(v -> showStringSortMenu(activity));

        sortRow.addView(sortIcon);
        sortRow.addView(stringSortLabel);

        View spacer = new View(activity);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, activity.dp(1), 1f));

        // Right: filter dropdown
        LinearLayout filterRow = new LinearLayout(activity);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);

        stringFilterLabel = new TextView(activity);
        stringFilterLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        AppFont.bold(stringFilterLabel);
        stringFilterLabel.setTextColor(onSurface);
        stringFilterLabel.setPadding(activity.dp(4), 0, activity.dp(4), 0);
        AppFont.applyTo(stringFilterLabel);
        stringFilterLabel.setClickable(true);
        stringFilterLabel.setFocusable(true);
        stringFilterLabel.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        stringFilterLabel.setOnClickListener(v -> showStringFilterMenu(activity));

        ImageButton filterIcon = new ImageButton(activity);
        filterIcon.setImageResource(R.drawable.arrow_drop_down_24px);
        filterIcon.setContentDescription(activity.getString(R.string.so_editor_filter_title));
        filterIcon.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        filterIcon.setClickable(true);
        filterIcon.setFocusable(true);
        filterIcon.setOnClickListener(v -> showStringFilterMenu(activity));
        LinearLayout.LayoutParams fi2 = new LinearLayout.LayoutParams(activity.dp(36), activity.dp(36));
        fi2.setMarginStart(activity.dp(6));
        filterIcon.setLayoutParams(fi2);
        DrawableCompat.setTint(filterIcon.getDrawable(), onSurfaceVariant);

        filterRow.addView(stringFilterLabel);
        filterRow.addView(filterIcon);

        stringFilterToolbar.addView(sortRow);
        stringFilterToolbar.addView(spacer);
        stringFilterToolbar.addView(filterRow);
        stringPane.addView(stringFilterToolbar);

        View bottomDiv = new View(activity);
        bottomDiv.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        bottomDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        stringPane.addView(bottomDiv);

        updateStringFilterLabel(activity);

        // ---- Virtualized RecyclerView + empty/loading overlay ----
        FrameLayout listHost = new FrameLayout(activity);
        listHost.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        stringRecycler = new RecyclerView(activity);
        stringRecycler.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        stringRecycler.setLayoutManager(new LinearLayoutManager(activity));
        stringRecycler.setHasFixedSize(true);
        stringRecycler.setItemViewCacheSize(24);
        stringRecycler.setItemAnimator(null);
        stringAdapter = new StringAdapter(activity, onSurface, onSurfaceVariant);
        stringRecycler.setAdapter(stringAdapter);
        listHost.addView(stringRecycler);

        stringEmptyView = new TextView(activity);
        stringEmptyView.setText("Scanning strings...");
        stringEmptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        stringEmptyView.setTextColor(onSurfaceVariant);
        stringEmptyView.setGravity(Gravity.CENTER);
        stringEmptyView.setPadding(0, activity.dp(48), 0, activity.dp(48));
        AppFont.applyTo(stringEmptyView);
        stringEmptyView.setVisibility(View.GONE);
        FrameLayout.LayoutParams emptyLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        emptyLp.gravity = Gravity.CENTER;
        listHost.addView(stringEmptyView, emptyLp);

        stringPane.addView(listHost);
        stringPane.setVisibility(View.GONE);

        // Insert right after activity.functionPane inside the root vertical LinearLayout.
        ViewGroup root = (ViewGroup) activity.functionPane.getParent();
        if (root != null) {
            int idx = root.indexOfChild(activity.functionPane);
            root.addView(stringPane, idx >= 0 ? idx + 1 : root.getChildCount());
        }
    }

    void extractStrings(SOEditorActivity activity) {
        if (activity.soPath == null) return;
        final String path = activity.soPath;
        stringsScanning = true;

        // Phase 1: show ALL cached Dart snapshot strings (isolate + VM + direct/indirect pool provenance).
        final List<DartObjectPool.DartStringEntry> dartCached = activity.cachedDartStrings;
        if (dartCached != null && !dartCached.isEmpty()) {
            List<StringEntry> initial = new ArrayList<>(dartCached.size());
            for (int i = 0; i < dartCached.size(); i++) {
                initial.add(StringEntry.ofDartEntry(dartCached.get(i)));
            }
            allStrings = initial;
            filteredStrings = new ArrayList<>(initial);
            applyStringFilterTo(filteredStrings);
            applyStringSort(filteredStrings);
            renderStringList(activity, filteredStrings);
        } else if (stringEmptyView != null) {
            stringEmptyView.setText("Scanning strings...");
            stringEmptyView.setVisibility(View.VISIBLE);
        }

        // Phase 2: stream string-bearing ELF sections with strict multi-encoding scanner (UTF-8 / UTF-16LE / ASCII).
        AppExecutors.io().execute(() -> {
            List<StringEntry> strings = new ArrayList<>(
                    dartCached != null ? Math.min(STRING_CAP, dartCached.size() + 2048) : 4096);
            java.util.HashSet<String> seenDart = new java.util.HashSet<>(
                    dartCached != null ? dartCached.size() : 16);
            if (dartCached != null && !dartCached.isEmpty()) {
                for (int i = 0; i < dartCached.size() && strings.size() < STRING_CAP; i++) {
                    DartObjectPool.DartStringEntry de = dartCached.get(i);
                    strings.add(StringEntry.ofDartEntry(de));
                    if (!de.value.isEmpty()) seenDart.add(de.value);
                }
            }

            try (RandomAccessFile localRaf = new RandomAccessFile(new File(path), "r");
                 ElfParser localElf = new ElfParser(localRaf)) {
                // Fallback only if Dart strings were not cached during parseElf.
                if (activity.isDart && (dartCached == null || dartCached.isEmpty())) {
                    try {
                        DartAotParser.ParseResult dr = DartAotParser.parse(localRaf, localElf);
                        if (dr.supported && dr.objectPool != null) {
                            List<DartObjectPool.DartStringEntry> allDart = dr.objectPool.allStrings();
                            activity.cachedDartStrings = allDart;
                            for (int i = 0; i < allDart.size() && strings.size() < STRING_CAP; i++) {
                                DartObjectPool.DartStringEntry de = allDart.get(i);
                                strings.add(StringEntry.ofDartEntry(de));
                                if (!de.value.isEmpty()) seenDart.add(de.value);
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }

                FileChannel channel = localRaf.getChannel();
                ElfParser.Section[] sections = localElf.sections();
                for (ElfParser.Section sec : sections) {
                    if (strings.size() >= STRING_CAP) break;
                    if (sec.name == null || sec.size <= 0) continue;
                    String name = sec.name;
                    if (!name.equals(".dynstr") && !name.equals(".rodata")
                            && !name.equals(".comment") && !name.equals(".data")
                            && !name.equals(".data.rel.ro") && !name.equals(".shstrtab")) {
                        continue;
                    }
                    int remaining = STRING_CAP - strings.size();
                    List<MultiEncodingStringScanner.Hit> hits = MultiEncodingStringScanner.scanSection(
                            channel, sec.offset, sec.addr, sec.size, name,
                            STRING_MIN_LEN, remaining, STRING_SECTION_MAX_BYTES);
                    for (int i = 0; i < hits.size() && strings.size() < STRING_CAP; i++) {
                        MultiEncodingStringScanner.Hit h = hits.get(i);
                        // Avoid duplicating Dart snapshot strings already shown with richer pool metadata.
                        if (activity.isDart && seenDart.contains(h.text)) continue;
                        strings.add(StringEntry.ofHit(h));
                    }
                }

                // Pre-filter and sort off the UI thread so the main thread only binds visible rows.
                final List<StringEntry> sorted = new ArrayList<>(strings);
                applyStringFilterTo(sorted);
                applyStringSort(sorted);
                final List<StringEntry> allResult = strings;

                AppExecutors.runOnUiIfAlive(activity, () -> {
                    stringsScanning = false;
                    allStrings = allResult;
                    filteredStrings = sorted;
                    String q = stringSearchInput != null && stringSearchInput.getText() != null
                            ? stringSearchInput.getText().toString() : "";
                    if (!q.isEmpty()) {
                        scheduleStringSearch(activity, q);
                    } else {
                        renderStringList(activity, filteredStrings);
                    }
                    updateStringFilterLabel(activity);
                });
            } catch (Exception e) {
                final String msg = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    stringsScanning = false;
                    if (allStrings.isEmpty() && stringEmptyView != null) {
                        stringEmptyView.setText(activity.getString(R.string.so_editor_no_strings));
                        stringEmptyView.setVisibility(View.VISIBLE);
                    }
                    MpFeedback.show(activity, activity.getString(R.string.so_editor_error_parse) + ": " + msg, null);
                });
            }
        });
    }

    void rebuildStringList(SOEditorActivity activity) {
        final int gen = stringQueryGen.incrementAndGet();
        final List<StringEntry> snapshot = new ArrayList<>(allStrings);
        final int mode = sstrFilterMode;
        final int sort = sstrSortMode;
        final boolean reverse = sstrSortReverse;
        final String query = stringSearchInput != null && stringSearchInput.getText() != null
                ? stringSearchInput.getText().toString() : "";
        AppExecutors.io().execute(() -> {
            SOEditorFormatHelper.applyStringFilterToMode(snapshot, mode);
            SOEditorFormatHelper.applyStringSortMode(snapshot, sort, reverse);
            List<StringEntry> display = query.isEmpty() ? snapshot : SOEditorFormatHelper.filterStringsByQuery(snapshot, query);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (gen != stringQueryGen.get()) return;
                filteredStrings = snapshot;
                renderStringList(activity, display);
                updateStringFilterLabel(activity);
            });
        });
    }

    void applyStringFilterTo(List<StringEntry> list) {
        SOEditorFormatHelper.applyStringFilterToMode(list, sstrFilterMode);
    }

    void applyStringSort(List<StringEntry> list) {
        SOEditorFormatHelper.applyStringSortMode(list, sstrSortMode, sstrSortReverse);
    }

    void scheduleStringSearch(SOEditorActivity activity, String query) {
        if (pendingStringSearch != null) {
            stringUiHandler.removeCallbacks(pendingStringSearch);
        }
        pendingStringSearch = () -> applyStringSearchFilter(activity, query);
        stringUiHandler.postDelayed(pendingStringSearch, query.isEmpty() ? 0 : 120);
    }

    void applyStringSearchFilter(SOEditorActivity activity, String query) {
        final int gen = stringQueryGen.incrementAndGet();
        if (query == null || query.isEmpty()) {
            renderStringList(activity, filteredStrings);
            return;
        }
        final List<StringEntry> base = new ArrayList<>(filteredStrings);
        AppExecutors.io().execute(() -> {
            List<StringEntry> out = SOEditorFormatHelper.filterStringsByQuery(base, query);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (gen != stringQueryGen.get()) return;
                renderStringList(activity, out);
            });
        });
    }

    void renderStringList(SOEditorActivity activity, List<StringEntry> list) {
        if (stringAdapter != null) {
            stringAdapter.submit(list);
        }
        if (stringEmptyView != null) {
            if (list.isEmpty()) {
                stringEmptyView.setVisibility(View.VISIBLE);
                stringEmptyView.setText(stringsScanning && allStrings.isEmpty()
                        ? "Scanning strings..." : activity.getString(R.string.so_editor_no_strings));
            } else {
                stringEmptyView.setVisibility(View.GONE);
            }
        }
    }

    private final class StringAdapter extends RecyclerView.Adapter<StringAdapter.VH> {
        private final SOEditorActivity activity;

        private List<StringEntry> items = Collections.emptyList();
        private final int onSurface;
        private final int onSurfaceVariant;
        private final int padH;
        private final int padV;

        StringAdapter(SOEditorActivity activity, int onSurface, int onSurfaceVariant) {
            this.activity = activity;
            this.onSurface = onSurface;
            this.onSurfaceVariant = onSurfaceVariant;
            this.padH = activity.dp(16);
            this.padV = activity.dp(10);
        }

        void submit(List<StringEntry> list) {
            this.items = list != null ? list : Collections.emptyList();
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(parent.getContext());
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(padH, padV, padH, padV);
            row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            row.setBackground(ContextCompat.getDrawable(parent.getContext(), R.drawable.bg_ripple));
            row.setClickable(true);
            row.setFocusable(true);
            row.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView tvText = new TextView(parent.getContext());
            tvText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            tvText.setTypeface(Typeface.MONOSPACE);
            tvText.setTextColor(onSurface);
            tvText.setSingleLine(true);
            tvText.setEllipsize(TextUtils.TruncateAt.END);
            tvText.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            AppFont.applyTo(tvText);

            TextView tvSub = new TextView(parent.getContext());
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tvSub.setTextColor(onSurfaceVariant);
            tvSub.setSingleLine(true);
            tvSub.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            AppFont.applyTo(tvSub);

            row.addView(tvText);
            row.addView(tvSub);
            return new VH(row, tvText, tvSub);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            StringEntry se = items.get(position);
            holder.tvText.setText(se.text);
            holder.tvSub.setText(se.subtitle);
            holder.bound = se;
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        final class VH extends RecyclerView.ViewHolder {
            final TextView tvText;
            final TextView tvSub;
            StringEntry bound;

            VH(LinearLayout row, TextView tvText, TextView tvSub) {
                super(row);
                this.tvText = tvText;
                this.tvSub = tvSub;
                row.setOnClickListener(v -> {
                    if (bound != null) SOEditorXrefsSheet.showXrefsSheet(activity, bound);
                });
            }
        }
    }

    void updateStringFilterLabel(SOEditorActivity activity) {
        String label;
        switch (sstrFilterMode) {
            case SSTR_FILTER_ALL: label = activity.getString(R.string.so_editor_strings_filter_all); break;
            case SSTR_FILTER_WITH_VA: label = activity.getString(R.string.so_editor_strings_filter_with_va); break;
            case SSTR_FILTER_OFF_ONLY: label = activity.getString(R.string.so_editor_strings_filter_off_only); break;
            default: label = activity.getString(R.string.so_editor_strings_filter_all); break;
        }
        stringFilterLabel.setText(label + "  v");

        String sortLabel;
        switch (sstrSortMode) {
            case SSTR_SORT_ADDRESS: sortLabel = activity.getString(R.string.so_editor_sort_address); break;
            case SSTR_SORT_CONTENT: sortLabel = activity.getString(R.string.so_editor_strings_sort_content); break;
            case SSTR_SORT_SIZE: sortLabel = activity.getString(R.string.so_editor_strings_sort_size); break;
            default: sortLabel = activity.getString(R.string.so_editor_sort_address); break;
        }
        stringSortLabel.setText(sortLabel);
    }

    // ---- String sort / filter popup menus ----

    void showStringSortMenu(SOEditorActivity activity) {
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        List<String> items = new ArrayList<>();
        items.add(activity.getString(R.string.so_editor_sort_address));
        items.add(activity.getString(R.string.so_editor_strings_sort_content));
        items.add(activity.getString(R.string.so_editor_strings_sort_size));

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        builder.setTitle(activity.getString(R.string.so_editor_strings_sort_title));
        int checked = sstrSortMode;
        String[] arr = items.toArray(new String[0]);
        builder.setSingleChoiceItems(arr, checked, (d, which) -> {
            sstrSortMode = which;
            d.dismiss();
            rebuildStringList(activity);
        });
        builder.setNegativeButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        activity.showDialog(builder);
    }

    void showStringFilterMenu(SOEditorActivity activity) {
        List<String> items = new ArrayList<>();
        items.add(activity.getString(R.string.so_editor_strings_filter_all));
        items.add(activity.getString(R.string.so_editor_strings_filter_with_va));
        items.add(activity.getString(R.string.so_editor_strings_filter_off_only));

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        builder.setTitle(R.string.filter_strings);
        int checked = sstrFilterMode;
        String[] arr = items.toArray(new String[0]);
        builder.setSingleChoiceItems(arr, checked, (d, which) -> {
            sstrFilterMode = which;
            d.dismiss();
            rebuildStringList(activity);
        });
        builder.setNegativeButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        activity.showDialog(builder);
    }
}
