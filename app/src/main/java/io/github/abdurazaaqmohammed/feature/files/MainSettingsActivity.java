package io.github.abdurazaaqmohammed.feature.files;

import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.card.MaterialCardView;

import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

public class MainSettingsActivity extends BaseActivity {

    private SettingsController controller;
    private SettingsController.ViewFinder viewFinder;
    private SettingsSearchController searchController;
    private NestedScrollView settingsScrollView;
    private MaterialCardView settingsSearchCard;
    private EditText settingsSearchInput;
    private ImageButton settingsSearchClear;
    private int touchSlop;
    private boolean searchPillDown;
    private float searchDownX;
    private float searchDownY;
    private final Rect tmpHitRect = new Rect();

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
        setContentView(R.layout.dialog_settings);

        MaterialToolbar toolbar = findViewById(R.id.settingsToolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        applyThemeSectionLabels();

        MainActivity host = resolveHost();
        ViewGroup sectionsContainer = findViewById(R.id.settingsSectionsContainer);
        viewFinder = new SingleRootView(sectionsContainer);
        controller = new SettingsController(this, host, this::launchExternalSetting);
        controller.attach(viewFinder);

        setupFloatingSearch(sectionsContainer);
    }

    private void applyThemeSectionLabels() {
        applyPackLabel(R.id.sectionHeaderGeneral, "tab.general");
        applyPackLabel(R.id.sectionHeaderFiles, "tab.files");
        applyPackLabel(R.id.sectionHeaderRoot, "tab.root");
        applyPackLabel(R.id.sectionHeaderBehavior, "tab.behavior");
        applyPackLabel(R.id.sectionHeaderOther, "tab.other");
    }

    private void applyPackLabel(int headerId, String themeKey) {
        TextView tv = findViewById(headerId);
        if (tv != null) {
            tv.setText(ThemeRegistry.packLabel(this, themeKey, tv.getText()));
        }
    }

    private void setupFloatingSearch(ViewGroup sectionsContainer) {
        NestedScrollView scrollView = findViewById(R.id.settingsScrollView);
        MaterialCardView searchCard = findViewById(R.id.settingsSearchCard);
        EditText searchInput = findViewById(R.id.settingsSearchInput);
        TextView searchCount = findViewById(R.id.settingsSearchCount);
        ImageButton searchClear = findViewById(R.id.settingsSearchClear);
        View emptyView = findViewById(R.id.settingsSearchEmpty);

        settingsScrollView = scrollView;
        settingsSearchCard = searchCard;
        settingsSearchInput = searchInput;
        settingsSearchClear = searchClear;
        touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();

        searchController = new SettingsSearchController(sectionsContainer, emptyView, searchCount, scrollView);

        float density = getResources().getDisplayMetrics().density;
        int topGap = Math.round(16 * density);
        searchCard.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int desiredTop = v.getHeight() + topGap;
            if (desiredTop > topGap && scrollView.getPaddingTop() != desiredTop) {
                scrollView.setPadding(scrollView.getPaddingLeft(), desiredTop,
                        scrollView.getPaddingRight(), scrollView.getPaddingBottom());
            }
        });

        float restElevation = 2f * density;
        float scrolledElevation = 6f * density;
        scrollView.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener)
                (v, scrollX, scrollY, oldScrollX, oldScrollY) ->
                        searchCard.setCardElevation(scrollY > 0 ? scrolledElevation : restElevation));

        final float[] touchDownY = {0f};
        scrollView.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                touchDownY[0] = event.getY();
            } else if (action == MotionEvent.ACTION_MOVE && searchInput.hasFocus()
                    && Math.abs(event.getY() - touchDownY[0]) > touchSlop) {
                searchInput.clearFocus();
                hideKeyboard(searchInput);
            }
            return false;
        });

        searchCard.setOnClickListener(v -> {
            searchInput.requestFocus();
            showKeyboard(searchInput);
        });

        OnBackPressedCallback clearSearchBack = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                searchInput.setText("");
                searchInput.clearFocus();
                hideKeyboard(searchInput);
            }
        };
        getOnBackPressedDispatcher().addCallback(this, clearSearchBack);

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String query = s == null ? "" : s.toString();
                boolean hasQuery = !TextUtils.isEmpty(query.trim());
                searchClear.setVisibility(TextUtils.isEmpty(query) ? View.GONE : View.VISIBLE);
                clearSearchBack.setEnabled(hasQuery);
                searchController.filter(query);
            }
        });

        searchClear.setOnClickListener(v -> {
            searchInput.setText("");
            searchInput.requestFocus();
        });

        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                v.clearFocus();
                hideKeyboard(v);
                return true;
            }
            return false;
        });

        View pluginsHost = findViewById(R.id.settingsRoot);
        if (pluginsHost instanceof ViewGroup hostGroup) {
            hostGroup.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                @Override
                public void onChildViewAdded(View parent, View child) {
                    searchController.reapply();
                }

                @Override
                public void onChildViewRemoved(View parent, View child) {
                    searchController.reapply();
                }
            });
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (settingsSearchCard != null && settingsScrollView != null && settingsSearchInput != null) {
            int action = ev.getActionMasked();
            int rawX = Math.round(ev.getRawX());
            int rawY = Math.round(ev.getRawY());
            if (action == MotionEvent.ACTION_DOWN) {
                if (isPointInsideView(settingsSearchCard, rawX, rawY)) {
                    searchPillDown = true;
                    searchDownX = ev.getRawX();
                    searchDownY = ev.getRawY();
                    // Halt any running fling so tapping the floating search bar works immediately.
                    settingsScrollView.fling(0);
                    ViewCompat.stopNestedScroll(settingsScrollView, ViewCompat.TYPE_NON_TOUCH);
                } else {
                    searchPillDown = false;
                }
            } else if (action == MotionEvent.ACTION_MOVE && searchPillDown) {
                if (Math.hypot(ev.getRawX() - searchDownX, ev.getRawY() - searchDownY) > touchSlop) {
                    searchPillDown = false;
                }
            } else if (action == MotionEvent.ACTION_UP && searchPillDown) {
                searchPillDown = false;
                boolean onClear = isPointInsideView(settingsSearchClear, rawX, rawY);
                boolean handled = super.dispatchTouchEvent(ev);
                if (!onClear) {
                    if (!settingsSearchInput.hasFocus()) {
                        settingsSearchInput.requestFocus();
                    }
                    settingsSearchInput.post(() -> showKeyboard(settingsSearchInput));
                } else if (settingsSearchInput.length() > 0) {
                    settingsSearchInput.setText("");
                }
                return handled;
            } else if (action == MotionEvent.ACTION_CANCEL) {
                searchPillDown = false;
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    private boolean isPointInsideView(@Nullable View view, int rawX, int rawY) {
        if (view == null || view.getVisibility() != View.VISIBLE) return false;
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        tmpHitRect.set(loc[0], loc[1], loc[0] + view.getWidth(), loc[1] + view.getHeight());
        return tmpHitRect.contains(rawX, rawY);
    }

    private void showKeyboard(View v) {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) {
            imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void hideKeyboard(View v) {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) {
            imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
        }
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
    }
}
