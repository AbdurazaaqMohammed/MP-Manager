package io.github.abdurazaaqmohammed.ui.editor.core;

import android.app.Activity;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

import java.util.Objects;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.ui.common.util.CopyUtil;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import kotlin.Unit;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SettingsFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliCursorUtils;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorPositionManager;
import io.github.abdurazaaqmohammed.ui.editor.symbols.SoraSymbolActionHost;
import io.github.abdurazaaqmohammed.ui.editor.symbols.SymbolDrawerActivity;
import android.content.Intent;
import com.zerostudio.idea.widget.drawer.action.SymbolActionCancellation;
import com.zerostudio.idea.widget.drawer.action.SymbolActionResult;
import com.zerostudio.idea.widget.editor.symbolinput.v2.model.SymbolAction;
import io.github.rosemoe.sora.event.ContentChangeEvent;
import io.github.rosemoe.sora.event.SelectionChangeEvent;

/** View initialization and listeners extracted from UnifiedEditorFragment (W-13 pass 3). */
final class UnifiedEditorViewInitOps {

    private UnifiedEditorViewInitOps() {
    }

    static void initViews(UnifiedEditorFragment fragment, View view) {
        fragment.editor = view.findViewById(R.id.editor);
        fragment.symbolInputView = view.findViewById(R.id.symbol_input_view);
        fragment.searchPanel = view.findViewById(R.id.search_panel);
        fragment.replacePanel = view.findViewById(R.id.replace_panel);
        fragment.searchInputLayout = view.findViewById(R.id.search_input_layout);
        fragment.searchInput = view.findViewById(R.id.search_input);
        fragment.replaceInput = view.findViewById(R.id.replace_input);
        fragment.btnSearchPrev = view.findViewById(R.id.btn_search_prev);
        fragment.btnSearchNext = view.findViewById(R.id.btn_search_next);
        fragment.btnReplaceToggle = view.findViewById(R.id.btn_replace_toggle);
        fragment.btnReplaceAll = view.findViewById(R.id.btn_replace_all);
        fragment.btnSearchMenu = view.findViewById(R.id.btn_search_menu);
        fragment.btnStopSearch = view.findViewById(R.id.btn_stop_search);
//        symbolInput = view.findViewById(R.id.symbol_input);
//        symbolInputContainer = view.findViewById(R.id.symbol_input_container);
        fragment.loadingProgress = view.findViewById(R.id.loading_progress);
        fragment.linearHeader = view.findViewById(R.id.linear_header);
        fragment.textviewLineNo = view.findViewById(R.id.textview_lineNo);
        fragment.methodName = view.findViewById(R.id.methodName);
        if (fragment.methodName != null) {
            fragment.methodName.setOnClickListener(v -> {
                if (fragment.editor == null || fragment.editor.getText() == null) return;
                int cursorLine = fragment.editor.getCursor().getLeftLine();
                SmaliCursorUtils.MethodInfo info = SmaliCursorUtils.getMethodInfo(fragment.editor.getText(), cursorLine);
                if (info == null || info.startLine < 0) return;
                String mName = info.name != null ? info.name : "method";
                PopupMenus.show(v, menu -> {
                    menu.add(0, 1, 0, fragment.getString(R.string.trace_to_method) + " (" + mName + ")");
                    menu.add(0, 2, 1, fragment.getString(R.string.trace_method_callers));
                    menu.add(0, 3, 2, fragment.getString(R.string.decompile_method_java));
                }, item -> {
                    Activity act = fragment.getActivity();
                    if (!(act instanceof DexEditorActivity activity)) return false;
                    switch (item.getItemId()) {
                        case 1:
                            fragment.editor.jumpToLine(info.startLine + 1);
                            fragment.editor.setSelection(info.startLine, 0);
                            break;
                        case 2:
                            if (info.name != null) {
                                String proto = UnifiedEditorSmaliNavOps.extractProto(info.signature);
                                activity.searchMethodUsages(fragment.className, info.name, proto, false);
                            }
                            break;
                        case 3:
                            if (info.name != null) {
                                activity.decompileMethodToJava(fragment.className, info.name);
                            }
                            break;
                    }
                    return true;
                });
            });
        }
        fragment.textviewLeft = view.findViewById(R.id.textview_left);
        UnifiedEditorStatusOps.setupInteractiveStatusStrip(fragment, view);

        fragment.positionManager = EditorPositionManager.getInstance(fragment.requireContext());
        fragment.editorPrefs = UiPortsPrefs.uiStore().open("editor_prefs");
        fragment.sharedPreferences = UiPortsPrefs.uiStore().open("SelectedTranslationPackageName");
        fragment.preferencesEditor = fragment.sharedPreferences.edit();
        fragment.packageManager = fragment.requireContext().getPackageManager();

        if (fragment.symbolInputView != null) {
            fragment.symbolActionHost = new SoraSymbolActionHost(fragment.editor, fragment.isSmali ? "#" : "//",
                    () -> openSymbolDrawerScreen(fragment, false), (id, text, secondText, options) -> UnifiedEditorBottomBarOps.executeBottomBarCustomAction(fragment, id, text, secondText, options),
                    cmd -> routeHistoryCommand(fragment, cmd));
            fragment.symbolInputView.setOnOpenManagerListener(() -> {
                openSymbolDrawerScreen(fragment, false);
                return Unit.INSTANCE;
            });
            fragment.symbolInputView.setOnOpenSettingsListener(() -> {
                openSymbolDrawerScreen(fragment, false);
                return Unit.INSTANCE;
            });
            fragment.symbolInputView.setOnSymbolActionListener((symbol, longPress) -> {
                SymbolAction action = longPress ? symbol.getLongAction() : symbol.getShortAction();
                if (action == null || fragment.symbolActionHost == null) return;
                SymbolActionResult result = fragment.symbolInputView.executeAction(action, fragment.symbolActionHost,
                        SymbolActionCancellation.Companion.getNEVER());
                if (result instanceof SymbolActionResult.Failed && fragment.getActivity() != null)
                    new ErrorUtil(fragment.getActivity()).showError(((SymbolActionResult.Failed) result).getCause());
            });

            // BaseActivity resizes the whole fragment.editor above the IME. Moving only
            // the symbol bar left completion geometry behind the keyboard and
            // double-offset the bar on devices that already applied adjustResize.
            fragment.symbolInputView.setTranslationY(0);
        }

        if (fragment.textviewLeft != null) fragment.textviewLeft.setText(!TextUtils.isEmpty(fragment.title) ? fragment.title : fragment.getString(R.string.ellipsis));

        setupHeaderListeners(fragment);
        setupSearchListeners(fragment);
    }

