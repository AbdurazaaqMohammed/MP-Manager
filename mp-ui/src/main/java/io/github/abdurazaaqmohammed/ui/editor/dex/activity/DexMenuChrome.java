package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.LightingColorFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Parcelable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;
import io.github.abdurazaaqmohammed.ui.apk.ApkEditorSwitcher;
import io.github.abdurazaaqmohammed.feature.apk.ApkEditorSwitchTargets;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.domain.editor.DocumentId;
import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.DexImageRepository;
import io.github.abdurazaaqmohammed.domain.editor.DexImageSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.DexSaveResult;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.domain.editor.SaveResult;
import io.github.abdurazaaqmohammed.ui.editor.dex.DexEditorSession;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorSettingsActivity;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.re.api.DexResourceResolveApi;
import io.github.abdurazaaqmohammed.re.api.DexResourceResolveHolder;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AlertDialog;

import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.ViewModel;

import com.android.tools.smali.smali2.Smali;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Future;

import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.Cursor;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.component.EditorTextActionWindow;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.HeaderAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.StringAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.TreeAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.GraphFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SearchFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SmaliMethodFieldListFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.domain.editor.dex.CompilationOptions;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexTreePort;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexVersionOption;
import io.github.abdurazaaqmohammed.domain.editor.dex.OptionsMenuStateRules;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexMenuActionRules;
import io.github.abdurazaaqmohammed.domain.editor.dex.EditorTabKind;
import io.github.abdurazaaqmohammed.domain.editor.dex.RemovalSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.domain.dex.Smali2Java;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliInstructionHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliMethodBody;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.DexBatchExporter;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorPositionManager;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.Notify_MT;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SmaliSearchText;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.ui.editor.dex.views.SmaliInstructionsDialog;
import io.github.abdurazaaqmohammed.ui.editor.core.TextActionWindow;
import java.util.LinkedHashMap;
import java.util.Stack;
import java.util.regex.Matcher;

/** Menu chrome and undo/redo menu state, extracted from DexEditorActivity. */
class DexMenuChrome {
    private final DexEditorActivity activity;
    DexMenuChrome(DexEditorActivity activity) { this.activity = activity; }

    void updateToolbar() {
        if (activity.getSupportActionBar() == null) return;

        boolean editorVisible = activity.viewPager.getVisibility() == View.VISIBLE && activity.currentTabIndex != -1 && activity.currentTabIndex < activity.tabs.size();
        if (editorVisible) {
            activity.getSupportActionBar().setTitle(activity.tabs.get(activity.currentTabIndex).title);
            activity.getSupportActionBar().setSubtitle(null);
        } else {
            activity.getSupportActionBar().setTitle(R.string.dex_editor_plus);
            if (activity.explorerViewPager != null && activity.explorerViewPager.getCurrentItem() == 3 && activity.translationCounterShown) {
                // Keep the translation counter; it tracks the strings tab.
                return;
            }
            setToolbarSubtitle(null);
        }
        activity.drawerToggle.setDrawerIndicatorEnabled(true);
        activity.getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        activity.drawerToggle.syncState();
        activity.invalidateOptionsMenu();
    }

    public void setToolbarSubtitle(String subtitle) {
        activity.projectSubtitle = subtitle;
        if (activity.getSupportActionBar() == null) return;
        if (activity.viewPager.getVisibility() != View.VISIBLE) {
            activity.getSupportActionBar().setSubtitle((subtitle == null || subtitle.isEmpty()) ? "Temporary project" : subtitle.replace("/", "."));
        } else {
            activity.getSupportActionBar().setSubtitle(subtitle);
        }
    }

    public void setToolbarTitle(String title) {
        if (activity.getSupportActionBar() == null) return;
        activity.getSupportActionBar().setTitle(title);
    }

    public void toggleDrawer() {
        if (activity.drawerLayout.isDrawerOpen(GravityCompat.START))
            activity.drawerLayout.closeDrawer(GravityCompat.START);
        else activity.drawerLayout.openDrawer(GravityCompat.START);
    }

