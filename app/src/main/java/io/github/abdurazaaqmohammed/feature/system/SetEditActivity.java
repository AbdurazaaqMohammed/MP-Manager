package io.github.abdurazaaqmohammed.feature.system;


import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputLayout;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Settings Editor (SetEdit): browse, search, edit, add, and delete Android
 * Global, Secure, and System settings, as well as Android System Properties.
 * Optimized with unified root process and RecyclerView view recycling.
 */
public class SetEditActivity extends BaseActivity {

    public enum SettingType {
        GLOBAL("Global", "global"),
        SECURE("Secure", "secure"),
        SYSTEM("System", "system"),
        PROP("Prop", "prop");

        public final String displayName;
        public final String alias;

        SettingType(String displayName, String alias) {
            this.displayName = displayName;
            this.alias = alias;
        }
    }

    public static class SettingEntry {
        public final SettingType type;
        public final String key;
        public String value;

        public SettingEntry(SettingType type, String key, String value) {
            this.type = type;
            this.key = key;
            this.value = value != null ? value : "";
        }
    }

    private Toolbar toolbar;
    private View btnToolbarFavorites;
    private TextView tvToolbarFavoritesCount;
    private EditText etSearch;
    private ImageView btnClearSearch;
    private ChipGroup chipGroupSources;
    private Chip chipAll, chipGlobal, chipSecure, chipSystem, chipProps, chipFavorites;
    private View layoutOverview;
    private MaterialCardView cardGlobal, cardSecure, cardSystem, cardProps;
    private TextView tvCountGlobal, tvCountSecure, tvCountSystem, tvCountProps;
    private ProgressBar progressBar;
    private TextView tvEmpty;
    private RecyclerView rvEntries;
    private FloatingActionButton fabAdd;

    private final List<SettingEntry> allEntries = new ArrayList<>();
    private final Map<SettingType, List<SettingEntry>> entriesByType = new EnumMap<>(SettingType.class);
    private final List<SettingEntry> displayedEntries = new ArrayList<>();
    private final Set<String> favoriteKeys = new HashSet<>();
    private SettingAdapter adapter;

