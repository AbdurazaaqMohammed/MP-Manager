package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.widget.AppCompatEditText;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.preference.PreferenceManager;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.Collections;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.api.ElfPatch;
import io.github.abdurazaaqmohammed.re.api.ElfPatchQueue;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.viewer.elf.SOEditorActivity.FunctionEntry;
import io.github.abdurazaaqmohammed.ui.viewer.elf.SOEditorActivity.StringEntry;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Overlay screens for SOEditorActivity: overflow menus, patch undo/redo wrappers,
 * goto dialog with history, file marks screen and changes screen.
 * Extracted from SOEditorActivity. W-13 pass 2.
 */
final class SOEditorOverlayScreens {

    static final String PREF_GOTO_HISTORY = "so_editor_goto_history";
    static final int MAX_GOTO_HISTORY = 16;

    // Overlay UI state. Shell touches these from onResume/onBackPressed.
    View overlayScreenView;
    LinearLayout changesListContainer;
    TextView changesEmptyView;
    ImageButton overlaySaveBtn;
    final java.util.Deque<SOEditorShared.PatchUndoOp> patchUndoStack = new java.util.ArrayDeque<>();
    final java.util.Deque<SOEditorShared.PatchUndoOp> patchRedoStack = new java.util.ArrayDeque<>();

    void showOverflowMenu(SOEditorActivity activity, View anchor) {
        PopupMenus.show(anchor, menu -> {
            menu.add(0, 10, 0, "Goto").setIcon(R.drawable.ic_track_target_24);
            menu.add(0, 11, 1, "File marks").setIcon(R.drawable.baseline_bookmark_24);
            menu.add(0, 12, 2, "Changes").setIcon(R.drawable.ic_history);
            menu.add(0, 13, 3, "Exit").setIcon(R.drawable.baseline_exit_to_app_24);
            menu.add(0, 4, 4, "Credits").setIcon(R.drawable.baseline_info_24);
        }, item -> {
            switch (item.getItemId()) {
                case 10:
                    showGotoDialog(activity);
                    return true;
                case 11:
                    openFileMarksScreen(activity);
                    return true;
                case 12:
                    openChangesScreen(activity);
                    return true;
                case 13:
                    activity.finish();
                    return true;
                case 4:
                    activity.patchDialogs.showCreditsDialog(activity);
                    return true;
                default:
                    return false;
            }
        });
    }

    void showChangesOverflowMenu(SOEditorActivity activity, View anchor) {
        PopupMenus.show(anchor, menu -> {
            menu.add(0, 10, 0, "Goto").setIcon(R.drawable.ic_track_target_24);
            menu.add(0, 11, 1, "File marks").setIcon(R.drawable.baseline_bookmark_24);
            android.view.MenuItem undoItem = menu.add(0, 20, 2, "Undo")
                    .setIcon(R.drawable.hex_undo_24px);
            undoItem.setEnabled(!patchUndoStack.isEmpty());
            android.view.MenuItem redoItem = menu.add(0, 21, 3, "Redo")
                    .setIcon(R.drawable.hex_redo_24px);
            redoItem.setEnabled(!patchRedoStack.isEmpty());
            menu.add(0, 13, 4, "Exit").setIcon(R.drawable.baseline_exit_to_app_24);
        }, item -> {
            switch (item.getItemId()) {
                case 10:
                    showGotoDialog(activity);
                    return true;
                case 11:
                    openFileMarksScreen(activity);
                    return true;
                case 20:
                    undoLastPatchChange(activity);
                    return true;
                case 21:
                    redoLastPatchChange(activity);
                    return true;
                case 13:
                    activity.finish();
                    return true;
                default:
                    return false;
            }
        });
    }

    void undoLastPatchChange(SOEditorActivity activity) {
        SOEditorShared.undoLastPatchChange(activity.soPath, activity.patchQueue, patchUndoStack, patchRedoStack,
                msg -> MpFeedback.show(activity, msg, null), "Undone",
                e -> "Undo failed: " + Exceptions.briefMessage(e),
                () -> {
                    activity.updateSaveButtonState();
                    updateOverlaySaveButton(activity);
                    if (activity.currentTab == SOEditorActivity.TAB_STRUCTURE) activity.renderStructureTab();
                    renderChangesList(activity);
                });
    }

