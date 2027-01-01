
/*
 * Dex-Editor-Android an Advanced Dex Editor for Android
 * Copyright 2024-26, developer-krushna
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are
 * met:
 *
 *     * Redistributions of source code must retain the above copyright
 * notice, this list of conditions and the following disclaimer.
 *     * Redistributions in binary form must reproduce the above
 * copyright notice, this list of conditions and the following disclaimer
 * in the documentation and/or other materials provided with the
 * distribution.
 *     * Neither the name of developer-krushna nor the names of its
 * contributors may be used to endorse or promote products derived from
 * this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
 * "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
 * LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
 * A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
 * OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
 * LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 * DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
 * THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.


 *     Please contact Krushna by email mt.modder.hub@gmail.com if you need
 *     additional information or have any questions
 */

package io.github.abdurazaaqmohammed.ui.editor.dex.fragment;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;

import io.github.abdurazaaqmohammed.util.io.CopyUtil;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.codehasan.colorpicker.extensions.Extensions;

import android.content.Context;
import android.content.Intent;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import android.widget.ScrollView;
import androidx.appcompat.widget.SwitchCompat;
import java.util.LinkedHashMap;
import java.util.concurrent.Future;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.HookSnippetGenerator;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Parcelable;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.SearchView;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.DialogFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.BufferedReader;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.ui.editor.dex.GraphDot.DrawFlowDiagram;
import io.github.abdurazaaqmohammed.ui.editor.dex.GraphDot.Method;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.AIOverViewActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.Smali2Java;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliFieldAccessParser;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliMethodBody;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliMethodInvokeParser;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.Notify_MT;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.DexUsageHelper;
import io.github.abdurazaaqmohammed.domain.editor.ApplyResult;
import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.domain.editor.dex.ClearMethod;
import io.github.abdurazaaqmohammed.domain.editor.dex.SmaliNavigationQuery;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;

/*
Author @developer-krushna
Code fixed comments by ChatGPT
*/


public class SmaliMethodFieldListFragment extends DialogFragment {
    private int dexVersion;
    private int editorLineNumber;
    private String lineNumber;
    private FastScrollerRecyclerView methodRecyclerView;
    private FastScrollerRecyclerView stringsRecyclerView;
    private Toolbar toolbar;
    private String savedMethodData = "";
    private String savedStringsData = "";
    private String searchQuery = "";
    private String smaliFilePath = "";
    private String className = "";
    private List<HashMap<String, Object>> methodOrFieldInfo = new ArrayList<>();
    private List<HashMap<String, Object>> stringListInfo = new ArrayList<>();
    private String fullClassName = "???";
    private final String smaliCallSyntax = "->";
    private static Typeface monoTypeface;

    private Typeface getMonoTypeface() {
        if (monoTypeface == null && getActivity() != null) {
            monoTypeface = Typeface.createFromAsset(getActivity().getAssets(), "fonts/mono.ttf");
        }
        return monoTypeface;
    }

    private boolean isFirstLoad = true;
    private final Handler loadHandler = AppExecutors.mainHandler();
    private final Runnable loadDataRunnable = new LoadDataRunnable();
    private int loadGeneration;
    private Future<?> loadTask;
    private DocumentSnapshot navigationSnapshot;

    // Update the UI with the smali file path, class name, editor line number, and dex version
    public void updateUi(String smaliFilePath, String className, int editorLineNumber, int dexVersion) {
        // File-based load: clear any snapshot stored by an earlier snapshot-based updateUi call.
        this.navigationSnapshot = null;
        this.smaliFilePath = smaliFilePath;
        this.className = className;
        this.editorLineNumber = editorLineNumber;
        this.dexVersion = dexVersion;
        this.isFirstLoad = true; // Always mark as first load to trigger data refresh from file

        if (isAdded() && methodRecyclerView != null && stringsRecyclerView != null) {
            // Refresh data if already showing
            new LoadDataRunnable().run();
        }
    }

    /** Updates navigation from one authoritative document snapshot. */
    public void updateUi(DocumentSnapshot snapshot, String className, int editorLineNumber, int dexVersion) {
        updateUi("", className, editorLineNumber, dexVersion);
        // Set the snapshot after the legacy call, which clears it.
        this.navigationSnapshot = snapshot;
    }