    /**
     * Routes symbol-bar history commands. A bound business session owns
     * history; without one the legacy Sora stack handles the command.
     */
    static boolean routeHistoryCommand(UnifiedEditorFragment fragment, String commandId) {
        boolean undo = "undo".equals(commandId) || "history.undo".equals(commandId);
        boolean redo = "redo".equals(commandId) || "history.redo".equals(commandId);
        if (!undo && !redo) return false;
        if (fragment.businessSession != null) return undo ? fragment.undoFromBusiness() : fragment.redoFromBusiness();
        if (fragment.editor == null) return false;
        if (undo) {
            if (!fragment.editor.canUndo()) return false;
            fragment.editor.undo();
        } else {
            if (!fragment.editor.canRedo()) return false;
            fragment.editor.redo();
        }
        return true;
    }

    static void setupHeaderListeners(UnifiedEditorFragment fragment) {
        if (fragment.linearHeader == null) return;
        View linearLeft = fragment.linearHeader.findViewById(R.id.linear_left);
        View linearRight = fragment.linearHeader.findViewById(R.id.linear_right);

        View.OnLongClickListener selectMethodListener = v -> {
            if (fragment.isSmali && fragment.currentMethodInfo != null && fragment.currentMethodInfo.startLine != -1 && fragment.currentMethodInfo.endLine != -1) {
                fragment.editor.setSelectionRegion(fragment.currentMethodInfo.startLine, 0, fragment.currentMethodInfo.endLine,
                        fragment.editor.getText().getColumnCount(fragment.currentMethodInfo.endLine));
                return true;
            }
            return false;
        };

        if (linearLeft != null) {
            linearLeft.setOnClickListener(v -> {
                Activity act = fragment.getActivity();
                if (act instanceof DexEditorActivity) ((DexEditorActivity) act).toggleDrawer();
            });
            linearLeft.setOnLongClickListener(v -> {
                if (fragment.getContext() == null) return false;
                PopupMenus.show(v, menu -> {
                    menu.add(1, 1, 1, fragment.title);
                    menu.add(2, 2, 2, fragment.className.replace('/', '.'));
                    menu.add(3, 3, 3, fragment.className);
                    menu.add(4, 4, 4, "L" + fragment.className + ";");
                    menu.add(5, 5, 5, R.string.locate);
                }, menuItem -> {
                    int id = menuItem.getItemId();
                    if (id == 5) {
                        Activity act = fragment.getActivity();
                        if (act instanceof DexEditorActivity activity) activity.locateClass(fragment.className);
                    } else {
                        CopyUtil.copyToClipboard(fragment.requireActivity(), Objects.requireNonNull(menuItem.getTitle()).toString());
                    }
                    return true;
                });
                return true;
            });
        }

        if (linearRight != null) {
            linearRight.setOnClickListener(v -> fragment.showMethodFieldList());
            linearRight.setOnLongClickListener(selectMethodListener);
        }
        if (fragment.textviewLineNo != null) fragment.textviewLineNo.setOnLongClickListener(selectMethodListener);
    }

