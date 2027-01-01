package io.github.abdurazaaqmohammed.ui.editor.core;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceScreen;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.i18n.TranslationViews;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.components.SettingsPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.editor.symbols.SymbolDrawerActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.EditFloatingMenusActivity;

public class EditorSettingsActivity extends BaseActivity {

    private static final String STATE_CONTAINER_ID = "editor_settings_container_id";
    private static final String STATE_SEARCH_QUERY = "editor_settings_search_query";

    private int preferenceContainerId;
    private TextInputLayout searchField;
    private TextInputEditText searchInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        CharSequence searchLabel = getString(R.string.search);
        searchField = MpFields.outlinedText(this, searchLabel, null, false);
        searchField.setEndIconMode(TextInputLayout.END_ICON_CLEAR_TEXT);
        searchInput = (TextInputEditText) searchField.getEditText();
        if (searchInput == null) {
            throw new IllegalStateException("Search field is missing its editor");
        }
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);

        int horizontalPadding = UiButtons.dp(this, 16);
        int verticalPadding = UiButtons.dp(this, 8);
        LinearLayout searchHeader = new LinearLayout(this);
        searchHeader.setOrientation(LinearLayout.VERTICAL);
        searchHeader.setPadding(horizontalPadding, verticalPadding, horizontalPadding, verticalPadding);
        searchHeader.addView(searchField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        preferenceContainerId = savedInstanceState != null
                ? savedInstanceState.getInt(STATE_CONTAINER_ID, View.NO_ID) : View.NO_ID;
        if (preferenceContainerId == View.NO_ID) {
            preferenceContainerId = View.generateViewId();
        }
        FrameLayout container = new FrameLayout(this);
        container.setId(preferenceContainerId);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(searchHeader, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(container, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f));

        SettingsPageScaffold scaffold = SettingsPageScaffold.bind(
                this, getString(R.string.editor_settings), body);
        scaffold.actions().setVisibility(View.GONE);
        scaffold.toolbar().setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        scaffold.toolbar().setNavigationIconTint(scaffold.onSurfaceColor());
        scaffold.toolbar().setNavigationContentDescription(
                androidx.appcompat.R.string.abc_action_bar_up_description);
        scaffold.toolbar().setNavigationOnClickListener(v -> onSupportNavigateUp());

        SettingsFragment restoredFragment = (SettingsFragment) getSupportFragmentManager()
                .findFragmentById(preferenceContainerId);
        SettingsFragment fragment = restoredFragment != null ? restoredFragment : new SettingsFragment();
        if (restoredFragment == null) {
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(preferenceContainerId, fragment)
                    .commit();
        }

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                fragment.filterPreferences(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                fragment.filterPreferences(v.getText().toString());
                return true;
            }
            return false;
        });

        String query = savedInstanceState != null
                ? savedInstanceState.getString(STATE_SEARCH_QUERY, "") : "";
        searchInput.setText(query);
        searchInput.setSelection(searchInput.length());
        fragment.filterPreferences(query);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putInt(STATE_CONTAINER_ID, preferenceContainerId);
        outState.putString(STATE_SEARCH_QUERY, searchInput.getText().toString());
        super.onSaveInstanceState(outState);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    public static class SettingsFragment extends PreferenceFragmentCompat {

        private String searchQuery = "";
        private boolean preferencesInitialized;

        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            getPreferenceManager().setSharedPreferencesName("editor_prefs");
            setPreferencesFromResource(R.xml.editor_preferences, rootKey);
            androidx.preference.DropDownPreference themePref = findPreference("pref_theme");
            if (themePref != null && !getPreferenceManager().getSharedPreferences()
                    .contains("pref_theme")) {
                themePref.setValue(EditorColorSchemes.effectiveKey(requireContext()));
            }
            TranslationViews.translatePreferences(getPreferenceScreen(), requireContext().getResources());

            Preference floatingMenu = findPreference("edit_floating_menus");
            if (floatingMenu != null) {
                floatingMenu.setOnPreferenceClickListener(pref -> {
                    startActivity(new Intent(getActivity(), EditFloatingMenusActivity.class));
                    return true;
                });
            }

            EditTextPreference tabSizePref = findPreference("pref_tab_size");
            if (tabSizePref != null) {
                tabSizePref.setOnBindEditTextListener(et -> et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER));
            }

            PreferenceCategory aiCategory = findPreference("gemini_ai_category");
            if (aiCategory != null) {
                if (requireActivity().getIntent().getBooleanExtra("from_dex", false)) {
                    setupAiPreferences();
                } else {
                    getPreferenceScreen().removePreference(aiCategory);
                }
            }
            preferencesInitialized = true;
            filterPreferences(searchQuery);
        }

        public void filterPreferences(String query) {
            searchQuery = query == null ? "" : query;
            if (!preferencesInitialized) return;
            PreferenceScreen screen = getPreferenceScreen();
            if (screen == null) return;
            boolean empty = query == null || query.trim().isEmpty();
            String q = empty ? "" : query.trim().toLowerCase();

            for (int i = 0; i < screen.getPreferenceCount(); i++) {
                Preference p = screen.getPreference(i);
                if (p instanceof PreferenceCategory) {
                    PreferenceCategory cat = (PreferenceCategory) p;
                    int visibleCount = 0;
                    for (int j = 0; j < cat.getPreferenceCount(); j++) {
                        Preference child = cat.getPreference(j);
                        boolean matches = empty || matchesQuery(child, q);
                        child.setVisible(matches);
                        if (matches) visibleCount++;
                    }
                    cat.setVisible(empty || visibleCount > 0);
                } else {
                    p.setVisible(empty || matchesQuery(p, q));
                }
            }
        }

        private boolean matchesQuery(Preference p, String q) {
            CharSequence title = p.getTitle();
            CharSequence summary = p.getSummary();
            return (title != null && title.toString().toLowerCase().contains(q)) ||
                   (summary != null && summary.toString().toLowerCase().contains(q));
        }

        private void showSnack(CharSequence msg) {
            Activity a = getActivity();
            if (a != null && !a.isFinishing() && !a.isDestroyed()) {
                io.github.abdurazaaqmohammed.ui.common.components.MpFeedback.show(
                        a, msg, a.findViewById(R.id.bottomBar));
            }
        }

        private void setupAiPreferences() {
            EditTextPreference apiKeyPref = findPreference("gemini_api_key");
            if (apiKeyPref != null) {
                apiKeyPref.setOnPreferenceChangeListener((preference, newValue) -> {
                    String apiKey = ((String) newValue).trim();
                    if (apiKey.isEmpty()) {
                        showSnack("Input key");
                        return false;
                    }
                    preference.setSummary(formatApiKeySummary(apiKey));
                    return true;
                });
                String currentApiKey = apiKeyPref.getText();
                if (currentApiKey != null) {
                    apiKeyPref.setSummary(formatApiKeySummary(currentApiKey));
                }
            }

            Preference refreshPref = findPreference("gemini_refresh_models");
            if (refreshPref != null) {
                refreshPref.setOnPreferenceClickListener(preference -> {
                    refreshGeminiModels();
                    return true;
                });
            }

            Preference websitePref = findPreference("gemini_website");
            if (websitePref != null) {
                websitePref.setOnPreferenceClickListener(preference -> {
                    openGeminiWebsite();
                    return true;
                });
            }

            refreshGeminiModels(false);
        }

        private void refreshGeminiModels() {
            refreshGeminiModels(true);
        }

        private void refreshGeminiModels(boolean manual) {
            Context ctx = getContext();
            if (ctx == null) return;
            if (io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SettingsFragment.getChatGptApiKey(ctx).trim().isEmpty()) {
                if (manual) showSnack("Set API key first");
                return;
            }
            if (manual) showSnack("Fetching models");
            io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SettingsFragment.fetchGeminiModels(ctx, models -> {
                Activity a = getActivity();
                if (a == null || !isAdded()) return;
                io.github.abdurazaaqmohammed.util.misc.AppExecutors.runOnUiIfAlive(a, () -> {
                    if (models.isEmpty()) {
                        if (manual) showSnack("No Gemini models found");
                        return;
                    }
                    ListPreference modelPref = findPreference("gemini_model");
                    if (modelPref != null) {
                        String[] vals = models.toArray(new String[0]);
                        modelPref.setEntries(vals);
                        modelPref.setEntryValues(vals);
                        String cur = modelPref.getValue();
                        if (cur == null || !models.contains(cur)) {
                            String fallback = io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SettingsFragment.getGeminiModel(a);
                            modelPref.setValue(models.contains(fallback) ? fallback : models.get(0));
                        }
                    }
                    if (manual) showSnack(models.size() + " models loaded");
                });
            });
        }

        private static String formatApiKeySummary(String apiKey) {
            return apiKey.isEmpty() ? "API Key not set" :
                    "••••••••" + apiKey.substring(Math.max(0, apiKey.length() - 4));
        }

        private void openGeminiWebsite() {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://aistudio.google.com/app/u/0/apikey")));
            } catch (Exception e) {
                showSnack("No browser found");
            }
        }

        @Override
        public boolean onPreferenceTreeClick(Preference preference) {
            String key = preference.getKey();
            if ("pref_bottom_bar_buttons".equals(key)) {
                showBottomBarManagementDialog();
                return true;
            }
            return super.onPreferenceTreeClick(preference);
        }

        private void showBottomBarManagementDialog() {
            startActivity(new Intent(getContext(), SymbolDrawerActivity.class));
        }
    }
}