    public boolean onCreateOptionsMenu(Menu menu) {
        activity.optionsMenu = menu;
        activity.getMenuInflater().inflate(activity.viewPager.getVisibility() == View.VISIBLE ? R.menu.editor_menu : R.menu.dex_editor_main_menu, menu);
        tintMenuIcons(menu);
        if (activity.toolbar != null) {
            PopupMenus.installOverflowButtonLongClick(activity.toolbar, activity::minimizeThis);
        }
        return true;
    }

    /**
     * The editor menu icons are white resources; on a light toolbar they were
     * white-on-white and effectively invisible. Tint every icon (submenus
     * included) with the theme's on-surface color so they stay readable on
     * both light and dark toolbars.
     */
    private void tintMenuIcons(Menu menu) {
        try {
            int tint = activity.onSurfaceColor();
            for (int i = 0; i < menu.size(); i++) {
                tintMenuItemAndSubmenu(menu.getItem(i), tint);
            }
        } catch (Exception ignored) {
        }
    }

    private void tintMenuItemAndSubmenu(MenuItem item, int tint) {
        if (item.getIcon() != null) {
            DrawableCompat.setTint(item.getIcon(), tint);
        }
        if (item.hasSubMenu()) {
            Menu submenu = item.getSubMenu();
            for (int i = 0; i < submenu.size(); i++) {
                tintMenuItemAndSubmenu(submenu.getItem(i), tint);
            }
        }
    }

    public boolean onPrepareOptionsMenu(Menu menu) {
        tintMenuIcons(menu);
        MenuItem toggleMode = menu.findItem(R.id.action_toggle_java_mode);
        if (toggleMode != null) {
            toggleMode.setTitle(OptionsMenuStateRules.defaultInstance.isSwitchToSmaliTitle(activity.isJavaMode) ? R.string.switch_to_smali_mode : R.string.switch_to_java_mode);
        }
        MenuItem resolveResItem = menu.findItem(R.id.resolve_resource_ids);
        if (activity.viewPager.getVisibility() == View.VISIBLE && activity.currentTabIndex != -1 && activity.currentTabIndex < activity.tabs.size()) {
            DexEditorActivity.EditorTab tab = activity.tabs.get(activity.currentTabIndex);
            EditorTabKind tabKind = EditorTabKind.of(tab.type);

            menu.findItem(R.id.undo).setVisible(OptionsMenuStateRules.defaultInstance.isSmaliOnlyItemVisible(tabKind));
            menu.findItem(R.id.redo).setVisible(OptionsMenuStateRules.defaultInstance.isSmaliOnlyItemVisible(tabKind));

            MenuItem saveItem = menu.findItem(R.id.save);
            saveItem.setVisible(OptionsMenuStateRules.defaultInstance.isSmaliOnlyItemVisible(tabKind));
            boolean saveEnabled;
            if (tabKind == EditorTabKind.SMALI) {
                UnifiedEditorFragment currentFragment = activity.getCurrentFragment();
                saveEnabled = currentFragment != null && currentFragment.isBusinessDirty();
            } else {
                saveEnabled = tab.isModified;
            }
            saveItem.setEnabled(saveEnabled);
            if (saveItem.getIcon() != null) saveItem.getIcon().setAlpha(saveEnabled ? 255 : 100);

            menu.findItem(R.id.navigation).setVisible(OptionsMenuStateRules.defaultInstance.isSmaliOnlyItemVisible(tabKind));
            menu.findItem(R.id.edit_menu).setVisible(OptionsMenuStateRules.defaultInstance.isSmaliOnlyItemVisible(tabKind));

            // Sub-items in "More"
            menu.findItem(R.id.smali2java).setVisible(tabKind == EditorTabKind.SMALI).setEnabled(Build.VERSION.SDK_INT > 23);
            MenuItem viewSmaliItem = menu.findItem(R.id.view_smali);
            if (viewSmaliItem != null) viewSmaliItem.setVisible(OptionsMenuStateRules.defaultInstance.isViewSmaliItemVisible(tabKind));
            menu.findItem(R.id.smali_instruction).setVisible(tabKind == EditorTabKind.SMALI);

            MenuItem jumpToLine = menu.findItem(R.id.jumpToLine);
            if (jumpToLine != null) jumpToLine.setVisible(OptionsMenuStateRules.defaultInstance.isTextToolItemVisible(tabKind));
            if (resolveResItem != null) resolveResItem.setVisible(tabKind == EditorTabKind.SMALI);

            MenuItem cleanControlFlow = menu.findItem(R.id.clean_control_flow);
            if (cleanControlFlow != null) cleanControlFlow.setVisible(tabKind == EditorTabKind.SMALI);

            // Same options the regular text editor offers, available for smali
            // and plain text tabs alike (graph tabs have no text cursor).
            int[] commonItems = {R.id.search, R.id.syntax, R.id.previous_position,
                    R.id.next_position, R.id.start_of_line, R.id.end_of_line,
                    R.id.action_search_panel};
            for (int commonId : commonItems) {
                MenuItem commonItem = menu.findItem(commonId);
                if (commonItem != null) commonItem.setVisible(OptionsMenuStateRules.defaultInstance.isTextToolItemVisible(tabKind));
            }

            MenuItem readOnlyItem = menu.findItem(R.id.read_only);
            readOnlyItem.setVisible(OptionsMenuStateRules.defaultInstance.isSmaliOnlyItemVisible(tabKind));
            readOnlyItem.setChecked(tab.isReadOnly);// preserve the read-only feature for targeted tab only

            MenuItem wrapItem = menu.findItem(R.id.wrap_text);
            if (wrapItem != null) {
                wrapItem.setVisible(OptionsMenuStateRules.defaultInstance.isTextToolItemVisible(tabKind));
                UiStorePort.Store ep = UiPortsPrefs.uiStore().open("editor_prefs");
                wrapItem.setChecked(ep.getBoolean("wrap_text", ep.getBoolean("pref_word_wrap", false)));
            }
            handleUndoRedo();
        } else {
            if (resolveResItem != null) resolveResItem.setVisible(false);
            MenuItem cleanControlFlow = menu.findItem(R.id.clean_control_flow);
            if (cleanControlFlow != null) cleanControlFlow.setVisible(false);
        }
        return activity.superOnPrepareOptionsMenu(menu);
    }

    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (activity.drawerToggle.onOptionsItemSelected(item)) {
            return true;
        }