    void redoLastPatchChange(SOEditorActivity activity) {
        SOEditorShared.redoLastPatchChange(activity.soPath, activity.patchQueue, patchUndoStack, patchRedoStack,
                msg -> MpFeedback.show(activity, msg, null), "Redone",
                e -> "Redo failed: " + Exceptions.briefMessage(e),
                () -> {
                    activity.updateSaveButtonState();
                    updateOverlaySaveButton(activity);
                    if (activity.currentTab == SOEditorActivity.TAB_STRUCTURE) activity.renderStructureTab();
                    renderChangesList(activity);
                });
    }

    void updateOverlaySaveButton(SOEditorActivity activity) {
        SOEditorShared.updateOverlaySaveButton(activity, overlaySaveBtn, activity.patchDialogs.savingPatches, activity.patchQueue);
    }

    void closeOverlayScreen(SOEditorActivity activity) {
        if (overlayScreenView != null && overlayScreenView.getParent() instanceof ViewGroup) {
            ((ViewGroup) overlayScreenView.getParent()).removeView(overlayScreenView);
        }
        overlayScreenView = null;
        changesListContainer = null;
        changesEmptyView = null;
        overlaySaveBtn = null;
    }

    LinearLayout createOverlayScaffold(SOEditorActivity activity, String sectionTitle, boolean useChangesMenu) {
        closeOverlayScreen(activity);
        LinearLayout screen = SOEditorShared.createOverlayScaffold(activity, activity.getString(R.string.so_editor_title),
                activity.soPath, 44, activity::closeOverlayScreen,
                v -> {
                    if (useChangesMenu) showChangesOverflowMenu(activity, v);
                    else showOverflowMenu(activity, v);
                },
                activity::confirmApplyPatches,
                btn -> {
                    overlaySaveBtn = btn;
                    updateOverlaySaveButton(activity);
                });
        overlayScreenView = screen;
        return screen;
    }

    void showGotoDialog(SOEditorActivity activity) {
        MaterialAlertDialogBuilder b = BaseDialog.builder(activity);
        Context ctx = b.getContext();

        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int primary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(activity.dp(20), activity.dp(16), activity.dp(20), activity.dp(4));

        // Address type dropdown (VA / OFF)
        TextInputLayout typeBox = MpFields.exposedSelect(ctx, "Address type", new String[]{"VA", "OFF"}, 0, null);
        final int[] vaPos = {0};
        MaterialAutoCompleteTextView typeInput = (MaterialAutoCompleteTextView) typeBox.getEditText();
        root.addView(typeBox);

        // Hex input + history dropdown arrow
        LinearLayout inputRow = new LinearLayout(activity);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams irLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        irLp.topMargin = activity.dp(12);
        inputRow.setLayoutParams(irLp);

        TextInputLayout addrBox = MpFields.outlinedText(ctx, null, "00000000", false);
        final EditText addrInput = addrBox.getEditText();
        addrInput.setText("00000000");
        addrInput.setTypeface(Typeface.MONOSPACE);
        addrInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        addrInput.setTextColor(onSurface);
        addrInput.setHintTextColor(onSurfaceVariant);
        addrInput.setSelectAllOnFocus(true);

        ImageButton histBtn = new ImageButton(activity);
        histBtn.setImageResource(R.drawable.arrow_drop_down_24px);
        histBtn.setContentDescription("Goto history");
        histBtn.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        histBtn.setLayoutParams(new LinearLayout.LayoutParams(activity.dp(40), activity.dp(40)));
        DrawableCompat.setTint(histBtn.getDrawable(), onSurfaceVariant);
        histBtn.setOnClickListener(v -> {
            List<String> hist = loadGotoHistory(activity);
            if (hist.isEmpty()) {
                MpFeedback.show(activity, "No history yet", null);
                return;
            }
            PopupMenus.show(v, menu -> {
                for (int i = 0; i < hist.size(); i++) {
                    menu.add(0, i, i, hist.get(i));
                }
            }, item -> {
                int idx = item.getItemId();
                if (idx >= 0 && idx < hist.size()) {
                    addrInput.setText(hist.get(idx));
                    addrInput.setSelection(addrInput.getText() != null ? addrInput.getText().length() : 0);
                }
                return true;
            });
        });

        inputRow.addView(addrBox, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        inputRow.addView(histBtn);
        root.addView(inputRow);

        // Live converted preview
        TextView previewTv = new TextView(activity);
        previewTv.setText("→ OFF 00000000");
        previewTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        previewTv.setTypeface(Typeface.MONOSPACE);
        previewTv.setTextColor(primary);
        previewTv.setPadding(0, activity.dp(10), 0, activity.dp(4));
        AppFont.applyTo(previewTv);
        root.addView(previewTv);

        Runnable updatePreview = () -> {
            String raw = addrInput.getText() != null ? addrInput.getText().toString().trim() : "";
            boolean isVa = vaPos[0] == 0;
            String other = isVa ? "OFF" : "VA";
            long parsed = UiPortsEditor.soNumericRules().parseHexAddress(raw);
            if (parsed < 0) {
                previewTv.setText("→ " + other + " Invalid");
                return;
            }
            long converted = convertAddress(activity, parsed, isVa);
            if (converted >= 0) {
                previewTv.setText(String.format(Locale.US, "→ %s %08X", other, converted & 0xFFFFFFFFL));
            } else {
                previewTv.setText("→ " + other + " N/A");
            }
        };

        addrInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { updatePreview.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        MpFields.bindExposedSelect(typeBox, typeInput, new String[]{"VA", "OFF"}, 0, pos -> { vaPos[0] = pos; updatePreview.run(); });
        updatePreview.run();

        b.setTitle("Goto");
        b.setView(root);
        b.setNegativeButton("CANCEL", null);
        b.setPositiveButton("OK", (d, w) -> {
            String raw = addrInput.getText() != null ? addrInput.getText().toString().trim() : "";
            long parsed = UiPortsEditor.soNumericRules().parseHexAddress(raw);
            if (parsed < 0) {
                MpFeedback.show(activity, "Invalid hex address", null);
                return;
            }
            saveGotoHistory(activity, String.format(Locale.US, "%08X", parsed & 0xFFFFFFFFL));
            boolean isVa = vaPos[0] == 0;
            long targetVa = isVa ? parsed : convertAddress(activity, parsed, false);
            long targetOff = isVa ? convertAddress(activity, parsed, true) : parsed;
            if (targetVa < 0 && targetOff < 0) {
                MpFeedback.show(activity, "Address not mapped", null);
                return;
            }
            if (targetVa < 0) targetVa = targetOff;
            jumpToVa(activity, targetVa, targetOff);
        });
        activity.showDialog(b);
    }

    boolean soEditorShowExtraPref(SOEditorActivity activity) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(activity)
                    .getBoolean("so_editor_show_extra", true);
        } catch (Exception e) {
            return true;
        }
    }