    static void setupSearchListeners(UnifiedEditorFragment fragment) {
        SearchHistoryDropdown.attach(fragment.searchInputLayout, fragment.searchInput, UnifiedEditorFragment.KEY_EDITOR_SEARCH, fragment.getActivity(), null);
        fragment.btnSearchPrev.setOnClickListener(v -> UnifiedEditorSearchOps.goToMatch(fragment, false));
        fragment.btnSearchNext.setOnClickListener(v -> UnifiedEditorSearchOps.goToMatch(fragment, true));
        fragment.searchInput.setOnEditorActionListener((v, actionId, event) -> {
            UnifiedEditorSearchOps.performSearch(fragment);
            return true;
        });
        fragment.btnReplaceToggle.setOnClickListener(v -> {
            if (!fragment.replaceMode) {
                fragment.replaceMode = true;
                fragment.replacePanel.setVisibility(View.VISIBLE);
            } else {
                UnifiedEditorSearchOps.performReplace(fragment);
            }
        });
        fragment.btnReplaceAll.setOnClickListener(v -> UnifiedEditorSearchOps.performReplaceAll(fragment));
        fragment.btnSearchMenu.setOnClickListener(v -> {
            PopupMenus.show(fragment.btnSearchMenu, menu -> {
                menu.add(0, 1, 0, R.string.regex).setCheckable(true).setChecked(fragment.regex);
                menu.add(0, 2, 0, R.string.whole_words).setCheckable(true).setChecked(fragment.wholeWord);
                menu.add(0, 3, 0, R.string.match_case).setCheckable(true).setChecked(fragment.matchCase);
            }, item -> {
                item.setChecked(!item.isChecked());
                switch (item.getItemId()) {
                    case 1: fragment.regex = item.isChecked(); break;
                    case 2: fragment.wholeWord = item.isChecked(); break;
                    case 3: fragment.matchCase = item.isChecked(); break;
                }
                return true;
            });
        });
        fragment.btnStopSearch.setOnClickListener(v -> {
            if (fragment.editor != null) fragment.editor.getSearcher().stopSearch();
            fragment.pendingReplaceGeneration++;
            fragment.lastSearchQuery = null;
            fragment.lastSearchType = null;
            fragment.lastIgnoreCase = false;
            fragment.searchPanel.setVisibility(View.GONE);
            fragment.replaceMode = false;
            fragment.replacePanel.setVisibility(View.GONE);
        });
    }