    @NonNull
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.list_method_layout, container, false);
        initialize(savedInstanceState, view);
        initializeLogic();
        return view;
    }

    private void initialize(Bundle savedInstanceState, View view) {
        toolbar = view.findViewById(R.id.toolbar);
        methodRecyclerView = view.findViewById(R.id.recyclerview_method_list);
        methodRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));

        stringsRecyclerView = view.findViewById(R.id.recyclerview_strings_list);
        stringsRecyclerView.setLayoutManager(new LinearLayoutManager(getContext()));

    }

    private void initializeLogic() {
//        if (getDialog() != null && getDialog().getWindow() != null) {
//            getDialog().getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
//            getDialog().getWindow().requestFeature(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
//        }

        enableSwipeViewToggle(methodRecyclerView, stringsRecyclerView);

        toolbar.setTitle(R.string.navigation);
        toolbar.inflateMenu(R.menu.smali_navigation_menu);

        Menu menu = toolbar.getMenu();
        MenuItem searchItem = menu.findItem(R.id.search);
        // Fragment.getTheme() is 0 unless setStyle() was called, so the old
        // comparison never matched and the icons were always white - invisible
        // on the light dialog surface.
        int tint = onSurfaceColor();
        MenuItem navSettings = menu.findItem(R.id.nav_menu_settings);
        if (navSettings != null && navSettings.getIcon() != null) {
            DrawableCompat.setTint(navSettings.getIcon(), tint);
        }
        DrawableCompat.setTint(menu.findItem(R.id.strings_list).getIcon(), tint);
        DrawableCompat.setTint(menu.findItem(R.id.close).getIcon(), tint);
        DrawableCompat.setTint(searchItem.getIcon(), tint);
        searchItem.setVisible(true);

        SearchView searchView = (SearchView) searchItem.getActionView();
        if (searchView != null) {
			searchView.setQueryHint("Search");
			searchView.setMaxWidth(Integer.MAX_VALUE);
			searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
				@Override
				public boolean onQueryTextSubmit(String query) {
					searchQuery = query;
					if (stringsRecyclerView.getVisibility() == View.VISIBLE) {
						performStringsSearch(searchQuery);
					} else {
						performSearch(searchQuery);
					}
					return false;
				}

				@Override
				public boolean onQueryTextChange(String newText) {
					searchQuery = newText;
					if (stringsRecyclerView.getVisibility() == View.VISIBLE) {
						performStringsSearch(searchQuery);
					} else {
						performSearch(searchQuery);
					}
					return true;
				}
			});
		}
        if (isFirstLoad) {
            loadHandler.postDelayed(loadDataRunnable, 200L);
            isFirstLoad = false;
        } else {
            // Restore adapters without reloading
            methodRecyclerView.setAdapter(new MethodListAdapter(methodOrFieldInfo));
            stringsRecyclerView.setAdapter(new StringListAdapter(stringListInfo));
            restoreRecyclerViewState();
        }

        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.nav_menu_settings) {
                showNavMenuPreferencesDialog();
                return true;
            }
            if (item.getItemId() == R.id.close) {
                saveCurrentState(); // Save state before dismissing
                dismiss();
                return true;
            }
            if (item.getItemId() == R.id.strings_list) {
                if (!stringListInfo.isEmpty()) {
                    if (stringsRecyclerView.getVisibility() == View.VISIBLE) {
                        hideViewAndShowViewWithAnimation(stringsRecyclerView, methodRecyclerView);
                        item.setTitle(R.string.show_strings);
                    } else {
                        hideViewAndShowViewWithAnimation(methodRecyclerView, stringsRecyclerView);
                        item.setTitle(R.string.show_methods);
                    }
                } else {
                    Activity _context = getActivity();
                    MpFeedback.show(_context, "No strings found", null);
                }
                return true;
            }
            return false;
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        if (dialog != null) {
            // Get screen width
            DisplayMetrics displayMetrics = new DisplayMetrics();
            requireActivity().getWindowManager().getDefaultDisplay().getMetrics(displayMetrics);

            // Set fixed width (80% of screen width)
            int dialogWidth = (int) (displayMetrics.widthPixels * 0.8);

            // Height will WRAP_CONTENT automatically
            Objects.requireNonNull(dialog.getWindow()).setLayout(dialogWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        // Keep the sheet on the same surface as the rest of the editor. The
        // window is transparent, so the visible colour comes from the layout's
        // ?attr/colorSurface, which used to resolve to black.
        View root = getView();
        if (root != null) {
            root.setBackgroundTintList(ColorStateList.valueOf(
                    themeColor(com.google.android.material.R.attr.colorSurface, 0xFFFFFBFE)));
        }
    }

    private void saveCurrentState() {
        if (!(getActivity() instanceof DexEditorActivity activity)
                || methodRecyclerView == null || stringsRecyclerView == null) return;
        // Save RecyclerView scroll states
        if (methodRecyclerView.getAdapter() != null && methodRecyclerView.getLayoutManager() != null) {
            activity.methodRecyclerViewState = methodRecyclerView.getLayoutManager().onSaveInstanceState();
        }
        if (stringsRecyclerView.getAdapter() != null && stringsRecyclerView.getLayoutManager() != null) {
            activity.stringsRecyclerViewState = stringsRecyclerView.getLayoutManager().onSaveInstanceState();
        }
        if (methodRecyclerView.getAdapter() != null)
            activity.wasStringsVisible = stringsRecyclerView.getVisibility() == View.VISIBLE;
    }

    public void restorePreviousState(Parcelable methodState, Parcelable stringsState, boolean wasStringsVisible) {
        if (!isAdded() || toolbar == null || methodRecyclerView == null || stringsRecyclerView == null) return;
        // Restore visibility
        MenuItem item = toolbar.getMenu().findItem(R.id.strings_list);
        if (wasStringsVisible) {
            methodRecyclerView.setVisibility(View.GONE);
            stringsRecyclerView.setVisibility(View.VISIBLE);
            item.setTitle(R.string.show_methods);
        } else {
            methodRecyclerView.setVisibility(View.VISIBLE);
            stringsRecyclerView.setVisibility(View.GONE);
            item.setTitle(R.string.show_strings);
        }

        // Restore scroll positions
        if (methodState != null) {
            if (methodRecyclerView.getLayoutManager() != null) {
                methodRecyclerView.getLayoutManager().onRestoreInstanceState(methodState);
            }
        }
        if (stringsState != null) {
            if (stringsRecyclerView.getLayoutManager() != null) {
                stringsRecyclerView.getLayoutManager().onRestoreInstanceState(stringsState);
            }
        }
    }

    private void restoreRecyclerViewState() {
        if (!(getActivity() instanceof DexEditorActivity activity) || !isAdded()) return;
        restorePreviousState(activity.methodRecyclerViewState, activity.stringsRecyclerViewState, activity.wasStringsVisible);
    }

    @Override
    public void onDestroyView() {
        saveCurrentState(); // Save state when dialog is dismissed
        ++loadGeneration;
        loadHandler.removeCallbacks(loadDataRunnable);
        if (loadTask != null) loadTask.cancel(true);
        loadTask = null;
        methodRecyclerView = null;
        stringsRecyclerView = null;
        toolbar = null;
        isFirstLoad = true;
        super.onDestroyView();
    }

    @SuppressLint("NotifyDataSetChanged")
    public void performSearch(final String _charSeq) {
        if (methodRecyclerView == null || !isAdded()) return;
        try {
            methodOrFieldInfo.clear();
            methodOrFieldInfo = new Gson().fromJson(savedMethodData, new TypeToken<ArrayList<HashMap<String, Object>>>() {
            }.getType());
            int mapNumber = methodOrFieldInfo.size();
            int currentIndex = mapNumber - 1;
            for (int i = 0; i < mapNumber; i++) {
                String methodName = Objects.requireNonNull(methodOrFieldInfo.get(currentIndex).get("MethodOrFieldName")).toString();
                if (!(_charSeq.length() > methodName.length()) && methodName.toLowerCase().contains(_charSeq.toLowerCase())) {

                } else {
                    methodOrFieldInfo.remove(currentIndex);
                }
                currentIndex--;
            }
            methodRecyclerView.setAdapter(new MethodListAdapter(methodOrFieldInfo));
            if (methodRecyclerView.getAdapter() != null) {
                methodRecyclerView.getAdapter().notifyDataSetChanged();
            }

        } catch (NullPointerException ignored) {
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    public void performStringsSearch(final String _charSeq) {
        if (stringsRecyclerView == null || !isAdded()) return;
        try {
            stringListInfo.clear();
            stringListInfo = new Gson().fromJson(savedStringsData, new TypeToken<ArrayList<HashMap<String, Object>>>() {
            }.getType());
            int mapNumber = stringListInfo.size();
            int currentIndex = mapNumber - 1;
            for (int i = 0; i < mapNumber; i++) {
                String stringName = Objects.requireNonNull(stringListInfo.get(currentIndex).get("StringName")).toString();
                if (!(_charSeq.length() > stringName.length()) && stringName.toLowerCase().contains(_charSeq.toLowerCase())) {

                } else {
                    stringListInfo.remove(currentIndex);
                }
                currentIndex--;
            }
            stringsRecyclerView.setAdapter(new StringListAdapter(stringListInfo));
            if (stringsRecyclerView.getAdapter() != null) {
                stringsRecyclerView.getAdapter().notifyDataSetChanged();
            }

        } catch (NullPointerException ignored) {
        }
    }

    @NonNull
	private GradientDrawable createHolderBackground(int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setCornerRadius(50);
        drawable.setColor(color);
        return drawable;
    }

    /** Resolves a Material colour attribute of the activity theme. */
    private int themeColor(int attr, int fallback) {
        Context ctx = getContext();
        if (ctx == null) return fallback;
        try {
            TypedValue value = new TypedValue();
            if (ctx.getTheme().resolveAttribute(attr, value, true)) {
                if (value.resourceId != 0) {
                    int color = ContextCompat.getColor(ctx, value.resourceId);
                    if (color != 0) return color;
                }
                if (value.data != 0) return value.data;
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    /** colorOnSurface of the activity theme. */
    private int onSurfaceColor() {
        int resolved = themeColor(com.google.android.material.R.attr.colorOnSurface, 0);
        if (resolved != 0) return resolved;
        return themeColor(android.R.attr.textColorPrimary, 0xFF1C1B1F);
    }

    /**
     * Highlight for the currently selected row. The old saturated cyan was far
     * too loud against the dialog surface; a material secondary-container tone
     * reads as "selected" without shouting.
     */
    private int selectionHighlightColor() {
        return themeColor(com.google.android.material.R.attr.colorSecondaryContainer, 0xFFD6E3F0);
    }

    /** Badge tint for class rows in the method/field list. */
    private int classBadgeColor() {
        return themeColor(androidx.appcompat.R.attr.colorPrimary, 0xFF3860AF);
    }

    /** Badge tint for field rows in the method/field list. */
    private int fieldBadgeColor() {
        return themeColor(com.google.android.material.R.attr.colorTertiary, 0xFFFB8C00);
    }

    /** Badge tint for method rows in the method/field list. */
    private int methodBadgeColor() {
        return themeColor(com.google.android.material.R.attr.colorError, 0xFFE53935);
    }

    /** Badge tint for string rows in the string list. */
    private int stringBadgeColor() {
        return themeColor(com.google.android.material.R.attr.colorPrimaryContainer, 0xFF40AD3E);
    }

    // Update the editor line number in the parent activity or current fragment
    public void updateEditorLineNumber(String lineNumber) {
        if (getActivity() instanceof DexEditorActivity activity) {
            UnifiedEditorFragment editorFragment = activity.getCurrentFragment();
            if (editorFragment != null) {
                editorFragment._updateEditorLineNumber(lineNumber);
            }
        } else if (getActivity() instanceof DialogLineNumberListener) {
            ((DialogLineNumberListener) getActivity())._updateEditorLineNumber(lineNumber);
        }
    }

    private void showNavMenuPreferencesDialog() {
        Activity activity = getActivity();
        if (activity == null || activity.isFinishing()) return;

        UiStorePort.Store prefs = ServiceLocator.get().uiStore().open("smali_nav_menu_prefs");
        Map<String, SwitchCompat> switchMap = new LinkedHashMap<>();

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dpToPx(16);
        root.setPadding(pad, dpToPx(8), pad, dpToPx(16));

        // 1. Class section
        addNavSectionHeader(root, getString(R.string.nav_section_class));
        addNavSwitchRow(root, switchMap, "nav_class_find_usages", getString(R.string.find_usages), prefs.getBoolean("nav_class_find_usages", true));
        addNavSwitchRow(root, switchMap, "nav_class_find_subclasses", getString(R.string.find_subclasses), prefs.getBoolean("nav_class_find_subclasses", true));
        addNavSwitchRow(root, switchMap, "nav_class_copy_signature", getString(R.string.copy_class_signature), prefs.getBoolean("nav_class_copy_signature", true));
        addNavSwitchRow(root, switchMap, "nav_class_copy_frida", getString(R.string.copy_as_frida_snippet), prefs.getBoolean("nav_class_copy_frida", true));
        addNavSwitchRow(root, switchMap, "nav_class_copy_xposed", getString(R.string.copy_as_xposed_snippet), prefs.getBoolean("nav_class_copy_xposed", true));

        // 2. Fields section
        addNavSectionHeader(root, getString(R.string.nav_section_fields));
        addNavSwitchRow(root, switchMap, "nav_field_find_usages", getString(R.string.find_usages), prefs.getBoolean("nav_field_find_usages", true));
        addNavSwitchRow(root, switchMap, "nav_field_copy_signature", getString(R.string.copy_field_signature), prefs.getBoolean("nav_field_copy_signature", true));
        addNavSwitchRow(root, switchMap, "nav_field_copy_get_code", getString(R.string.copy_field_get_code), prefs.getBoolean("nav_field_copy_get_code", true));
        addNavSwitchRow(root, switchMap, "nav_field_copy_put_code", getString(R.string.copy_field_put_code), prefs.getBoolean("nav_field_copy_put_code", true));
        addNavSwitchRow(root, switchMap, "nav_field_copy_frida", getString(R.string.copy_as_frida_snippet), prefs.getBoolean("nav_field_copy_frida", true));
        addNavSwitchRow(root, switchMap, "nav_field_copy_xposed", getString(R.string.copy_as_xposed_snippet), prefs.getBoolean("nav_field_copy_xposed", true));

        // 3. Method section
        addNavSectionHeader(root, getString(R.string.nav_section_method));
        addNavSwitchRow(root, switchMap, "nav_method_find_usages", getString(R.string.find_usages), prefs.getBoolean("nav_method_find_usages", true));
        addNavSwitchRow(root, switchMap, "nav_method_find_overrides", getString(R.string.find_overriding_methods), prefs.getBoolean("nav_method_find_overrides", true));
        addNavSwitchRow(root, switchMap, "nav_method_copy_signature", getString(R.string.copy_method_signature), prefs.getBoolean("nav_method_copy_signature", true));
        addNavSwitchRow(root, switchMap, "nav_method_copy_code", getString(R.string.copy_method_code), prefs.getBoolean("nav_method_copy_code", true));
        addNavSwitchRow(root, switchMap, "nav_method_copy_invoke_code", getString(R.string.copy_method_invoke_code), prefs.getBoolean("nav_method_copy_invoke_code", true));
        addNavSwitchRow(root, switchMap, "nav_method_copy_frida", getString(R.string.copy_as_frida_snippet), prefs.getBoolean("nav_method_copy_frida", true));
        addNavSwitchRow(root, switchMap, "nav_method_copy_xposed", getString(R.string.copy_as_xposed_snippet), prefs.getBoolean("nav_method_copy_xposed", true));
        addNavSwitchRow(root, switchMap, "nav_method_view_flowchart", getString(R.string.view_flowchart), prefs.getBoolean("nav_method_view_flowchart", true));
        addNavSwitchRow(root, switchMap, "nav_method_smali_to_java", getString(R.string.smali_to_java), prefs.getBoolean("nav_method_smali_to_java", true));
        addNavSwitchRow(root, switchMap, "nav_method_clear_code", getString(R.string.clear_method), prefs.getBoolean("nav_method_clear_code", true));

        int backgroundInset = dpToPx(24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        AlertDialog navDialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.nav_menu_title)
                .setView(KeyboardUtil.boundedScroll(dialogContext, root))
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    UiStorePort.Store.Editor editor = prefs.edit();
                    for (Map.Entry<String, SwitchCompat> entry : switchMap.entrySet()) {
                        editor.putBoolean(entry.getKey(), entry.getValue().isChecked());
                    }
                    editor.apply();
                })
                .setNegativeButton(android.R.string.cancel, null));
        DialogUtil.applyAppFont(navDialog);
    }

    private void addNavSectionHeader(LinearLayout root, String title) {
        TextView tv = new TextView(root.getContext());
        tv.setText(title);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextSize(15);
        AppFont.applyTo(tv);
        int primary = themeColor(com.google.android.material.R.attr.colorPrimary, 0xFF3860AF);
        tv.setTextColor(primary);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dpToPx(14), 0, dpToPx(6));
        tv.setLayoutParams(lp);
        root.addView(tv);
    }

    private void addNavSwitchRow(LinearLayout root, Map<String, SwitchCompat> switchMap,
                                 String key, String title, boolean isChecked) {
        Context context = root.getContext();
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(0, dpToPx(8), 0, dpToPx(8));

        TextView tv = new TextView(context);
        tv.setText(title);
        tv.setTextSize(14);
        tv.setTextColor(onSurfaceColor());
        AppFont.applyTo(tv);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        tv.setLayoutParams(textLp);

        SwitchCompat sw = new SwitchCompat(context);
        sw.setChecked(isChecked);
        sw.setClickable(false);
        sw.setFocusable(false);
        AppFont.applyTo(sw);
        row.setMinimumHeight(dpToPx(48));

        row.addView(tv);
        row.addView(sw);

        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> sw.setChecked(!sw.isChecked()));

        root.addView(row);
        switchMap.put(key, sw);
    }

    private int dpToPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density + 0.5f);
    }

    /*
     * Author - @developer-krushna
     * got idea from stack overflow and some fixes are made by AI
     */
    public static void slideOutLeft(final View view) {
        ObjectAnimator slideOut = ObjectAnimator.ofFloat(view, "translationX", 0, -view.getWidth());
        slideOut.setDuration(200); // Adjust duration as needed
        slideOut.setInterpolator(new AccelerateDecelerateInterpolator());

        slideOut.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                view.setVisibility(View.GONE);
            }
        });

        slideOut.start();
    }

    public static void slideInRight(final View view) {
        view.setVisibility(View.VISIBLE); // Make view visible before animation
        view.setTranslationX(-view.getWidth()); // Initially position off-screen

        ObjectAnimator slideIn = ObjectAnimator.ofFloat(view, "translationX", -view.getWidth(), 0);
        slideIn.setDuration(200); // Adjust duration as needed
        slideIn.setInterpolator(new AccelerateDecelerateInterpolator());

        slideIn.start();
    }

    public static void slideOutRight(final View view) {
        ObjectAnimator slideOut = ObjectAnimator.ofFloat(view, "translationX", 0, view.getWidth());
        slideOut.setDuration(200); // Adjust duration as needed
        slideOut.setInterpolator(new AccelerateDecelerateInterpolator());

        slideOut.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                view.setVisibility(View.GONE);
            }
        });

        slideOut.start();
    }

    public static void slideInLeft(final View view) {
        view.setVisibility(View.VISIBLE); // Make view visible before animation
        view.setTranslationX(view.getWidth()); // Initially position off-screen

        ObjectAnimator slideIn = ObjectAnimator.ofFloat(view, "translationX", view.getWidth(), 0);
        slideIn.setDuration(200); // Adjust duration as needed
        slideIn.setInterpolator(new AccelerateDecelerateInterpolator());

        slideIn.start();
    }

    public static void hideViewAndShowViewWithAnimation(final View viewToHide, final View viewToShow) {
		slideOutLeft(viewToHide);
		slideInRight(viewToShow);
	}

    public static void enableSwipeViewToggle(final View visibleView, final View hiddenView) {
        final boolean[] switched = {false};
        final int touchSlop = ViewConfiguration.get(visibleView.getContext()).getScaledTouchSlop();

        final GestureDetector gestureDetector = new GestureDetector(visibleView.getContext(), new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                // Don't consume onDown so the RecyclerView can still handle vertical scrolling
                return false;
            }

            @Override
            public boolean onFling(MotionEvent e1, @NonNull MotionEvent e2, float velocityX, float velocityY) {
                if (e1 == null || e2 == null) return false;

                float diffX = e2.getX() - e1.getX();
                float diffY = e2.getY() - e1.getY();

                // Sensitivity: Must be a clear horizontal swipe and exceed thresholds
                // MT Manager style: 2x more horizontal than vertical movement required
                if (Math.abs(diffX) > Math.abs(diffY) * 2 && Math.abs(diffX) > touchSlop * 3 && Math.abs(velocityX) > 500) {
                    if (diffX > 0) { // Swipe Right
                        if (switched[0]) {
                            slideOutRight(visibleView);
                            slideInLeft(hiddenView);
                            switched[0] = false;
                            return true;
                        }
                    } else { // Swipe Left
                        if (!switched[0]) {
                            slideOutLeft(visibleView);
                            slideInRight(hiddenView);
                            switched[0] = true;
                            return true;
                        }
                    }
                }
                return false;
            }
        });

        visibleView.setOnTouchListener(new View.OnTouchListener() {
            @SuppressLint("ClickableViewAccessibility")
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                gestureDetector.onTouchEvent(event);
                // Return false to allow the view (RecyclerView) to process its own scroll/click events
                return false;
            }
        });
    }




    // Generate and display a flowchart for the given method
    public void methodFlowChart(final String methodName) {
        final Activity activity = getActivity();
        if (activity == null || activity.isFinishing()) return;

        if (activity instanceof DexEditorActivity dexActivity) {
            String cleanedClassName = SmaliHelper.smali2OnlySlash(fullClassName);
            String title = SmaliHelper.extractSimpleName(fullClassName) + "." + _getTextBefore(methodName, "(");
            String subtitle = "(" + _getTextAfter(methodName, "(");

            // Check if tab already exists to avoid redundant generation
            for (int i = 0; i < dexActivity.tabs.size(); i++) {
                DexEditorActivity.EditorTab tab = dexActivity.tabs.get(i);
                if (tab.className.equals(cleanedClassName) && tab.title.equals(title) &&
                    tab.subtitle != null && tab.subtitle.equals(subtitle) && tab.type == 2) {
                    dexActivity.showEditor(i);
                    dismiss();
                    return;
                }
            }
        }
        
        dismiss(); // Close dialog fragment
        AppExecutors.mainHandler().postDelayed(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            AppExecutors.io().execute(new MethodFlowChartTask(activity, methodName)); // Start the flowchart generation task
        }, 200L);
    }

    // Helper method to get the text before a specific delimiter
    public String _getTextBefore(String text, String delimiter) {
        int index = text.indexOf(delimiter);
        return index != -1 ? text.substring(0, index) : "";
    }

    // Helper method to get the text after a specific delimiter
    public String _getTextAfter(String text, String delimiter) {
        int index = text.indexOf(delimiter);
        return index != -1 ? text.substring(index + delimiter.length()) : "";
    }

    // Convert Smali code to Java code for the given method
    public void smali2Java(final String methodName) {
        final Activity activity = getActivity();
        if (activity == null || activity.isFinishing()) return;

        if (activity instanceof DexEditorActivity dexActivity) {
            String cleanedClassName = SmaliHelper.smali2OnlySlash(fullClassName);
            String title = SmaliHelper.extractSimpleName(fullClassName) + "." + _getTextBefore(methodName, "(");

            // Check if tab already exists to avoid redundant decompilation
            for (int i = 0; i < dexActivity.tabs.size(); i++) {
                DexEditorActivity.EditorTab tab = dexActivity.tabs.get(i);
                if (tab.className.equals(cleanedClassName) && tab.title.equals(title) && tab.type == 1) {
                    dexActivity.showEditor(i);
                    dismiss();
                    return;
                }
            }
        }
        
        dismiss();
        AppExecutors.mainHandler().postDelayed(new SmaliToJavaTask(activity, methodName), 200L);
    }

    private String[] splitMethodTarget(String methodOrFieldName) {
        if (methodOrFieldName == null) return null;
        int paren = methodOrFieldName.indexOf('(');
        if (paren == -1) return null;
        return new String[]{methodOrFieldName.substring(0, paren), methodOrFieldName.substring(paren)};
    }

    private String[] splitFieldTarget(String methodOrFieldName) {
        if (methodOrFieldName == null) return null;
        int colon = methodOrFieldName.indexOf(':');
        if (colon == -1) return null;
        return new String[]{methodOrFieldName.substring(0, colon), methodOrFieldName.substring(colon + 1)};
    }

    private void findClassUsages(String slashClass) {
        DexEditorActivity activity = (DexEditorActivity) getActivity();
        if (activity == null || slashClass == null || slashClass.isEmpty()) return;
        dismiss();
        activity.searchClassUsages(slashClass);
    }

    private void findClassSubclasses(String slashClass) {
        DexEditorActivity activity = (DexEditorActivity) getActivity();
        if (activity == null || slashClass == null || slashClass.isEmpty()) return;
        dismiss();
        activity.searchSubclasses(slashClass);
    }

    private void showFieldUsageSubMenu(View anchor, String methodOrFieldName) {
        String[] parsed = splitFieldTarget(methodOrFieldName);
        if (parsed == null || getActivity() == null) return;
        PopupMenus.show(anchor, m -> {
            m.add(0, 23, 0, "Find all usages");
            m.add(0, 24, 1, "Find get usages");
            m.add(0, 25, 2, "Find put usages");
        }, item1 -> {
            DexEditorActivity activity = (DexEditorActivity) getActivity();
            if (activity == null) return false;
            String slashClass = SmaliHelper.smali2OnlySlash(fullClassName);
            int mode = item1.getItemId() == 24 ? 1 : item1.getItemId() == 25 ? 2 : 0;
            dismiss();
            activity.searchFieldUsages(slashClass, parsed[0], parsed[1], mode);
            return true;
        });
    }

    private void findMethodUsagesWithOverridePrompt(String methodOrFieldName) {
        String[] parsed = splitMethodTarget(methodOrFieldName);
        DexEditorActivity activity = (DexEditorActivity) getActivity();
        if (parsed == null || activity == null) return;
        String slashClass = SmaliHelper.smali2OnlySlash(fullClassName);
        String declaring = DexUsageHelper.toType(slashClass);
        int overrideCount = 0;
        try {
            if (activity.classTree != null) {
                List<ClassDef> all;
                synchronized (activity.classTree) {
                    all = new ArrayList<>(activity.classTree.getClassMap().values());
                }
                overrideCount = DexUsageHelper.findOverrides(declaring, parsed[0], parsed[1], all, activity.classTree.getClassMap()).size();
            }
        } catch (Exception ignored) {
        }
        final String mName = parsed[0];
        final String proto = parsed[1];
        final String sClass = slashClass;
        if (overrideCount > 0) {
            AlertDialog overrideDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                    .setTitle(R.string.find_usages)
                    .setMessage(activity.getString(R.string.overriding_methods_found, overrideCount))
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        DexEditorActivity a = (DexEditorActivity) getActivity();
                        dismiss();
                        if (a != null) a.searchMethodUsages(sClass, mName, proto, true);
                    })
                    .setNegativeButton(R.string.only_this_method, (d, w) -> {
                        DexEditorActivity a = (DexEditorActivity) getActivity();
                        dismiss();
                        if (a != null) a.searchMethodUsages(sClass, mName, proto, false);
                    })
                    .setNeutralButton(android.R.string.cancel, null));
            DialogUtil.applyAppFont(overrideDialog);
        } else {
            dismiss();
            activity.searchMethodUsages(slashClass, mName, proto, false);
        }
    }

    private void findMethodOverrides(String methodOrFieldName) {
        String[] parsed = splitMethodTarget(methodOrFieldName);
        DexEditorActivity activity = (DexEditorActivity) getActivity();
        if (parsed == null || activity == null) return;
        String slashClass = SmaliHelper.smali2OnlySlash(fullClassName);
        dismiss();
        activity.searchMethodOverrides(slashClass, parsed[0], parsed[1]);
    }

    private void clearMethod(HashMap<String, Object> item) {
        Activity act = getActivity();
        if (!(act instanceof DexEditorActivity) || item == null) return;
        Object targetObj = item.get("MethodOrFieldName");
        if (targetObj == null) return;
        String[] parsed = splitMethodTarget(targetObj.toString());
        if (parsed == null) return;
        String mName = parsed[0];
        String proto = parsed[1];
        String slashClass = SmaliHelper.smali2OnlySlash(fullClassName);
        DexEditorActivity activity = (DexEditorActivity) act;

        // Locate the target smali tab by class and type. The current tab can
        // be another class or a flowchart/java view, so never use it.
        int tabIndex = indexOfTabByClassAndType(activity, slashClass, 0);
        if (tabIndex < 0) {
            Notify_MT.Notify(activity, "Error", "Smali tab not found for class", "Close");
            return;
        }
        UnifiedEditorFragment target = activity.getFragmentAtIndex(tabIndex);
        EditorSession session = target != null ? target.editorSession() : null;
        if (session == null) {
            Notify_MT.Notify(activity, "Error", "Editor session not available", "Close");
            return;
        }

        final ProgressManager pd = new ProgressManager(activity, true)
                .setOperation(R.string.clearing_method)
                .setText(act.getString(R.string.clearing_method))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> task = AppExecutors.io().submit(() -> {
            try {
                DocumentSnapshot snapshot = session.document().snapshot();
                ClearMethod.Result result = ClearMethod.clear(
                        snapshot, snapshot.revision(), mName, proto, activity.dexVersion);
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;
                if (!result.applied()) {
                    String msg = result.failureMessage() != null
                            ? result.failureMessage() : String.valueOf(result.rejection());
                    reportClearError(activity, msg);
                    return;
                }
                ApplyResult applied = session.apply(result.batch());
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;
                if (!applied.applied()) {
                    reportClearError(activity, "Could not apply edit (" + applied.reason() + ")");
                    return;
                }
                final int clearedLine = findMethodLine(
                        session.document().snapshot(), mName + proto);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    try {
                        dismiss();
                    } catch (Exception ignored) {
                    }
                    target.projectFromDocument();
                    if (clearedLine >= 0) target.navigateTo(clearedLine, -1, null);
                    activity.refreshExplorerPage(1);
                    new LoadDataRunnable().run();
                    MpFeedback.show(activity, activity.getString(R.string.method_cleared), null);
                });
            } catch (Throwable e) {
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;
                reportClearError(activity, String.valueOf(e.getMessage()));
            } finally {
                pd.onFinished();
                pd.dismiss();
            }
        });
        pd.bindFuture(task);
    }

    /** Reports a clear-method failure on the UI thread. */
    private void reportClearError(Activity activity, String message) {
        final String msg = message != null ? message : "Failed";
        AppExecutors.runOnUiIfAlive(activity, () ->
                Notify_MT.Notify(activity, activity.getString(R.string.error), msg, activity.getString(R.string.close)));
    }

    // shortcut: DexEditorActivity lacks indexOfTabByClassAndType in this
    // baseline. Upgrade to the activity helper when its owning lane lands it.
    private static int indexOfTabByClassAndType(DexEditorActivity activity, String slashClass, int type) {
        for (int i = 0; i < activity.tabs.size(); i++) {
            DexEditorActivity.EditorTab tab = activity.tabs.get(i);
            if (tab.className.equals(slashClass) && tab.type == type) return i;
        }
        return -1;
    }

    /** Returns the 0-based line of the .method header containing the needle, or -1. */
    private static int findMethodLine(DocumentSnapshot snapshot, String needle) {
        try {
            String[] lines = snapshot.region(0, snapshot.length()).toString().split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                String t = lines[i].trim();
                if (t.startsWith(".method") && t.contains(needle)) return i;
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    public void showExceptionDlg(final Activity activity, final Exception e) {        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        AppExecutors.runOnUiIfAlive(activity, () -> Notify_MT.Notify(activity, activity.getString(R.string.error), e.getMessage(), activity.getString(R.string.close)));
    }

    public interface DialogLineNumberListener {
        void _updateEditorLineNumber(String lineNumber);
    }

    private class LoadDataRunnable implements Runnable {
        @Override
        public void run() {
            Activity activity = getActivity();
            if (!isAdded() || activity == null || activity.isFinishing() || activity.isDestroyed()
                    || methodRecyclerView == null || stringsRecyclerView == null) return;
            saveCurrentState(); // Save current scroll position before reloading data
            if (loadTask != null) loadTask.cancel(true);
            new LoadDataTask().execute();
        }
    }

    @SuppressLint("StaticFieldLeak")
    private class LoadDataTask {
        private final int generation = ++loadGeneration;
        private final String sourcePath = smaliFilePath;
        private String parsedClassName = fullClassName;

        void execute() {
            loadTask = AppExecutors.io().submit(() -> {
                final Map<String, List<HashMap<String, Object>>> results = doInBackground();
                if (!Thread.currentThread().isInterrupted()) loadHandler.post(() -> onPostExecute(results));
            });
        }

        protected Map<String, List<HashMap<String, Object>>> doInBackground() {
            Map<String, List<HashMap<String, Object>>> parsedDataMap = new HashMap<>();
            List<HashMap<String, Object>> methodInfoList = new ArrayList<>();
            List<HashMap<String, Object>> fieldInfoList = new ArrayList<>();
            List<HashMap<String, Object>> classInfoList = new ArrayList<>();
            List<HashMap<String, Object>> stringList = new ArrayList<>();

            if (navigationSnapshot != null) {
                parseFromSnapshot(methodInfoList, fieldInfoList, classInfoList, stringList);
                if (Thread.currentThread().isInterrupted()) return null;
            } else {
                // shortcut: Fallback parses the smali file. Remove it when no
                // caller uses the file-based updateUi path anymore.
                parseLegacyFile(methodInfoList, fieldInfoList, classInfoList, stringList);
            }

            // Add all parsed data to the map
            parsedDataMap.put("MethodInfo", methodInfoList);
            parsedDataMap.put("FieldInfo", fieldInfoList);
            parsedDataMap.put("ClassInfo", classInfoList);

            // Add the string list to the parsed data map
            parsedDataMap.put("StringInfo", stringList);
            return parsedDataMap;
        }

        /** Builds navigation rows from the authoritative document snapshot. */
        private void parseFromSnapshot(List<HashMap<String, Object>> methodInfoList,
                                       List<HashMap<String, Object>> fieldInfoList,
                                       List<HashMap<String, Object>> classInfoList,
                                       List<HashMap<String, Object>> stringList) {
            SmaliNavigationQuery.Result navigation = SmaliNavigationQuery.query(navigationSnapshot);
            for (SmaliNavigationQuery.MethodEntry method : navigation.methods) {
                HashMap<String, Object> methodInfo = new HashMap<>();
                methodInfo.put("MethodOrFieldName", method.name);
                methodInfo.put("FullMethodOrField", method.signature);
                methodInfo.put("StartLineNumber", method.startLine);
                methodInfo.put("EndLineNumber", method.endLine);
                methodInfoList.add(methodInfo);
            }
            for (SmaliNavigationQuery.FieldEntry field : navigation.fields) {
                HashMap<String, Object> fieldInfo = new HashMap<>();
                fieldInfo.put("MethodOrFieldName", field.name + ":" + field.type);
                fieldInfo.put("FullMethodOrField", field.signature);
                fieldInfo.put("StartLineNumber", field.line);
                fieldInfoList.add(fieldInfo);
            }
            for (SmaliNavigationQuery.StringEntry string : navigation.strings) {
                HashMap<String, Object> stringInfo = new HashMap<>();
                stringInfo.put("StringName", string.value);
                stringInfo.put("StartLineNumber", string.line);
                stringList.add(stringInfo);
            }
            addClassRow(classInfoList);
        }

        /**
         * Adds the single class row. SmaliNavigationQuery has no class entry.
         * Read the .class and .super header lines from the snapshot instead.
         */
        private void addClassRow(List<HashMap<String, Object>> classInfoList) {
            String text = navigationSnapshot.region(0, navigationSnapshot.length()).toString();
            String[] lines = text.split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                String trimmedLine = lines[i].trim();
                if (!trimmedLine.startsWith(".class") || !trimmedLine.endsWith(";")) continue;
                String[] tokens = trimmedLine.split("\\s+");
                parsedClassName = tokens[tokens.length - 1];
                String superClass = "";
                if (i + 1 < lines.length && lines[i + 1].trim().startsWith(".super")) {
                    String superLine = lines[i + 1].trim();
                    superClass = superLine.substring(superLine.indexOf(".super") + 7).trim();
                }
                HashMap<String, Object> classInfo = new HashMap<>();
                classInfo.put("MethodOrFieldName", parsedClassName);
                classInfo.put("StartLineNumber", i);
                classInfo.put("SuperClass", superClass);
                classInfoList.add(classInfo);
                return;
            }
        }

        private void parseLegacyFile(List<HashMap<String, Object>> methodInfoList,
                                     List<HashMap<String, Object>> fieldInfoList,
                                     List<HashMap<String, Object>> classInfoList,
                                     List<HashMap<String, Object>> stringList) {
            try (BufferedReader smaliFileReader = new BufferedReader(new FileReader(sourcePath))) {
                // Open the smali file for reading
                String currentLine;
                int currentLineNumber = 0;
                boolean isInsideMethod = false;
                String currentMethodName = "";
                String currentFullMethodSignature = "";
                int methodStartLine = -1;
                // A line read ahead of the loop (by the .class parser) that still
                // needs normal processing so it keeps the line numbering intact
                String pendingLine = null;

                // Read the smali file line by line
                while (true) {
                    if (Thread.currentThread().isInterrupted()) return;
                    if (pendingLine != null) {
                        currentLine = pendingLine;
                        pendingLine = null;
                    } else {
                        currentLine = smaliFileReader.readLine();
                    }
                    if (currentLine == null) break;
                    currentLineNumber++;
                    String trimmedLine = currentLine.trim();

                    // Skip empty lines
                    if (trimmedLine.isEmpty()) {
                        continue;
                    }

                    // Extract strings
                    if (trimmedLine.startsWith("const-string") || trimmedLine.startsWith("const-string/jumbo")) {
                        int startIndex = trimmedLine.indexOf("\"");
                        int endIndex = trimmedLine.lastIndexOf("\"");
                        if (startIndex != -1 && endIndex != -1) {
                            String extractedString = trimmedLine.substring(startIndex + 1, endIndex);

                            HashMap<String, Object> stringInfo = new HashMap<>();
                            stringInfo.put("StringName", extractedString);
                            stringInfo.put("StartLineNumber", currentLineNumber - 1);
                            stringList.add(stringInfo);
                        }
                    }

                    // Split the line into tokens for easier parsing
                    String[] tokens = trimmedLine.split("\\s+");

                    // Check if the line defines a method
                    if (tokens[0].equals(".method")) {
                        isInsideMethod = true;
                        currentMethodName = tokens[tokens.length - 1]; // Last token is the method name
                        currentFullMethodSignature = currentLine.trim(); // Store full method signature
                        methodStartLine = currentLineNumber - 1;
                    }
                    // Check if the line ends a method
                    else if (tokens.length > 1 && tokens[0].equals(".end") && tokens[1].equals("method")) {
                        if (isInsideMethod && methodStartLine != -1) {
                            // Create a method info entry
                            HashMap<String, Object> methodInfo = new HashMap<>();
                            methodInfo.put("MethodOrFieldName", currentMethodName); // Original behavior
                            methodInfo.put("FullMethodOrField", currentFullMethodSignature); // New full signature
                            methodInfo.put("StartLineNumber", methodStartLine);
                            methodInfo.put("EndLineNumber", currentLineNumber - 1);
                            methodInfoList.add(methodInfo);

                            // Reset method tracking variables
                            isInsideMethod = false;
                            currentMethodName = "";
                            currentFullMethodSignature = "";
                            methodStartLine = -1;
                        }
                    }
                    // Check if the line defines a field
                    else if (tokens[0].equals(".field")) {
                        String fieldSignature = trimmedLine.substring(trimmedLine.indexOf(".field") + 7).trim();
                        int colonIndex = fieldSignature.indexOf(58);
                        if (colonIndex != -1) {
                            String fieldName = fieldSignature.substring(0, colonIndex).trim();

                            HashMap<String, Object> fieldInfo = new HashMap<>();
                            // Original behavior
                            fieldInfo.put("MethodOrFieldName",
                                    fieldName.substring(fieldName.lastIndexOf(32) + 1) +
                                            ":" + fieldSignature.substring(colonIndex + 1).trim());
                            // New full signature
                            fieldInfo.put("FullMethodOrField", currentLine.trim());
                            fieldInfo.put("StartLineNumber", currentLineNumber - 1);
                            fieldInfoList.add(fieldInfo);
                        }
                    }

                    // Check if the line defines a class
                    else if (tokens[0].equals(".class") && trimmedLine.endsWith(";")) {
                        String className = tokens[tokens.length - 1]; // Last token is the class name
                        parsedClassName = className;
                        // Read the next line to check for the superclass
                        String nextLine = smaliFileReader.readLine();
                        if (nextLine != null && nextLine.trim().startsWith(".super")) {
                            // The .super line was consumed here instead of going through
                            // the loop, so count it - otherwise every following line
                            // would be parsed one line too early and navigation/highlight
                            // would land one line above the real method/field
                            currentLineNumber++;
                            String superClassName = nextLine.trim().substring(nextLine.indexOf(".super") + 7).trim();

                            // Create a class info entry
                            HashMap<String, Object> classInfo = new HashMap<>();
                            classInfo.put("MethodOrFieldName", className);
                            classInfo.put("StartLineNumber", (currentLineNumber - 2));
                            classInfo.put("SuperClass", superClassName);
                            classInfoList.add(classInfo);
                        } else if (nextLine != null) {
                            // Not a .super line - don't lose it, feed it back into the loop
                            pendingLine = nextLine;
                        }
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }


        @SuppressLint("NotifyDataSetChanged")
        protected void onPostExecute(Map<String, List<HashMap<String, Object>>> parsedDataMap) {
            Activity activity = getActivity();
            if (generation != loadGeneration || !isAdded() || activity == null
                    || activity.isFinishing() || activity.isDestroyed()
                    || methodRecyclerView == null || stringsRecyclerView == null) return;
            if (parsedDataMap != null && !parsedDataMap.isEmpty()) {
                fullClassName = parsedClassName;
                methodOrFieldInfo.clear();
                stringListInfo.clear();

                methodOrFieldInfo.addAll(Objects.requireNonNull(parsedDataMap.get("ClassInfo")));
                methodOrFieldInfo.addAll(Objects.requireNonNull(parsedDataMap.get("FieldInfo")));
                methodOrFieldInfo.addAll(Objects.requireNonNull(parsedDataMap.get("MethodInfo")));
                stringListInfo.addAll(Objects.requireNonNull(parsedDataMap.get("StringInfo")));

                savedMethodData = new Gson().toJson(methodOrFieldInfo);

                savedStringsData = new Gson().toJson(stringListInfo);

                methodRecyclerView.setAdapter(new MethodListAdapter(methodOrFieldInfo));
                stringsRecyclerView.setAdapter(new StringListAdapter(stringListInfo));


                int methodPositionToScroll = -1;
                int stringPositionToScroll = -1;

                // Step 1: Find position in methodOrFieldInfo
                for (int i = 0; i < methodOrFieldInfo.size(); i++) {
                    Map<String, Object> item = methodOrFieldInfo.get(i);
                    String startLineNumber = Objects.requireNonNull(item.get("StartLineNumber")).toString();
                    int startLine = (int) Math.floor(Double.parseDouble(startLineNumber));

                    if (item.containsKey("EndLineNumber")) {
                        // This is a method - check line range
                        String endLineNumber = Objects.requireNonNull(item.get("EndLineNumber")).toString();
                        int endLine = (int) Math.floor(Double.parseDouble(endLineNumber));
                        if (editorLineNumber >= startLine && editorLineNumber <= endLine) {
                            methodPositionToScroll = i;
                            break;
                        }
                    } else {
                        if (editorLineNumber == startLine) {
                            methodPositionToScroll = i;
                            break;
                        }
                    }

                }

                // Step 2: Find position in stringListInfo
                for (int i = 0; i < stringListInfo.size(); i++) {
                    String startLineNumber = stringListInfo.get(i).get("StartLineNumber").toString();
                    int startLine = (int) Math.floor(Double.parseDouble(startLineNumber));
                    if (editorLineNumber == startLine) {
                        stringPositionToScroll = i;
                        break;
                    }
                }

                // Step 3: Update adapters for both RecyclerViews
                if (methodRecyclerView.getAdapter() != null) {
                    methodRecyclerView.getAdapter().notifyDataSetChanged();
                }
                if (stringsRecyclerView.getAdapter() != null) {
                    stringsRecyclerView.getAdapter().notifyDataSetChanged();
                }

                // Step 4: Scroll the appropriate RecyclerView based on the found position
                if (methodPositionToScroll != -1) {
                    // Scroll methodRecyclerView and ensure it's visible
                    methodRecyclerView.scrollToPosition(methodPositionToScroll); // Immediate scroll
                } else if (stringPositionToScroll != -1) {
                    // Scroll stringsRecyclerView and ensure it's visible
                    stringsRecyclerView.scrollToPosition(stringPositionToScroll); // Immediate scroll

                }

                // Restore state after silent reload
                restoreRecyclerViewState();
            }
        }
    }

    public class MethodListAdapter extends RecyclerView.Adapter<MethodListAdapter.ViewHolder> {
        final List<HashMap<String, Object>> data;

        public MethodListAdapter(List<HashMap<String, Object>> data) {
            this.data = data;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.method_list, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, @SuppressLint("RecyclerView") int position) {
            HashMap<String, Object> item = data.get(position);
            String methodOrFieldName = Objects.requireNonNull(item.get("MethodOrFieldName")).toString();
            String startLineNumber = Objects.requireNonNull(item.get("StartLineNumber")).toString();

            holder.indexNameTextView.setTypeface(getMonoTypeface(), Typeface.NORMAL);
            GradientDrawable dynamicBackground = null;

            try {
                LayerDrawable layerDrawable = (LayerDrawable) holder.backgroundLayout.getBackground();
                dynamicBackground = (GradientDrawable) layerDrawable.findDrawableByLayerId(R.id.dynamic_background);
            } catch (Exception e) {
            }

            if (methodOrFieldName.startsWith("L") && methodOrFieldName.endsWith(";")) {
                holder.indexNameContainer.setBackground(createHolderBackground(classBadgeColor()));
                holder.indexNameTextView.setBackground(createHolderBackground(classBadgeColor()));
                holder.indexNameTextView.setText("C");
                fullClassName = methodOrFieldName;
                holder.methodNameTextView.setText(SmaliHelper.extractSimpleName(methodOrFieldName));
                holder.returnTypeTextView.setText(methodOrFieldName);

                if(dynamicBackground != null) {
                    if (editorLineNumber == ((int) Math.floor(Double.parseDouble(startLineNumber)))) {
                        dynamicBackground.setColor(selectionHighlightColor());
                    } else {
                        dynamicBackground.setColor(Color.TRANSPARENT);
                    }
                }
            } else if (methodOrFieldName.contains(":")) {
                holder.indexNameContainer.setBackground(createHolderBackground(fieldBadgeColor()));
                holder.indexNameTextView.setBackground(createHolderBackground(fieldBadgeColor()));
                holder.indexNameTextView.setText("F");
                holder.methodNameTextView.setText(_getTextBefore(methodOrFieldName, ":"));
                holder.returnTypeTextView.setText(_getTextAfter(methodOrFieldName, ":"));

                if(dynamicBackground != null) {
                    if (editorLineNumber == ((int) Math.floor(Double.parseDouble(startLineNumber)))) {
                        dynamicBackground.setColor(selectionHighlightColor());
                    } else {
                        dynamicBackground.setColor(Color.TRANSPARENT);
                    }
                }
            } else {
                holder.indexNameContainer.setBackground(createHolderBackground(methodBadgeColor()));
                holder.indexNameTextView.setBackground(createHolderBackground(methodBadgeColor()));
                holder.indexNameTextView.setText("M");
                String methodName = _getTextBefore(methodOrFieldName, "(");
                String parameters = "(" + _getTextAfter(methodOrFieldName, "(");
                int startLine = (int) Math.floor(Double.parseDouble(startLineNumber));
                int endLine = (int) Math.floor(Double.parseDouble(Objects.requireNonNull(item.get("EndLineNumber")).toString()));

                holder.methodNameTextView.setText(methodName);
                holder.returnTypeTextView.setText(parameters);

                if(dynamicBackground != null) {
                    if (editorLineNumber >= startLine && editorLineNumber <= endLine) {
                    dynamicBackground.setColor(selectionHighlightColor());
                } else {
                    dynamicBackground.setColor(Color.TRANSPARENT);
                }
                }
            }

            holder.backgroundLayout.setOnLongClickListener(_view -> {
                // Get the method or field name from the clicked position
                final String methodOrFieldName1 = Objects.requireNonNull(methodOrFieldInfo.get(position).get("MethodOrFieldName")).toString();

                // Create a popup menu attached to the clicked view
                UiStorePort.Store navPrefs = ServiceLocator.get().uiStore().open("smali_nav_menu_prefs");
                PopupMenus.show(_view, menu -> {

                // Check if this is a class signature (starts with L and ends with ;)
                if (methodOrFieldName1.startsWith("L") && methodOrFieldName1.endsWith(";")) {
                    if (navPrefs.getBoolean("nav_class_find_usages", true)) {
                        menu.add(20, 20, 20, R.string.find_usages);
                    }
                    if (navPrefs.getBoolean("nav_class_find_subclasses", true)) {
                        menu.add(21, 21, 21, R.string.find_subclasses);
                    }
                    if (navPrefs.getBoolean("nav_class_copy_signature", true)) {
                        menu.add(1, 1, 1, R.string.copy_class_signature);
                    }
                    if (navPrefs.getBoolean("nav_class_copy_frida", true)) {
                        menu.add(30, 30, 30, R.string.copy_as_frida_snippet);
                    }
                    if (navPrefs.getBoolean("nav_class_copy_xposed", true)) {
                        menu.add(31, 31, 31, R.string.copy_as_xposed_snippet);
                    }
                    menu.add(2, 2, 2, R.string.copy_subclass_signature);
                }

                // Check if this is a field (contains :)
                if (methodOrFieldName1.contains(":")) {
                    if (navPrefs.getBoolean("nav_field_find_usages", true)) {
                        menu.add(22, 22, 22, R.string.find_usages);
                    }
                    if (navPrefs.getBoolean("nav_field_copy_signature", true)) {
                        menu.add(3, 3, 3, R.string.copy_field_signature);
                    }
                    if (navPrefs.getBoolean("nav_field_copy_get_code", true)) {
                        menu.add(9, 9, 9, R.string.copy_field_get_code);  // Generate smali get instruction
                    }
                    if (navPrefs.getBoolean("nav_field_copy_put_code", true)) {
                        menu.add(10, 10, 10, R.string.copy_field_put_code); // Generate smali put instruction
                    }
                    if (navPrefs.getBoolean("nav_field_copy_frida", true)) {
                        menu.add(32, 32, 32, R.string.copy_as_frida_snippet);
                    }
                    if (navPrefs.getBoolean("nav_field_copy_xposed", true)) {
                        menu.add(33, 33, 33, R.string.copy_as_xposed_snippet);
                    }
                }

                // Check if this is a method (contains ( but not :)
                if (methodOrFieldName1.contains("(") && !methodOrFieldName1.contains(":")) {
                    if (navPrefs.getBoolean("nav_method_find_usages", true)) {
                        menu.add(26, 26, 26, R.string.find_usages);
                    }
                    if (navPrefs.getBoolean("nav_method_find_overrides", true)) {
                        menu.add(27, 27, 27, R.string.find_overriding_methods);
                    }
                    if (navPrefs.getBoolean("nav_method_copy_signature", true)) {
                        menu.add(4, 4, 4, R.string.copy_method_signature);
                    }
                    if (navPrefs.getBoolean("nav_method_copy_code", true)) {
                        menu.add(5, 5, 5, R.string.copy_method_code);      // Get full method body
                    }
                    if (navPrefs.getBoolean("nav_method_copy_invoke_code", true)) {
                        menu.add(6, 6, 6, R.string.copy_method_invoke_code); // Generate invoke instruction
                    }
                    if (navPrefs.getBoolean("nav_method_copy_frida", true)) {
                        menu.add(34, 34, 34, R.string.copy_as_frida_snippet);
                    }
                    if (navPrefs.getBoolean("nav_method_copy_xposed", true)) {
                        menu.add(35, 35, 35, R.string.copy_as_xposed_snippet);
                    }
                    if (navPrefs.getBoolean("nav_method_view_flowchart", true)) {
                        menu.add(7, 7, 7, R.string.view_flowchart);       // Show method flowchart
                    }
                    if (navPrefs.getBoolean("nav_method_smali_to_java", true)) {
                        menu.add(8, 8, 8, R.string.smali_to_java).setEnabled(Build.VERSION.SDK_INT > 23);        // Convert smali to Java
                    }
                    menu.add(11, 11, 11, R.string.ai_explanation).setEnabled(Build.VERSION.SDK_INT > 20);
                    if (navPrefs.getBoolean("nav_method_clear_code", true)) {
                        menu.add(28, 28, 28, R.string.clear_method);
                    }
                }
                // Set click listener for popup menu items
                }, new androidx.appcompat.widget.PopupMenu.OnMenuItemClickListener() {
                    @SuppressLint("NewApi")
                    @Override
                    public boolean onMenuItemClick(MenuItem menuItem) {
                        switch (menuItem.getItemId()) {
                            case 1:  // Copy class signature
                                CopyUtil.copyToClipboard(requireActivity(), methodOrFieldName1);
                                return true;

                            case 2:  // Copy subclass signature
                                CopyUtil.copyToClipboard(requireActivity(), Objects.requireNonNull(methodOrFieldInfo.get(position).get("SuperClass")).toString());
                                return true;

                            case 3:  // Copy field signature
                                String fieldSignature = fullClassName + smaliCallSyntax + methodOrFieldName1;
                                // Clean up the signature by removing extra parts after space
                                int spaceIndex = fieldSignature.indexOf(" ");
                                if (spaceIndex != -1) {
                                    fieldSignature = fieldSignature.substring(0, spaceIndex);
                                }
                                CopyUtil.copyToClipboard(requireActivity(), fieldSignature);
                                return true;

                            case 4:  // Copy method signature
                                CopyUtil.copyToClipboard(requireActivity(), fullClassName + smaliCallSyntax + methodOrFieldName1);
                                return true;

                            case 5:  // Copy method code
                                // Parse and copy the full method body from smali file
                                SmaliMethodBody smaliMethodBody = new SmaliMethodBody(
                                        smaliFilePath,
                                        new String[]{Objects.requireNonNull(methodOrFieldInfo.get(position).get("MethodOrFieldName")).toString()},
                                        false
                                );
                                CopyUtil.copyToClipboard(requireActivity(), smaliMethodBody.parseClassInSmali());
                                return true;

                            case 6:  // Copy method invoke code
                                // Generate and copy smali invoke instruction
                                SmaliMethodInvokeParser parser = new SmaliMethodInvokeParser(fullClassName);
                                // Using register v0
                                CopyUtil.copyToClipboard(requireActivity(), parser.generateInvokeCode(
                                                                    Objects.requireNonNull(item.get("FullMethodOrField")).toString(),
                                                                    "v0"  // Using register v0
                                                            ));
                                return true;

                            case 7:  // View flowchart
                                methodFlowChart(Objects.requireNonNull(methodOrFieldInfo.get(position).get("MethodOrFieldName")).toString());
                                return true;

                            case 8:  // Smali to Java
                                smali2Java(Objects.requireNonNull(methodOrFieldInfo.get(position).get("MethodOrFieldName")).toString());
                                return true;

                            case 9:  // Copy field get code
                                // Generate and copy smali get instruction for field
                                SmaliFieldAccessParser parser2 = new SmaliFieldAccessParser(fullClassName);
                                CopyUtil.copyToClipboard(requireActivity(), parser2.generateGetCode(Objects.requireNonNull(item.get("FullMethodOrField")).toString()));
                                return true;

                            case 10:  // Copy field put code
                                // Generate and copy smali put instruction for field
                                SmaliFieldAccessParser parser3 = new SmaliFieldAccessParser(fullClassName);
                                CopyUtil.copyToClipboard(requireActivity(), parser3.generatePutCode(Objects.requireNonNull(item.get("FullMethodOrField")).toString()));
                                return true;

                            case 11:  // AI Explanation
                                SmaliMethodBody smaliMethodBody2 = new SmaliMethodBody(smaliFilePath, new String[]{methodOrFieldInfo.get(position).get("MethodOrFieldName").toString()}, false);
                                Intent intent = new Intent(requireContext().getApplicationContext(), AIOverViewActivity.class);
                                intent.putExtra("smali", smaliMethodBody2.parseClassInSmali());
                                startActivity(intent);
                                return true;

                            case 20:  // Find usages of class
                                findClassUsages(SmaliHelper.smali2OnlySlash(methodOrFieldName1));
                                return true;

                            case 21:  // Find subclasses of class
                                findClassSubclasses(SmaliHelper.smali2OnlySlash(methodOrFieldName1));
                                return true;

                            case 22:  // Find usages of field (submenu)
                                showFieldUsageSubMenu(_view, methodOrFieldName1);
                                return true;

                            case 26:  // Find usages of method
                                findMethodUsagesWithOverridePrompt(methodOrFieldName1);
                                return true;

                            case 27:  // Find overriding methods
                                findMethodOverrides(methodOrFieldName1);
                                return true;

                            case 28:  // Clear method
                                clearMethod(item);
                                return true;

                            case 30:  // Copy as frida snippet (class)
                                CopyUtil.copyToClipboard(requireActivity(), HookSnippetGenerator.generateFridaClass(methodOrFieldName1));
                                return true;

                            case 31:  // Copy as xposed snippet (class)
                                CopyUtil.copyToClipboard(requireActivity(), HookSnippetGenerator.generateXposedClass(methodOrFieldName1));
                                return true;

                            case 32:  // Copy as frida snippet (field)
                                CopyUtil.copyToClipboard(requireActivity(), HookSnippetGenerator.generateFridaField(fullClassName, methodOrFieldName1));
                                return true;

                            case 33:  // Copy as xposed snippet (field)
                                CopyUtil.copyToClipboard(requireActivity(), HookSnippetGenerator.generateXposedField(fullClassName, methodOrFieldName1));
                                return true;

                            case 34:  // Copy as frida snippet (method)
                                CopyUtil.copyToClipboard(requireActivity(), HookSnippetGenerator.generateFridaMethod(fullClassName, methodOrFieldName1));
                                return true;

                            case 35:  // Copy as xposed snippet (method)
                                CopyUtil.copyToClipboard(requireActivity(), HookSnippetGenerator.generateXposedMethod(fullClassName, methodOrFieldName1));
                                return true;

                            default:
                                return false;
                        }
                    }
                });

                return true;  // Consume the long click event
            });

            holder.backgroundLayout.setOnClickListener(_view -> {
                lineNumber = Objects.requireNonNull(methodOrFieldInfo.get(position).get("StartLineNumber")).toString();
                updateEditorLineNumber(lineNumber);
                dismiss();
            });

        }

        @Override
        public int getItemCount() {
            return data.size();
        }

        public static class ViewHolder extends RecyclerView.ViewHolder {
            final LinearLayout backgroundLayout;
            final LinearLayout indexNameContainer;
            final TextView indexNameTextView;
            final TextView methodNameTextView;
            final TextView returnTypeTextView;

            public ViewHolder(@NonNull View itemView) {
                super(itemView);
                backgroundLayout = itemView.findViewById(R.id.linear_bg);
                indexNameContainer = itemView.findViewById(R.id.indexName_container);
                indexNameTextView = itemView.findViewById(R.id.indexName);
                methodNameTextView = itemView.findViewById(R.id.method_name);
                returnTypeTextView = itemView.findViewById(R.id.return_type);
            }
        }
    }

    // Task to generate a method flowchart using viz-js locally
    private class MethodFlowChartTask implements Runnable {
        private final Activity activity;
        private final String methodName;

        public MethodFlowChartTask(Activity activity, String methodName) {
            this.activity = activity;
            this.methodName = methodName;
        }

        @Override
        public void run() {
            final java.util.concurrent.atomic.AtomicReference<Thread> workerRef =
                    new java.util.concurrent.atomic.AtomicReference<>(Thread.currentThread());
            final ProgressManager pd = new ProgressManager(activity, true)
                    .setOperation(R.string.generating_flowchart)
                    .setText(activity.getString(R.string.generating_flowchart))
                    .setCancellable(true)
                    .setHideable(false)
                    .onCancel(() -> {
                        Thread t = workerRef.get();
                        if (t != null) t.interrupt();
                    })
                    .show();

            try {
                ArrayList<String> methodList = new ArrayList<>();
                methodList.add(methodName);
                DrawFlowDiagram drawFlowDiagram = new DrawFlowDiagram(smaliFilePath, methodList.toArray(new String[0]));
                drawFlowDiagram.run();
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;

                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (pd.isCancelling()) return;
                    for (Method method : drawFlowDiagram.getClassInSmali().getMethodDict().values()) {
                        final String dotDiagram = drawFlowDiagram.drawMethodFlowDiagram(method);

                        if (activity instanceof DexEditorActivity) {
                            String cleanedClassName = SmaliHelper.smali2OnlySlash(fullClassName);
                            String title = SmaliHelper.extractSimpleName(fullClassName) + "." + _getTextBefore(methodName, "(");
                            String subtitle = "(" + _getTextAfter(methodName, "(");
                            ((DexEditorActivity) activity).addTab(cleanedClassName, title, subtitle, dotDiagram, 2);
                        }
                    }
                });
            } catch (final Exception e) {
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;
                AppExecutors.runOnUiIfAlive(activity, () -> showExceptionDlg(activity, e));
            } finally {
                workerRef.set(null);
                Thread.interrupted();
                pd.onFinished();
                pd.dismiss();
            }
        }
    }

    // Task to convert Smali code to Java code
    private class SmaliToJavaTask implements Runnable {
        private final Activity activity;
        private final String methodName;

        public SmaliToJavaTask(Activity activity, String methodName) {
            this.activity = activity;
            this.methodName = methodName;
        }

        @Override
        public void run() {
            final ProgressManager pd = new ProgressManager(activity, true)
                    .setOperation(R.string.decompiling)
                    .setText(activity.getString(R.string.decompiling))
                    .setCancellable(true)
                    .setHideable(false)
                    .show();

            Future<?> task = AppExecutors.io().submit(() -> {
                try {
                    // Parse the Smali method and convert it to Java
                    SmaliMethodBody smaliMethodBody = new SmaliMethodBody(smaliFilePath, new String[]{methodName}, true);
                    String javaCode = Smali2Java.translate(smaliMethodBody.parseClassInSmali(), dexVersion);
                    if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        if (pd.isCancelling()) return;
                        if (javaCode != null && activity instanceof DexEditorActivity dexActivity) {
                            String cleanedClassName = SmaliHelper.smali2OnlySlash(fullClassName);
                            String title = SmaliHelper.extractSimpleName(fullClassName) + "." + _getTextBefore(methodName, "(");
                            dexActivity.addMethodJavaTab(cleanedClassName, title, methodName, javaCode);
                        }
                    });
                } catch (final Exception e) {
                    if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;
                    AppExecutors.runOnUiIfAlive(activity, () -> showExceptionDlg(activity, e));
                } finally {
                    pd.onFinished();
                    pd.dismiss();
                }
            });
            pd.bindFuture(task);
        }
    }

    private class StringListAdapter extends RecyclerView.Adapter<StringListAdapter.ViewHolder> {
        final List<HashMap<String, Object>> data;

        public StringListAdapter(List<HashMap<String, Object>> data) {
            this.data = data;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.string_list, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            HashMap<String, Object> item = data.get(position);
            String stringName = Objects.requireNonNull(item.get("StringName")).toString();
            String startLineNumber = Objects.requireNonNull(item.get("StartLineNumber")).toString();
            holder.indexNameTextView.setTypeface(getMonoTypeface(), Typeface.NORMAL);
            holder.indexNameContainer.setBackground(createHolderBackground(stringBadgeColor()));
            holder.indexNameTextView.setBackground(createHolderBackground(stringBadgeColor()));
            holder.stringTextView.setText(stringName);

            GradientDrawable dynamicBackground = null;

            try {
                LayerDrawable layerDrawable = (LayerDrawable) holder.backgroundLayout.getBackground();
                dynamicBackground = (GradientDrawable) layerDrawable.findDrawableByLayerId(R.id.dynamic_background);
            } catch (Exception e) {
            }
            if(dynamicBackground != null) {
                if (editorLineNumber == ((int) Math.floor(Double.parseDouble(startLineNumber)))) {
                    dynamicBackground.setColor(selectionHighlightColor());
                } else {
                    dynamicBackground.setColor(Color.TRANSPARENT);
                }
            }

            holder.backgroundLayout.setOnLongClickListener(_view -> {
                PopupMenus.show(_view, menu -> menu.add(1, 1, 1, android.R.string.copy), item1 -> {
                    if (item1.getItemId() == 1) {
                        CopyUtil.copyToClipboard(requireActivity(), stringName);
                        return true;
                    }
                    return false;
                });
                return true;
            });

            holder.backgroundLayout.setOnClickListener(_view -> {
                updateEditorLineNumber(startLineNumber);
                dismiss();
            });
        }

        @Override
        public int getItemCount() {
            return data.size();
        }

        public static class ViewHolder extends RecyclerView.ViewHolder {
            final TextView stringTextView;
            final LinearLayout backgroundLayout;
            final LinearLayout indexNameContainer;
            final TextView indexNameTextView;

            public ViewHolder(@NonNull View itemView) {
                super(itemView);
                backgroundLayout = itemView.findViewById(R.id.linear_bg);
                stringTextView = itemView.findViewById(R.id.string_name);
                indexNameContainer = itemView.findViewById(R.id.indexName_container);
                indexNameTextView = itemView.findViewById(R.id.indexName);
            }
        }
    }

}