    private SettingType currentFilter = null; // null = All
    private boolean isFavoritesFilter = false;
    private String currentQuery = "";
    private static final Pattern PROP_LINE = Pattern.compile("^\\[(.+?)\\]: \\[(.*?)\\]$");
    private static final String PREF_SETEDIT_FAVS = "setedit_favorites";
    private static final String PREF_WARNED_SETEDIT = "pref_warned_setedit_danger";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_set_edit);

        loadFavorites();
        initViews();
        setupListeners();

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        if (prefs.getBoolean(PREF_WARNED_SETEDIT, false)) {
            loadAllSettings();
        } else {
            showOpeningWarning(prefs);
        }
    }

    /**
     * Warns once (unless suppressed) that editing system/secure settings with
     * root can break the device. Settings are loaded regardless; the warning
     * only gates the initial load so users read it before touching anything.
     */
    private void showOpeningWarning(SharedPreferences prefs) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        View view = BaseDialog.inflate(dialogContext, R.layout.dialog_safety_warning);
        TextView tvMsg = view.findViewById(R.id.tvWarningMessage);
        tvMsg.setText(R.string.setedit_open_warning);
        AppFont.applyTo(tvMsg);

        // Keep the shared warning layout and IDs, with the standard checkbox target.
        View oldCheck = view.findViewById(R.id.cbDontShowAgain);
        ViewGroup parent = (ViewGroup) oldCheck.getParent();
        int checkIndex = parent.indexOfChild(oldCheck);
        MaterialCheckBox cbDontShow = MpFields.checkBox(dialogContext,
                getString(R.string.warning_dont_show_again), false, null);
        cbDontShow.setId(R.id.cbDontShowAgain);
        cbDontShow.setTextSize(14f);
        parent.removeView(oldCheck);
        parent.addView(cbDontShow, checkIndex, oldCheck.getLayoutParams());

        showSettingDialog(builder
                .setTitle(R.string.safety_warning_title)
                .setView(view)
                .setCancelable(false)
                .setPositiveButton(R.string.warning_proceed, (d, w) -> {
                    if (cbDontShow.isChecked()) {
                        prefs.edit().putBoolean(PREF_WARNED_SETEDIT, true).apply();
                    }
                    loadAllSettings();
                }));
    }

    private void loadFavorites() {
        SharedPreferences sp = getSharedPreferences("setedit_prefs", Context.MODE_PRIVATE);
        Set<String> set = sp.getStringSet(PREF_SETEDIT_FAVS, null);
        favoriteKeys.clear();
        if (set != null) {
            favoriteKeys.addAll(set);
        }
    }

    private void saveFavorites() {
        SharedPreferences sp = getSharedPreferences("setedit_prefs", Context.MODE_PRIVATE);
        sp.edit().putStringSet(PREF_SETEDIT_FAVS, new HashSet<>(favoriteKeys)).apply();
    }

    private static String favKey(SettingEntry entry) {
        return entry.type.alias + ":" + entry.key;
    }

    private boolean isFavorite(SettingEntry entry) {
        return favoriteKeys.contains(favKey(entry));
    }

    private void toggleFavorite(SettingEntry entry) {
        String key = favKey(entry);
        boolean added;
        if (favoriteKeys.contains(key)) {
            favoriteKeys.remove(key);
            added = false;
        } else {
            favoriteKeys.add(key);
            added = true;
        }
        saveFavorites();
        updateCounts();
        if (isFavoritesFilter) {
            applyFilter();
        } else {
            adapter.notifyDataSetChanged();
        }
        feedback(added ? R.string.setedit_added_to_favorites
                : R.string.setedit_removed_from_favorites);
    }

    private void initViews() {
        toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.settings_editor_title);
        for (int i = 0; i < toolbar.getChildCount(); i++) {
            if (toolbar.getChildAt(i) instanceof TextView text) AppFont.applyTo(text);
        }
        toolbar.setNavigationOnClickListener(v -> finish());
        btnToolbarFavorites = toolbar.findViewById(R.id.btnToolbarFavorites);
        tvToolbarFavoritesCount = toolbar.findViewById(R.id.tvToolbarFavoritesCount);

        MenuItem refresh = toolbar.getMenu().add(0, 1001, 0, R.string.menu_refresh);
        refresh.setIcon(R.drawable.baseline_refresh_24);
        refresh.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1001) {
                loadAllSettings();
                return true;
            }
            return false;
        });

        etSearch = findViewById(R.id.etSearch);
        btnClearSearch = findViewById(R.id.btnClearSearch);
        chipGroupSources = findViewById(R.id.chipGroupSources);
        chipAll = findViewById(R.id.chipAll);
        chipGlobal = findViewById(R.id.chipGlobal);
        chipSecure = findViewById(R.id.chipSecure);
        chipSystem = findViewById(R.id.chipSystem);
        chipProps = findViewById(R.id.chipProps);
        chipFavorites = findViewById(R.id.chipFavorites);
        // Chip styles carry an explicit fontFamily, so the inflater factory
        // skips them; apply the app font explicitly like other programmatic text.
        for (Chip chip : new Chip[]{chipAll, chipGlobal, chipSecure, chipSystem, chipProps, chipFavorites}) {
            AppFont.applyTo(chip);
        }

        // Header view layout for overview cards
        layoutOverview = LayoutInflater.from(this).inflate(R.layout.header_set_edit_overview, null, false);
        cardGlobal = layoutOverview.findViewById(R.id.cardGlobal);
        cardSecure = layoutOverview.findViewById(R.id.cardSecure);
        cardSystem = layoutOverview.findViewById(R.id.cardSystem);
        cardProps = layoutOverview.findViewById(R.id.cardProps);

        tvCountGlobal = layoutOverview.findViewById(R.id.tvCountGlobal);
        tvCountSecure = layoutOverview.findViewById(R.id.tvCountSecure);
        tvCountSystem = layoutOverview.findViewById(R.id.tvCountSystem);
        tvCountProps = layoutOverview.findViewById(R.id.tvCountProps);
        cardGlobal.setFocusable(true);
        cardSecure.setFocusable(true);
        cardSystem.setFocusable(true);
        cardProps.setFocusable(true);

        progressBar = findViewById(R.id.progressBar);
        tvEmpty = findViewById(R.id.tvEmpty);
        rvEntries = findViewById(R.id.rvEntries);
        fabAdd = findViewById(R.id.fabAdd);

        rvEntries.setLayoutManager(new LinearLayoutManager(this));
        rvEntries.setHasFixedSize(true);
        rvEntries.setItemViewCacheSize(20);

        adapter = new SettingAdapter(displayedEntries, layoutOverview, this::showEditDialog, this::toggleFavorite, this::isFavorite);
        rvEntries.setAdapter(adapter);
    }

    private void setupListeners() {
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s != null ? s.toString().trim() : "";
                btnClearSearch.setVisibility(currentQuery.isEmpty() ? View.GONE : View.VISIBLE);
                applyFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        btnClearSearch.setOnClickListener(v -> etSearch.setText(""));

        chipGroupSources.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chipGlobal) {
                currentFilter = SettingType.GLOBAL;
                isFavoritesFilter = false;
            } else if (id == R.id.chipSecure) {
                currentFilter = SettingType.SECURE;
                isFavoritesFilter = false;
            } else if (id == R.id.chipSystem) {
                currentFilter = SettingType.SYSTEM;
                isFavoritesFilter = false;
            } else if (id == R.id.chipProps) {
                currentFilter = SettingType.PROP;
                isFavoritesFilter = false;
                ensurePropsLoaded();
            } else if (id == R.id.chipFavorites) {
                currentFilter = null;
                isFavoritesFilter = true;
            } else {
                currentFilter = null; // All
                isFavoritesFilter = false;
            }
            applyFilter();
        });

        cardGlobal.setOnClickListener(v -> chipGlobal.setChecked(true));
        cardSecure.setOnClickListener(v -> chipSecure.setChecked(true));
        cardSystem.setOnClickListener(v -> chipSystem.setChecked(true));
        cardProps.setOnClickListener(v -> {
            chipProps.setChecked(true);
            ensurePropsLoaded();
        });
        if (btnToolbarFavorites != null) {
            btnToolbarFavorites.setOnClickListener(v -> chipFavorites.setChecked(true));
        }

        fabAdd.setOnClickListener(v -> showAddDialog());
    }

    private boolean propsLoaded = false;
    private boolean isLoadingProps = false;

    private void ensurePropsLoaded() {
        if (propsLoaded || isLoadingProps) return;
        isLoadingProps = true;
        progressBar.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            List<SettingEntry> propList = new ArrayList<>(3500);
            queryProperties(propList);
            Collections.sort(propList, (a, b) -> a.key.compareToIgnoreCase(b.key));
            AppExecutors.runOnUiIfAlive(this, () -> {
                propsLoaded = true;
                isLoadingProps = false;
                progressBar.setVisibility(View.GONE);
                allEntries.addAll(propList);
                Collections.sort(allEntries, (a, b) -> a.key.compareToIgnoreCase(b.key));
                entriesByType.put(SettingType.PROP, propList);
                updateCounts();
                applyFilter();
            });
        });
    }

    private void updateCounts() {
        int gCount = entriesByType.containsKey(SettingType.GLOBAL) ? entriesByType.get(SettingType.GLOBAL).size() : 0;
        int sCount = entriesByType.containsKey(SettingType.SECURE) ? entriesByType.get(SettingType.SECURE).size() : 0;
        int sysCount = entriesByType.containsKey(SettingType.SYSTEM) ? entriesByType.get(SettingType.SYSTEM).size() : 0;
        int pCount = entriesByType.containsKey(SettingType.PROP) ? entriesByType.get(SettingType.PROP).size() : 0;
        int favCount = favoriteKeys.size();

        tvCountGlobal.setText(getString(R.string.entries_count, gCount));
        tvCountSecure.setText(getString(R.string.entries_count, sCount));
        tvCountSystem.setText(getString(R.string.entries_count, sysCount));
        tvCountProps.setText(getString(R.string.entries_count, pCount));
        if (tvToolbarFavoritesCount != null) {
            tvToolbarFavoritesCount.setText(String.valueOf(favCount));
        }

        chipAll.setText(getString(R.string.all) + " " + allEntries.size());
        chipGlobal.setText("Global " + gCount);
        chipSecure.setText("Secure " + sCount);
        chipSystem.setText("System " + sysCount);
        chipProps.setText("Props " + pCount);
        chipFavorites.setText(getString(R.string.favorites) + " " + favCount);
    }

    private void loadAllSettings() {
        progressBar.setVisibility(View.VISIBLE);
        tvEmpty.setVisibility(View.GONE);

        AppExecutors.io().execute(() -> {
            List<SettingEntry> gList = new ArrayList<>(600);
            List<SettingEntry> sList = new ArrayList<>(500);
            List<SettingEntry> sysList = new ArrayList<>(400);
            List<SettingEntry> propList = new ArrayList<>(3500);

            // Fetch all three tables in a single lightning-fast su shell invocation (<100ms)
            String cmd = "echo '===GLOBAL==='; settings list global; echo '===SECURE==='; settings list secure; echo '===SYSTEM==='; settings list system";
            String output = executeSu(cmd);

            if (output != null) {
                String[] sections = output.split("===(GLOBAL|SECURE|SYSTEM)===");
                // sections[1] -> global, sections[2] -> secure, sections[3] -> system
                if (sections.length > 1) parseSettingsOutput(SettingType.GLOBAL, sections[1], gList);
                if (sections.length > 2) parseSettingsOutput(SettingType.SECURE, sections[2], sList);
                if (sections.length > 3) parseSettingsOutput(SettingType.SYSTEM, sections[3], sysList);
            }

            // Auto-load android system properties alongside settings
            queryProperties(propList);

            Collections.sort(gList, (a, b) -> a.key.compareToIgnoreCase(b.key));
            Collections.sort(sList, (a, b) -> a.key.compareToIgnoreCase(b.key));
            Collections.sort(sysList, (a, b) -> a.key.compareToIgnoreCase(b.key));
            Collections.sort(propList, (a, b) -> a.key.compareToIgnoreCase(b.key));

            List<SettingEntry> loaded = new ArrayList<>(gList.size() + sList.size() + sysList.size() + propList.size());
            loaded.addAll(gList);
            loaded.addAll(sList);
            loaded.addAll(sysList);
            loaded.addAll(propList);
            Collections.sort(loaded, (a, b) -> a.key.compareToIgnoreCase(b.key));

            AppExecutors.runOnUiIfAlive(this, () -> {
                propsLoaded = true;
                isLoadingProps = false;
                allEntries.clear();
                allEntries.addAll(loaded);
                entriesByType.put(SettingType.GLOBAL, gList);
                entriesByType.put(SettingType.SECURE, sList);
                entriesByType.put(SettingType.SYSTEM, sysList);
                entriesByType.put(SettingType.PROP, propList);

                updateCounts();
                progressBar.setVisibility(View.GONE);
                applyFilter();
            });
        });
    }

    public static String executeSu(String cmd) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
            p.getOutputStream().close();
            String output = readStream(p.getInputStream());
            p.waitFor();
            return output != null ? output : "";
        } catch (Exception ignored) {
            return "";
        }
    }

    private static String readStream(InputStream is) {
        if (is == null) return null;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private void parseSettingsOutput(SettingType type, String text, List<SettingEntry> out) {
        if (text == null) return;
        BufferedReader reader = new BufferedReader(new StringReader(text));
        String line;
        try {
            while ((line = reader.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq > 0) {
                    String key = line.substring(0, eq).trim();
                    String val = line.substring(eq + 1).trim();
                    out.add(new SettingEntry(type, key, val));
                }
            }
        } catch (Exception ignored) {}
    }

    private void queryProperties(List<SettingEntry> out) {
        String output = executeSu("getprop");
        if (output != null) {
            BufferedReader reader = new BufferedReader(new StringReader(output));
            String line;
            try {
                while ((line = reader.readLine()) != null) {
                    Matcher m = PROP_LINE.matcher(line.trim());
                    if (m.matches()) {
                        String key = m.group(1);
                        String val = m.group(2);
                        out.add(new SettingEntry(SettingType.PROP, key, val));
                    }
                }
            } catch (Exception ignored) {}
        }
    }

    private void applyFilter() {
        displayedEntries.clear();
        boolean hasQuery = !TextUtils.isEmpty(currentQuery);

        List<SettingEntry> source;
        if (isFavoritesFilter) {
            source = new ArrayList<>();
            for (SettingEntry e : allEntries) {
                if (isFavorite(e)) source.add(e);
            }
        } else if (currentFilter == null) {
            source = allEntries;
        } else {
            source = entriesByType.getOrDefault(currentFilter, Collections.emptyList());
        }

        if (!hasQuery) {
            displayedEntries.addAll(source);
        } else {
            String q = currentQuery.toLowerCase(Locale.ROOT);
            for (SettingEntry e : source) {
                if (e.key.toLowerCase(Locale.ROOT).contains(q)
                        || e.value.toLowerCase(Locale.ROOT).contains(q)) {
                    displayedEntries.add(e);
                }
            }
        }

        boolean showHeader = (!hasQuery && currentFilter == null && !isFavoritesFilter);
        adapter.setShowHeader(showHeader);

        tvEmpty.setVisibility(displayedEntries.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private void showEditDialog(SettingEntry entry) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();

        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 18);
        layout.setPadding(pad, pad, pad, pad / 2);

        // Header: Type Badge + Key
        LinearLayout header = new LinearLayout(dialogContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setBaselineAligned(false);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, pad / 2);

        TextView tvBadge = new TextView(dialogContext);
        tvBadge.setText(entry.type.displayName);
        tvBadge.setTextSize(11);
        tvBadge.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(tvBadge);
        tvBadge.setPadding(UiButtons.dp(dialogContext, 8), UiButtons.dp(dialogContext, 3),
                UiButtons.dp(dialogContext, 8), UiButtons.dp(dialogContext, 3));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(UiButtons.dp(dialogContext, 6));
        badgeBg.setColor(MaterialColors.getColor(tvBadge, com.google.android.material.R.attr.colorSecondaryContainer));
        tvBadge.setBackground(badgeBg);
        tvBadge.setTextColor(MaterialColors.getColor(tvBadge, com.google.android.material.R.attr.colorOnSecondaryContainer));
        header.addView(tvBadge);

        TextView tvKey = new TextView(dialogContext);
        tvKey.setText(" " + entry.key);
        tvKey.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tvKey.setTextSize(14f);
        tvKey.setTextColor(MaterialColors.getColor(tvKey, com.google.android.material.R.attr.colorOnSurface));
        tvKey.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tvKey.setPaddingRelative(UiButtons.dp(dialogContext, 8), 0, 0, 0);
        header.addView(tvKey);

        layout.addView(header);

        ResponsiveButtonBar actions = UiButtons.createResponsiveBar(dialogContext, false);
        actions.setFillRowWidth(false);
        actions.setPadding(0, 0, 0, UiButtons.dp(dialogContext, 12));

        MaterialButton btnCopyKey = UiButtons.create(dialogContext,
                "📋 " + (isAr() ? "نسخ المفتاح" : "Copy Key"), UiButtons.Variant.TONAL);
        AppFont.applyTo(btnCopyKey);
        btnCopyKey.setOnClickListener(v -> {
            copyToClipboard(entry.key);
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
        });
        MaterialButton btnCopyVal = UiButtons.create(dialogContext,
                "📋 " + (isAr() ? "نسخ القيمة" : "Copy Value"), UiButtons.Variant.TONAL);
        AppFont.applyTo(btnCopyVal);
        btnCopyVal.setOnClickListener(v -> {
            copyToClipboard(entry.value);
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
        });

        actions.addView(btnCopyKey);
        actions.addView(btnCopyVal);
        layout.addView(actions);

        TextInputLayout valueField = MpFields.outlinedText(dialogContext,
                isAr() ? "أدخل القيمة…" : "Enter value…", null, true);
        EditText etValue = valueField.getEditText();
        etValue.setText(entry.value);
        etValue.setTypeface(Typeface.MONOSPACE);
        etValue.setTextSize(13f);
        etValue.setMaxLines(6);
        etValue.setOnTouchListener((v, event) -> {
            // Let overflowing values scroll inside the six-line editor.
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.getParent().requestDisallowInterceptTouchEvent(
                        v.canScrollVertically(-1) || v.canScrollVertically(1));
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.getParent().requestDisallowInterceptTouchEvent(false);
            }
            return false;
        });

        layout.addView(valueField);

        builder.setView(scrollDialogBody(layout));
        builder.setTitle(isAr() ? "تعديل الإعداد" : "Edit Setting");

        // Save
        builder.setPositiveButton(R.string.save, (d, w) -> {
            String newVal = etValue.getText().toString();
            confirmAndSave(entry, newVal);
        });

        // Delete (for non-prop)
        if (entry.type != SettingType.PROP) {
            builder.setNeutralButton(R.string.delete, (d, w) -> {
                showSettingDialog(BaseDialog.builder(this)
                        .setTitle(R.string.delete)
                        .setMessage(isAr() ? ("هل أنت متأكد من حذف الإعداد " + entry.key + "؟") : ("Delete setting " + entry.key + "?"))
                        .setPositiveButton(R.string.yes, (d2, w2) -> deleteSetting(entry))
                        .setNegativeButton(android.R.string.no, null));
            });
        }

        builder.setNegativeButton(R.string.cancel, null);
        showSettingDialog(builder);
    }

    private boolean isAr() {
        return "ar".equals(Locale.getDefault().getLanguage());
    }

    private void showAddDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        builder.setTitle(R.string.add_setting);

        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 18);
        layout.setPadding(pad, pad, pad, pad / 2);

        String[] types = new String[]{"Global", "Secure", "System", "Prop (setprop)"};
        final int[] selectedType = {0};
        TextInputLayout typeField = MpFields.exposedSelect(dialogContext,
                isAr() ? "نوع الإعداد:" : "Setting Type:", types, selectedType[0],
                position -> selectedType[0] = position);
        layout.addView(typeField);

        TextInputLayout keyField = MpFields.outlinedText(dialogContext,
                isAr() ? "المفتاح (Key):" : "Key:", isAr() ? "اسم الإعداد" : "Setting name", false);
        EditText etKey = keyField.getEditText();
        etKey.setTypeface(Typeface.MONOSPACE);
        etKey.setTextSize(13f);
        LinearLayout.LayoutParams keyParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        keyParams.topMargin = UiButtons.dp(dialogContext, 8);
        layout.addView(keyField, keyParams);

        TextInputLayout valueField = MpFields.outlinedText(dialogContext,
                isAr() ? "القيمة (Value):" : "Value:", isAr() ? "أدخل القيمة…" : "Enter value…", true);
        EditText etVal = valueField.getEditText();
        etVal.setTypeface(Typeface.MONOSPACE);
        etVal.setTextSize(13f);
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        valueParams.topMargin = UiButtons.dp(dialogContext, 8);
        layout.addView(valueField, valueParams);

        builder.setView(scrollDialogBody(layout));
        builder.setPositiveButton(R.string.save, (d, w) -> {
            String key = etKey.getText().toString().trim();
            String val = etVal.getText().toString();
            if (key.isEmpty()) {
                Toast.makeText(this, isAr() ? "المفتاح لا يمكن أن يكون فارغاً" : "Key cannot be empty", Toast.LENGTH_SHORT).show();
                return;
            }
            int pos = selectedType[0];
            SettingType type;
            if (pos == 0) type = SettingType.GLOBAL;
            else if (pos == 1) type = SettingType.SECURE;
            else if (pos == 2) type = SettingType.SYSTEM;
            else type = SettingType.PROP;

            SettingEntry newEntry = new SettingEntry(type, key, val);
            confirmAndSave(newEntry, val);
        });
        builder.setNegativeButton(R.string.cancel, null);
        showSettingDialog(builder);
    }

    /**
     * Confirms every root write (settings put / setprop) with the user before
     * it is executed, naming the table and the exact key/value pair.
     */
    private void confirmAndSave(SettingEntry entry, String newValue) {
        String typeLabel = entry.type == SettingType.PROP ? "Prop (setprop)" : entry.type.displayName;
        showSettingDialog(BaseDialog.builder(this)
                .setTitle(R.string.setedit_write_confirm_title)
                .setMessage(getString(R.string.setedit_write_confirm_msg, typeLabel, entry.key, newValue))
                .setPositiveButton(R.string.yes, (d, w) -> saveSetting(entry, newValue))
                .setNegativeButton(android.R.string.cancel, null));
    }

    private ScrollView scrollDialogBody(LinearLayout body) {
        ScrollView scroll = new ScrollView(body.getContext());
        scroll.setFillViewport(true);
        scroll.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private void showSettingDialog(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        for (int which : new int[]{AlertDialog.BUTTON_POSITIVE,
                AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL}) {
            AppFont.applyTo(dialog.getButton(which));
        }
    }

    private void saveSetting(SettingEntry entry, String newValue) {
        progressBar.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            String cmd;
            if (entry.type == SettingType.PROP) {
                cmd = "setprop " + escape(entry.key) + " " + escape(newValue);
            } else {
                cmd = "settings put " + entry.type.alias + " " + escape(entry.key) + " " + escape(newValue);
            }
            executeSu(cmd);

            AppExecutors.runOnUiIfAlive(this, () -> {
                entry.value = newValue;
                if (!allEntries.contains(entry)) {
                    allEntries.add(entry);
                    Collections.sort(allEntries, (a, b) -> a.key.compareToIgnoreCase(b.key));
                    List<SettingEntry> byType = entriesByType.get(entry.type);
                    if (byType != null) {
                        byType.add(entry);
                        Collections.sort(byType, (a, b) -> a.key.compareToIgnoreCase(b.key));
                    }
                }
                updateCounts();
                progressBar.setVisibility(View.GONE);
                applyFilter();
                feedback(R.string.saved);
            });
        });
    }

    private void deleteSetting(SettingEntry entry) {
        if (entry.type == SettingType.PROP) {
            feedback(R.string.setedit_system_props_cannot_delete);
            return;
        }
        progressBar.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            String cmd = "settings delete " + entry.type.alias + " " + escape(entry.key);
            executeSu(cmd);
            AppExecutors.runOnUiIfAlive(this, () -> {
                allEntries.remove(entry);
                List<SettingEntry> byType = entriesByType.get(entry.type);
                if (byType != null) byType.remove(entry);
                updateCounts();
                progressBar.setVisibility(View.GONE);
                applyFilter();
                feedback(R.string.deleted_successfully);
            });
        });
    }

    private String escape(String s) {
        if (s == null) return "''";
        return "'" + s.replace("'", "'\\''") + "'";
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    private void copyToClipboard(String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("text", text));
        }
    }

    private static class SettingAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        private static final int TYPE_HEADER = 0;
        private static final int TYPE_ITEM = 1;

        interface OnItemClick {
            void onClick(SettingEntry entry);
        }

        interface OnItemLongClick {
            void onLongClick(SettingEntry entry);
        }

        interface FavoriteChecker {
            boolean isFavorite(SettingEntry entry);
        }

        private final List<SettingEntry> items;
        private final View headerView;
        private final OnItemClick listener;
        private final OnItemLongClick longClickListener;
        private final FavoriteChecker favoriteChecker;
        private boolean showHeader = true;

        SettingAdapter(List<SettingEntry> items, View headerView, OnItemClick listener,
                       OnItemLongClick longClickListener, FavoriteChecker favoriteChecker) {
            this.items = items;
            this.headerView = headerView;
            this.listener = listener;
            this.longClickListener = longClickListener;
            this.favoriteChecker = favoriteChecker;
        }

        void setShowHeader(boolean show) {
            this.showHeader = show;
        }

        @Override
        public int getItemViewType(int position) {
            if (showHeader && position == 0) return TYPE_HEADER;
            return TYPE_ITEM;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == TYPE_HEADER) {
                return new HeaderVH(headerView);
            }
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_set_edit_entry, parent, false);
            view.setFocusable(true);
            return new ItemVH(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (getItemViewType(position) == TYPE_HEADER) {
                return;
            }
            int actualPos = showHeader ? (position - 1) : position;
            if (actualPos < 0 || actualPos >= items.size()) return;

            ItemVH vh = (ItemVH) holder;
            SettingEntry item = items.get(actualPos);
            vh.tvKey.setText(item.key);
            if (item.value.isEmpty()) {
                vh.tvValue.setText("(empty)");
                vh.tvValue.setTypeface(Typeface.MONOSPACE, Typeface.ITALIC);
                vh.tvValue.setAlpha(0.5f);
            } else {
                vh.tvValue.setText(item.value);
                vh.tvValue.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
                vh.tvValue.setAlpha(1.0f);
            }
            vh.tvBadge.setText(item.type.displayName);
            setBadgeStyle(vh.tvBadge, item.type);

            boolean isFav = favoriteChecker != null && favoriteChecker.isFavorite(item);
            vh.ivFavorite.setVisibility(isFav ? View.VISIBLE : View.GONE);
            vh.itemView.setContentDescription(item.key + ", " + vh.tvValue.getText() + ", "
                    + item.type.displayName
                    + (isFav ? ", " + vh.itemView.getContext().getString(R.string.favorites) : ""));

            vh.itemView.setOnClickListener(v -> listener.onClick(item));
            vh.itemView.setOnLongClickListener(v -> {
                if (longClickListener != null) {
                    longClickListener.onLongClick(item);
                    return true;
                }
                return false;
            });
        }

        static void setBadgeStyle(TextView tvBadge, SettingType type) {
            GradientDrawable gd = new GradientDrawable();
            float r = tvBadge.getContext().getResources().getDisplayMetrics().density * 6;
            gd.setCornerRadius(r);
            int bgColor;
            int textColor;
            switch (type) {
                case GLOBAL -> {
                    bgColor = 0x332196F3;
                    textColor = 0xFF64B5F6;
                }
                case SECURE -> {
                    bgColor = 0x33FF9800;
                    textColor = 0xFFFFB74D;
                }
                case SYSTEM -> {
                    bgColor = 0x334CAF50;
                    textColor = 0xFF81C784;
                }
                case PROP -> {
                    bgColor = 0x339C27B0;
                    textColor = 0xFFCE93D8;
                }
                default -> {
                    bgColor = 0x33888888;
                    textColor = 0xFFD0D7DE;
                }
            }
            gd.setColor(bgColor);
            tvBadge.setBackground(gd);
            tvBadge.setTextColor(textColor);
        }

        @Override
        public int getItemCount() {
            return (showHeader ? 1 : 0) + items.size();
        }

        static class HeaderVH extends RecyclerView.ViewHolder {
            HeaderVH(@NonNull View itemView) {
                super(itemView);
            }
        }

        static class ItemVH extends RecyclerView.ViewHolder {
            final TextView tvKey;
            final TextView tvValue;
            final TextView tvBadge;
            final ImageView ivFavorite;

            ItemVH(@NonNull View itemView) {
                super(itemView);
                tvKey = itemView.findViewById(R.id.tvKey);
                tvValue = itemView.findViewById(R.id.tvValue);
                tvBadge = itemView.findViewById(R.id.tvBadge);
                ivFavorite = itemView.findViewById(R.id.ivFavorite);
            }
        }
    }
}