    boolean soEditorReadableNamesPref(SOEditorActivity activity) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(activity)
                    .getBoolean("so_editor_readable_names", false);
        } catch (Exception e) {
            return false;
        }
    }

    void setSoEditorReadableNamesPref(SOEditorActivity activity, boolean readable) {
        try {
            PreferenceManager.getDefaultSharedPreferences(activity).edit()
                    .putBoolean("so_editor_readable_names", readable).apply();
        } catch (Exception ignored) {
        }
    }

    long convertAddress(SOEditorActivity activity, long addr, boolean vaToOff) {
        if (activity.soPath == null) return -1;
        try (RandomAccessFile localRaf = new RandomAccessFile(new File(activity.soPath), "r");
             ElfParser localElf = new ElfParser(localRaf)) {
            return vaToOff ? localElf.addrToOffset(addr) : localElf.offsetToAddr(addr);
        } catch (Exception ignored) {
            return -1;
        }
    }

    List<String> loadGotoHistory(SOEditorActivity activity) {
        SharedPreferences sp = activity.getSharedPreferences(PREF_GOTO_HISTORY, Context.MODE_PRIVATE);
        String raw = sp.getString("items", "");
        List<String> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String s : raw.split(",")) {
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    void saveGotoHistory(SOEditorActivity activity, String hex) {
        List<String> hist = loadGotoHistory(activity);
        hist.remove(hex);
        hist.add(0, hex);
        if (hist.size() > MAX_GOTO_HISTORY) {
            hist = hist.subList(0, MAX_GOTO_HISTORY);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < hist.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(hist.get(i));
        }
        activity.getSharedPreferences(PREF_GOTO_HISTORY, Context.MODE_PRIVATE).edit()
                .putString("items", sb.toString()).apply();
    }

    void jumpToVa(SOEditorActivity activity, long targetVa, long targetOff) {
        FunctionEntry match = null;
        for (FunctionEntry fe : activity.allFunctions) {
            if (fe.va == targetVa) {
                match = fe;
                break;
            }
            if (fe.size > 0 && targetVa >= fe.va && targetVa < fe.va + fe.size) {
                match = fe;
                break;
            }
        }
        if (match == null) {
            match = new FunctionEntry();
            match.name = String.format(Locale.US, "sub_%x", targetVa & 0xFFFFFFFFL);
            match.rawName = match.name;
            match.va = targetVa;
            match.fileOffset = targetOff >= 0 ? targetOff : targetVa;
            match.size = 64;
            match.isDart = activity.isDart;
        }
        closeOverlayScreen(activity);
        activity.openFunctionDetail(match, FunctionDetailActivity.TAB_DISASSEMBLY, false);
    }

    void openFileMarksScreen(SOEditorActivity activity) {
        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int primary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        LinearLayout screen = createOverlayScaffold(activity, "File marks", false);

        // Search bar
        LinearLayout searchRow = new LinearLayout(activity);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurfaceVariant, Color.TRANSPARENT));
        searchRow.setPadding(activity.dp(12), activity.dp(8), activity.dp(12), activity.dp(8));

        ImageView sIcon = new ImageView(activity);
        sIcon.setImageResource(R.drawable.baseline_search_24);
        sIcon.setLayoutParams(new LinearLayout.LayoutParams(activity.dp(24), activity.dp(24)));
        DrawableCompat.setTint(sIcon.getDrawable(), onSurfaceVariant);

        AppCompatEditText searchEt = new AppCompatEditText(activity);
        searchEt.setHint("Search");
        searchEt.setSingleLine(true);
        searchEt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        searchEt.setTextColor(onSurface);
        searchEt.setHintTextColor(onSurfaceVariant);
        searchEt.setBackground(null);
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        etLp.setMarginStart(activity.dp(8));
        searchEt.setLayoutParams(etLp);
        AppFont.applyTo(searchEt);

        searchRow.addView(sIcon);
        searchRow.addView(searchEt);
        screen.addView(searchRow);

        // Section header
        TextView header = new TextView(activity);
        header.setText("File marks");
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        AppFont.bold(header);
        header.setTextColor(primary);
        header.setPadding(activity.dp(16), activity.dp(12), activity.dp(16), activity.dp(6));
        AppFont.applyTo(header);
        screen.addView(header);

        ScrollView scroll = new ScrollView(activity);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        screen.addView(scroll);

        Runnable render = () -> {
            list.removeAllViews();
            String q = searchEt.getText() != null ? searchEt.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
            List<FileMarkItem> items = loadFileMarks(activity);
            int shown = 0;
            for (FileMarkItem fm : items) {
                if (!q.isEmpty()) {
                    String hay = (fm.label + " " + fm.kindLabel + " " + Long.toHexString(fm.va)).toLowerCase(Locale.ROOT);
                    if (!hay.contains(q)) continue;
                }
                shown++;
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(activity.dp(16), activity.dp(12), activity.dp(12), activity.dp(12));
                row.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
                row.setClickable(true);
                row.setFocusable(true);

                LinearLayout textCol = new LinearLayout(activity);
                textCol.setOrientation(LinearLayout.VERTICAL);
                textCol.setLayoutParams(new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView tvTitle = new TextView(activity);
                tvTitle.setText(fm.label);
                tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                tvTitle.setTextColor(onSurface);
                tvTitle.setSingleLine(true);
                tvTitle.setEllipsize(TextUtils.TruncateAt.END);
                AppFont.applyTo(tvTitle);

                TextView tvSub = new TextView(activity);
                tvSub.setText(String.format(Locale.US, "%s · VA %08X", fm.kindLabel, fm.va & 0xFFFFFFFFL));
                tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                tvSub.setTextColor(onSurfaceVariant);
                AppFont.applyTo(tvSub);

                textCol.addView(tvTitle);
                textCol.addView(tvSub);

                ImageButton del = new ImageButton(activity);
                del.setImageResource(R.drawable.ic_close);
                del.setContentDescription("Remove");
                del.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
                del.setLayoutParams(new LinearLayout.LayoutParams(activity.dp(36), activity.dp(36)));
                DrawableCompat.setTint(del.getDrawable(), onSurfaceVariant);
                del.setOnClickListener(v -> {
                    activity.setFunctionMeta(fm.kind, fm.va, "");
                    if (activity.functionAdapter != null) activity.functionAdapter.notifyDataSetChanged();
                    openFileMarksScreen(activity);
                });

                row.addView(textCol);
                row.addView(del);
                row.setOnClickListener(v -> jumpToVa(activity, fm.va, convertAddress(activity, fm.va, true)));
                list.addView(row);
            }
            if (shown == 0) {
                TextView empty = new TextView(activity);
                empty.setText("No data yet");
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                empty.setTextColor(onSurfaceVariant);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(activity.dp(16), activity.dp(64), activity.dp(16), activity.dp(64));
                AppFont.applyTo(empty);
                list.addView(empty);
            }
        };

        searchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        render.run();
    }

    private static final class FileMarkItem {
        final String kind;
        final String kindLabel;
        final long va;
        final String label;
        FileMarkItem(String kind, String kindLabel, long va, String label) {
            this.kind = kind;
            this.kindLabel = kindLabel;
            this.va = va;
            this.label = label;
        }
    }

    List<FileMarkItem> loadFileMarks(SOEditorActivity activity) {
        List<FileMarkItem> out = new ArrayList<>();
        if (activity.soPath == null) return out;
        Map<String, ?> all = activity.getSharedPreferences("so_editor_fn_meta", Context.MODE_PRIVATE).getAll();
        String pBm = "bm:" + activity.soPath + ":";
        String pNote = "note:" + activity.soPath + ":";
        String pAlias = "alias:" + activity.soPath + ":";
        for (Map.Entry<String, ?> e : all.entrySet()) {
            String k = e.getKey();
            String v = e.getValue() != null ? e.getValue().toString() : "";
            if (v.isEmpty()) continue;
            try {
                if (k.startsWith(pBm)) {
                    long va = Long.parseLong(k.substring(pBm.length()));
                    out.add(new FileMarkItem("bm", "Bookmark", va, findFunctionName(activity, va)));
                } else if (k.startsWith(pNote)) {
                    long va = Long.parseLong(k.substring(pNote.length()));
                    out.add(new FileMarkItem("note", "Note", va, v));
                } else if (k.startsWith(pAlias)) {
                    long va = Long.parseLong(k.substring(pAlias.length()));
                    out.add(new FileMarkItem("alias", "Alias", va, v));
                }
            } catch (NumberFormatException ignored) {
            }
        }
        Collections.sort(out, Comparator.comparingLong(a -> a.va));
        return out;
    }

    String findFunctionName(SOEditorActivity activity, long va) {
        for (FunctionEntry fe : activity.allFunctions) {
            if (fe.va == va && fe.name != null && !fe.name.isEmpty()) return fe.name;
        }
        return String.format(Locale.US, "sub_%x", va & 0xFFFFFFFFL);
    }

    void openChangesScreen(SOEditorActivity activity) {
        LinearLayout screen = createOverlayScaffold(activity, "Changes", true);
        SOEditorShared.openChangesScreen(activity, screen, "Changes", "No data yet",
                c -> changesListContainer = c, v -> changesEmptyView = v, activity::renderChangesList);
    }

    void renderChangesList(SOEditorActivity activity) {
        if (changesListContainer == null) return;
        changesListContainer.removeAllViews();
        List<ElfPatch> patches = activity.patchQueue.all();
        if (patches.isEmpty()) {
            if (changesEmptyView != null) {
                changesEmptyView.setText("No data yet");
                changesListContainer.addView(changesEmptyView);
            }
            return;
        }
        for (ElfPatch patch : patches) {
            CheckBox cb = new CheckBox(activity);
            cb.setChecked(patch.enabled);
            cb.setOnCheckedChangeListener((btn, isChecked) -> {
                boolean prev = patch.enabled;
                if (prev != isChecked) {
                    activity.patchQueue.setEnabled(patch.id, isChecked);
                    SOEditorShared.recordPatchToggle(patchUndoStack, patchRedoStack, patch, prev, isChecked);
                    activity.updateSaveButtonState();
                    updateOverlaySaveButton(activity);
                    if (activity.currentTab == SOEditorActivity.TAB_STRUCTURE) activity.renderStructureTab();
                }
            });

            changesListContainer.addView(SOEditorShared.buildPatchRow(activity, cb,
                    patch.label != null && !patch.label.isEmpty() ? patch.label : "Patch",
                    String.format(Locale.US, "OFF %08X · %s",
                            patch.offset & 0xFFFFFFFFL, ElfPatchQueue.toHex(patch.replacement)),
                    "Delete patch", 36, v -> {
                        activity.patchQueue.remove(patch.id);
                        SOEditorShared.recordPatchRemove(patchUndoStack, patchRedoStack, patch);
                        activity.updateSaveButtonState();
                        updateOverlaySaveButton(activity);
                        if (activity.currentTab == SOEditorActivity.TAB_STRUCTURE) activity.renderStructureTab();
                        renderChangesList(activity);
                    }));
        }
    }

}