    static void initializeLogic(UnifiedEditorFragment fragment) {
        fragment.savedFont = SettingsFragment.getFontType(fragment.requireContext());
        fragment.editor.setLineNumberEnabled(UnifiedEditorFragment.resolveShowLineNumbers(fragment.editorPrefs));
        fragment.editor.subscribeEvent(ContentChangeEvent.class, (event, unsubscribe) -> {
            if (fragment.isInitializing) return;
            // shortcut: DEX smali tabs derive dirty state from the business
            // document; keep this flag for non-DEX editors until they migrate.
            if (fragment.businessSession == null) fragment.saved = false;
            Activity act = fragment.getActivity();
            if (act instanceof DexEditorActivity) {
                ((DexEditorActivity) act).onContentModified(fragment.className);
                ((DexEditorActivity) act).handleUndoRedo();
            }
            if (!fragment.isReload && !fragment.isClosing) {
                int position = fragment.editor.getCursor().getLeftLine();
                fragment.positionManager.savePosition(fragment.className, position, fragment.editor.getCursor().getLeftColumn());
            }
            fragment.isReload = false;
            UnifiedEditorStatusOps.updateInteractiveStatusStrip(fragment);
            if (fragment.callback != null) {
                fragment.callback.onContentModified(fragment.className);
                if (fragment.businessSession != null) {
                    fragment.callback.onUndoRedoChanged(fragment.canUndoFromBusiness(), fragment.canRedoFromBusiness());
                } else {
                    fragment.callback.onUndoRedoChanged(fragment.editor.canUndo(), fragment.editor.canRedo());
                }
            }
            if (fragment.editorPrefs != null && fragment.editorPrefs.getBoolean("pref_show_invisible_characters", false)) {
                EditorHelper.updateInvisibleCharacters(fragment.editor, true);
            }
        });
        fragment.editor.subscribeEvent(SelectionChangeEvent.class, (event, unsubscribe) -> {
            UnifiedEditorSessionOps.updateUndoRedoButtons(fragment);
            UnifiedEditorStatusOps.updateInteractiveStatusStrip(fragment);
            if (fragment.callback != null) {
                if (fragment.businessSession != null) {
                    fragment.callback.onUndoRedoChanged(fragment.canUndoFromBusiness(), fragment.canRedoFromBusiness());
                } else {
                    fragment.callback.onUndoRedoChanged(fragment.editor.canUndo(), fragment.editor.canRedo());
                }
            }
            if (!fragment.isNavigating) {
                UnifiedEditorNavigationOps.recordPosition(fragment, fragment.editor.getCursor().getLeftLine(), fragment.editor.getCursor().getLeftColumn());
            }
            if (fragment.isSmali) UnifiedEditorSmaliNavOps.updateSmaliCursorInfo(fragment);
        });

        AppExecutors.mainHandler().post(() -> {
            if (!fragment.isAdded()) return;
            UnifiedEditorSyntaxUiOps.updateEditorUI(fragment);
            UnifiedEditorSyntaxUiOps.loadEditorSettings(fragment, true);

            if (!fragment.contentApplied && fragment.initialContentText != null) {
                fragment.isInitializing = true;
                fragment.contentApplied = true;
                fragment.editor.setText(fragment.initialContentText);
                UnifiedEditorSessionOps.bindDexBusinessSession(fragment, fragment.initialContentText);
                UnifiedEditorSmaliNavOps.postInitialize(fragment, false);
            } else if (!fragment.contentApplied && fragment.isSmali) {
                UnifiedEditorSmaliNavOps.loadSmaliInBackground(fragment);
            }
        });
    }

    static void openSymbolDrawerScreen(UnifiedEditorFragment fragment, boolean settings) {
        fragment.startActivity(new Intent(fragment.requireContext(), SymbolDrawerActivity.class)
                .putExtra(SymbolDrawerActivity.EXTRA_SETTINGS, settings));
    }
}