        int id = item.getItemId();

        if (id == R.id.resolve_resource_ids) {
            activity.resolveResourceIdsInCurrentSmali();
            return true;
        }
        if (id == R.id.action_compile) {
            activity.saveAndExitClicked();
            return true;
        } else if (id == R.id.action_toggle_java_mode) {
            activity.isJavaMode = !activity.isJavaMode;
            if (activity.isJavaMode) {
                activity.setTitle(DexMenuActionRules.defaultInstance.nextEditorTitle(activity.getString(R.string.dex_editor_plus), activity.getString(R.string.java_mode), activity.isJavaMode));
                MpFeedback.show(activity, activity.getString(R.string.java_mode), null);
            } else {
                activity.setTitle(R.string.dex_editor_plus);
                MpFeedback.show(activity, activity.getString(R.string.smali_mode), null);
            }
            activity.invalidateOptionsMenu();
            return true;
        } else if (id == R.id.action_preferences) {
            activity.showCompilationOptionsDialog();
            return true;
        } else if (id == R.id.action_exit) {
            activity.onBackPressed();
            return true;
        }

        if (DexMenuActionRules.defaultInstance.shouldUseTabScopedActions(activity.viewPager.getVisibility() == View.VISIBLE, activity.currentTabIndex, activity.tabs.size())) {
            DexEditorActivity.EditorTab tab = activity.tabs.get(activity.currentTabIndex);

            if (id == R.id.close) {
                activity.closeTabWithPrompt(activity.currentTabIndex);
                return true;
            } else if (id == R.id.preference) {
                Intent editorSettingsIntent = new Intent(activity, EditorSettingsActivity.class);
                editorSettingsIntent.putExtra("from_dex", true);
                activity.startActivity(editorSettingsIntent);
                return true;
            }

            UnifiedEditorFragment editorFragment = activity.getCurrentFragment();
            if (DexMenuActionRules.defaultInstance.shouldDelegateToSuper(EditorTabKind.of(tab.type), editorFragment != null)) {
                return activity.superOnOptionsItemSelected(item);
            }

            CodeEditor editor = editorFragment.getEditor();

            if (id == R.id.undo) {
                editorFragment.undoFromBusiness();
                handleUndoRedo();
                return true;
            } else if (id == R.id.redo) {
                editorFragment.redoFromBusiness();
                handleUndoRedo();
                return true;
            } else if (id == R.id.save) {
                activity.saveCurrentTab();
                return true;
            } else if (id == R.id.search) {
                editorFragment.showSearchPanel();
                return true;
            } else if (id == R.id.action_search_panel) {
                editorFragment.showSearchPanel();
                return true;
            } else if (id == R.id.syntax) {
                editorFragment.showSyntaxDialog();
                return true;
            } else if (id == R.id.previous_position) {
                editorFragment.navigateHistory(false);
                return true;
            } else if (id == R.id.next_position) {
                editorFragment.navigateHistory(true);
                return true;
            } else if (id == R.id.start_of_line) {
                editorFragment.jumpToStartOfLine();
                return true;
            } else if (id == R.id.end_of_line) {
                editorFragment.jumpToEndOfLine();
                return true;
            } else if (id == R.id.navigation) {
                editorFragment.showMethodFieldList();
                return true;
            } else if (id == R.id.copy_line) {
                EditorHelper.copyLine(editor);
                return true;
            } else if (id == R.id.cut_line) {
                EditorHelper.cutLine(editor);
                return true;
            } else if (id == R.id.delete_line) {
                EditorHelper.deleteLine(editor);
                return true;
            } else if (id == R.id.empty_line) {
                EditorHelper.emptyLine(editor);
                return true;
            } else if (id == R.id.replace_line) {
                EditorHelper.replaceLine(editor);
                return true;
            } else if (id == R.id.duplicate_line) {
                EditorHelper.duplicateLine(editor);
                return true;
            } else if (id == R.id.convert_uppercase) {
                EditorHelper.convertSelectedTextCase(editor, true);
                return true;
            } else if (id == R.id.convert_lowercase) {
                EditorHelper.convertSelectedTextCase(editor, false);
                return true;
            } else if (id == R.id.increase_indent) {
                EditorHelper.indent(editor, true);
                return true;
            } else if (id == R.id.decrease_indent) {
                EditorHelper.indent(editor, false);
                return true;
            } else if (id == R.id.toggle_comment) {
                activity.toggleComment(editorFragment);
                return true;
            } else if (id == R.id.compress_code) {
                if (editorFragment != null) editorFragment.compressCurrentDocument();
                return true;
            } else if (id == R.id.format_code) {
                if (editorFragment != null) editorFragment.formatCurrentDocument();
                return true;
            } else if (id == R.id.clean_control_flow) {
                if (editorFragment != null) editorFragment.cleanControlFlow();
                return true;
            } else if (id == R.id.customize_edit_menu) {
                activity.startActivity(new Intent(activity, EditFloatingMenusActivity.class));
                return true;
            } else if (id == R.id.jumpToLine) {
                activity.showJumpToLineDialog(editorFragment);
                return true;
            } else if (id == R.id.wrap_text) {
                item.setChecked(DexMenuActionRules.defaultInstance.nextToggleState(item.isChecked()));
                UiStorePort.Store ep = UiPortsPrefs.uiStore().open("editor_prefs");
                boolean antiWordBreak = ep.getBoolean("pref_wrap_without_splitting_words", true);
                editor.setWordwrap(item.isChecked(), antiWordBreak, true);
                ep.edit().putBoolean("wrap_text", item.isChecked()).putBoolean("pref_word_wrap", item.isChecked()).apply();
                return true;
            } else if (id == R.id.read_only) {
                tab.isReadOnly = DexMenuActionRules.defaultInstance.nextToggleState(tab.isReadOnly);
                item.setChecked(tab.isReadOnly);
                editor.setEditable(!tab.isReadOnly);
                return true;
            } else if (id == R.id.smali_instruction) {
                String instruction = activity.getCurrentLineSmaliInstruction(editorFragment);
                if (instruction != null) {
                    new SmaliInstructionsDialog(activity, "smali_instructions.txt", instruction).show();
                } else {
                    new SmaliInstructionsDialog(activity, "smali_instructions.txt").show();
                }
                return true;
            } else if (id == R.id.smali2java) {
                activity.smali2java(editorFragment);
                return true;
            } else if (id == R.id.view_smali) {
                if (DexMenuActionRules.defaultInstance.canOpenClassInSmali(activity.currentTabIndex, activity.tabs.size())) {
                    activity.openClassInSmali(activity.tabs.get(activity.currentTabIndex).className);
                }
                return true;
            }
        }
        return activity.superOnOptionsItemSelected(item);
    }

    public void handleUndoRedo() {
        if (activity.optionsMenu == null || activity.viewPager.getVisibility() != View.VISIBLE) return;
        UnifiedEditorFragment fragment = activity.getCurrentFragment();
        if (fragment != null && fragment.getEditor() != null) {
            MenuItem undo = activity.optionsMenu.findItem(R.id.undo);
            MenuItem redo = activity.optionsMenu.findItem(R.id.redo);
            MenuItem save = activity.optionsMenu.findItem(R.id.save);

            boolean isSmaliTab = false;
            if (activity.currentTabIndex >= 0 && activity.currentTabIndex < activity.tabs.size()) {
                isSmaliTab = activity.tabs.get(activity.currentTabIndex).type == 0;
            }
            boolean isModified = isSmaliTab && fragment.isBusinessDirty();

            if (save != null) {
                save.setEnabled(isModified);
                if (save.getIcon() != null) {
                    save.getIcon().setAlpha(isModified ? 255 : 100);
                }
            }

            if (undo != null) {
                undo.setEnabled(isSmaliTab ? fragment.canUndoFromBusiness() : fragment.getEditor().canUndo());
                if (undo.getIcon() != null) {
                    // Used to force Color.WHITE here, which re-whitened the icons
                    // on every undo/redo change and made them invisible on the
                    // light toolbar no matter what onCreateOptionsMenu tinted.
                    DrawableCompat.setTint(undo.getIcon(), activity.onSurfaceColor());
                    undo.getIcon().setAlpha(undo.isEnabled() ? 255 : 100);
                }
            }
            if (redo != null) {
                redo.setEnabled(isSmaliTab ? fragment.canRedoFromBusiness() : fragment.getEditor().canRedo());
                if (redo.getIcon() != null) {
                    DrawableCompat.setTint(redo.getIcon(), activity.onSurfaceColor());
                    redo.getIcon().setAlpha(redo.isEnabled() ? 255 : 100);
                }
            }
        }
    }

    protected void onThemeChanged() {
        io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry.applyInPlace(activity);
        io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry.applyEditorChrome(activity);
        activity.updateDrawerHomeState();
        for (androidx.fragment.app.Fragment fragment : activity.getSupportFragmentManager().getFragments()) {
            if (fragment instanceof UnifiedEditorFragment) {
                ((UnifiedEditorFragment) fragment).applyThemeInPlace();
            }
        }
    }

    public void onCompanionSwitchRollback() {
        if (activity.session != null) activity.session.setParked(false);
    }

    public boolean isLightTheme() {
        try {
            TypedValue value = new TypedValue();
            if (activity.getTheme().resolveAttribute(android.R.attr.isLightTheme, value, true)) return value.data != 0;
        } catch (Exception ignored) {
        }
        return (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                != Configuration.UI_MODE_NIGHT_YES;
    }

    public int onSurfaceColor() {
        int resolved = themeColor(com.google.android.material.R.attr.colorOnSurface, 0);
        if (resolved != 0) return resolved;
        return isLightTheme() ? 0xFF1C1B1F : 0xFFE6E1E5;
    }

    public int surfaceColor() {
        int resolved = themeColor(com.google.android.material.R.attr.colorSurface, 0);
        if (resolved != 0) return resolved;
        return isLightTheme() ? 0xFFFFFBFE : 0xFF1C1B1F;
    }

    int themeColor(int attr, int fallback) {
        try {
            TypedValue value = new TypedValue();
            if (activity.getTheme().resolveAttribute(attr, value, true)) {
                if (value.resourceId != 0) {
                    int color = ContextCompat.getColor(activity, value.resourceId);
                    if (color != 0) return color;
                }
                if (value.data != 0) return value.data;
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }
}