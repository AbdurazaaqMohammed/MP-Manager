package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.graphics.Color;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.color.MaterialColors;

import com.google.android.material.button.MaterialButton;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmInstruction;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmFunction;

import java.util.Locale;
import java.util.Map;

import java.util.regex.Pattern;

/**
 * Disassembly tab palette, neighbor lookup and boundary header rows for
 * FunctionDetailActivity. Extracted from FunctionDetailActivity. W-13 pass 2.
 */
final class FunctionDetailDisasmTab {

    RowPalette currentPalette(FunctionDetailActivity activity) {
        RowPalette p = new RowPalette();
        p.addr = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        p.branch = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        p.ret = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorError, Color.TRANSPARENT);
        p.load = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSecondary, Color.TRANSPARENT);
        p.normal = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        p.hex = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        return p;
    }

    ArmFunction findNeighborFunction(FunctionDetailActivity activity, int delta) {
        if (activity.currentFunction == null) return null;
        long curVa = activity.currentFunction.vaddr;
        if (!activity.allFunctions.isEmpty()) {
            int idx = -1;
            for (int i = 0; i < activity.allFunctions.size(); i++) {
                if (activity.allFunctions.get(i).vaddr == curVa) { idx = i; break; }
            }
            if (idx >= 0) {
                int target = idx + delta;
                if (target >= 0 && target < activity.allFunctions.size()) return activity.allFunctions.get(target);
            }
        }
        if (activity.functionIsDart && activity.dartFuncNames != null && !activity.dartFuncNames.isEmpty()) {
            long bestVa = delta < 0 ? -1L : Long.MAX_VALUE;
            String bestName = null;
            for (Map.Entry<Long, String> e : activity.dartFuncNames.entrySet()) {
                long va = e.getKey();
                if (delta < 0 && va < curVa && va > bestVa) {
                    bestVa = va;
                    bestName = e.getValue();
                } else if (delta > 0 && va > curVa && va < bestVa) {
                    bestVa = va;
                    bestName = e.getValue();
                }
            }
            if (bestName != null) {
                return new ArmFunction(bestVa, bestVa, 0L, bestName);
            }
        }
        return null;
    }

    void addFunctionHeaderDivider(FunctionDetailActivity activity, LinearLayout parent, int onSurface, int onSurfaceVariant) {
        addBoundaryHeaderRow(activity, parent, activity.getDisplayName(), activity.functionLibrary,
                activity.currentFunction != null ? activity.currentFunction.size : activity.functionSize,
                true, null);
    }

    void addBoundaryHeaderRow(FunctionDetailActivity activity, LinearLayout parent, String name, String lib,
                                      long sizeBytes, boolean active, View.OnClickListener onClick) {
        int outline = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutline, Color.TRANSPARENT);
        int outlineVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT);
        int containerHigh = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurfaceContainerHigh, Color.TRANSPARENT);
        int containerLow = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurfaceContainerLow, Color.TRANSPARENT);
        int secondary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSecondary, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        View topRule = new View(activity);
        topRule.setBackgroundColor(active ? outline : outlineVariant);
        topRule.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        parent.addView(topRule);

        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(active ? containerHigh : containerLow);
        bar.setPadding(activity.dp(10), activity.dp(7), activity.dp(10), activity.dp(7));
        if (onClick != null) {
            bar.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
            bar.setClickable(true);
            bar.setFocusable(true);
            bar.setOnClickListener(onClick);
        }

        TextView left = new TextView(activity);
        String title = (name != null && !name.isEmpty()) ? name : "unnamed";
        if (lib != null && !lib.isEmpty()) {
            title += " · " + lib;
        }
        left.setText(title);
        left.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        left.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        left.setTextColor(active ? secondary : onSurfaceVariant);
        left.setSingleLine(true);
        left.setEllipsize(TextUtils.TruncateAt.START);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(left);

        TextView right = new TextView(activity);
        right.setText(sizeBytes > 0 ? (sizeBytes + " B") : "jump");
        right.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        right.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        right.setTextColor(active ? secondary : onSurfaceVariant);
        android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
        pill.setCornerRadius(activity.dp(8));
        pill.setColor(active ? containerHigh : containerLow);
        right.setBackground(pill);
        right.setPadding(activity.dp(7), activity.dp(2), activity.dp(7), activity.dp(2));
        bar.addView(right);

        parent.addView(bar);

        View botRule = new View(activity);
        botRule.setBackgroundColor(active ? outline : outlineVariant);
        botRule.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        parent.addView(botRule);
    }

    void renderDisassemblyTab(FunctionDetailActivity activity, int onSurface, int onSurfaceVariant) {
        int primary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        // Header
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(activity.dp(4), activity.dp(4), activity.dp(4), activity.dp(8));

        TextView hName = new TextView(activity);
        hName.setText(activity.getDisplayName());
        hName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        AppFont.bold(hName);
        hName.setTextColor(onSurface);
        AppFont.applyTo(hName);
        header.addView(hName);

        if (activity.currentFunction.name != null && !activity.currentFunction.name.isEmpty()
                && !activity.currentFunction.name.equals(activity.getDisplayName())) {
            TextView hRaw = new TextView(activity);
            hRaw.setText(activity.currentFunction.name);
            hRaw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            hRaw.setTypeface(Typeface.MONOSPACE);
            hRaw.setTextColor(onSurfaceVariant);
            hRaw.setPadding(0, activity.dp(2), 0, 0);
            AppFont.applyTo(hRaw);
            header.addView(hRaw);
        }

        String mode = activity.isArm64 ? "AArch64" : (activity.currentFunction.isThumb ? "Thumb" : "A32");
        String bind = activity.currentFunction.bindName != null && !activity.currentFunction.bindName.isEmpty()
                ? activity.currentFunction.bindName : "LOCAL";
        TextView hMeta = new TextView(activity);
        hMeta.setText(String.format(Locale.US, "VA %s · Off %s · %d B · %s · %s",
                activity.formatHex(activity.currentFunction.vaddr), activity.formatHex(Math.max(0, activity.currentFunction.fileOffset)),
                activity.currentFunction.size, bind, mode));
        hMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hMeta.setTextColor(onSurfaceVariant);
        hMeta.setPadding(0, activity.dp(2), 0, 0);
        AppFont.applyTo(hMeta);
        header.addView(hMeta);

        if (!activity.instructions.isEmpty()) {
            TextView hCount = new TextView(activity);
            hCount.setText(activity.getString(R.string.so_editor_instruction_count, activity.instructions.size()));
            hCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            hCount.setTextColor(primary);
            hCount.setPadding(0, activity.dp(2), 0, 0);
            AppFont.applyTo(hCount);
            header.addView(hCount);
        }
        activity.contentContainer.addView(header);

        View div = new View(activity);
        div.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        div.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        ((LinearLayout.LayoutParams) div.getLayoutParams()).setMargins(0, activity.dp(4), 0, activity.dp(8));
        activity.contentContainer.addView(div);

        if (!activity.supportedElf) {
            activity.renderPlaceholderTab(activity.getString(R.string.so_editor_arch_unsupported), onSurfaceVariant);
            return;
        }
        if (activity.instructionsLoading) {
            activity.renderPlaceholderTab(activity.getString(R.string.so_editor_tab_hex_loading), onSurfaceVariant);
            return;
        }
        if (activity.loadError != null && activity.instructions.isEmpty()) {
            activity.renderPlaceholderTab(activity.loadError, onSurfaceVariant);
            return;
        }
        if (activity.instructions.isEmpty()) {
            activity.renderPlaceholderTab(activity.getString(R.string.so_editor_no_insns), onSurfaceVariant);
            return;
        }

        // Expand the visible page when an internal jump asks for a later row.
        long scrollTarget = -1;
        if (activity.pendingScrollVa >= 0) {
            int idx = activity.findInstructionIndex(activity.pendingScrollVa);
            if (idx >= 0) {
                if (idx >= activity.visibleInstructionCount) {
                    activity.visibleInstructionCount = Math.min(activity.instructions.size(), idx + 1);
                }
                scrollTarget = activity.pendingScrollVa;
            }
            activity.pendingScrollVa = -1;
        }
        if (activity.visibleInstructionCount <= 0) {
            activity.visibleInstructionCount = Math.min(FunctionDetailActivity.INSTRUCTION_PAGE_SIZE, activity.instructions.size());
        }
        activity.visibleInstructionCount = Math.min(activity.visibleInstructionCount, activity.instructions.size());

        RowPalette palette = currentPalette(activity);
        LinearLayout insnList = new LinearLayout(activity);
        insnList.setOrientation(LinearLayout.VERTICAL);

        ArmFunction prevNeighbor = findNeighborFunction(activity, -1);
        if (prevNeighbor != null) {
            final ArmFunction target = prevNeighbor;
            addBoundaryHeaderRow(activity, insnList, "↑ " + target.getDisplayName(), "",
                    target.size, false, v -> activity.navigateToFunction(target));
        }

        addFunctionHeaderDivider(activity, insnList, onSurface, onSurfaceVariant);
        activity.contentContainer.addView(insnList);
        appendInstructionRows(activity, insnList, 0, activity.visibleInstructionCount, palette);

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(0, activity.dp(8), 0, activity.dp(8));
        activity.contentContainer.addView(footer);
        addDisassemblyFooter(activity, footer, insnList, palette);

        ArmFunction nextNeighbor = findNeighborFunction(activity, 1);
        if (nextNeighbor != null) {
            final ArmFunction target = nextNeighbor;
            addBoundaryHeaderRow(activity, footer, "↓ " + target.getDisplayName(), "",
                    target.size, false, v -> activity.navigateToFunction(target));
        }

        if (scrollTarget >= 0) {
            final View targetRow = activity.renderedInstructionRows.get(scrollTarget);
            if (targetRow != null) {
                activity.contentScroll.post(() -> {
                    int[] rowLoc = new int[2];
                    int[] scrollLoc = new int[2];
                    targetRow.getLocationOnScreen(rowLoc);
                    activity.contentScroll.getLocationOnScreen(scrollLoc);
                    int delta = rowLoc[1] - scrollLoc[1];
                    activity.contentScroll.smoothScrollTo(0, Math.max(0,
                            activity.contentScroll.getScrollY() + delta - activity.dp(16)));
                });
            }
        }
    }

    void appendInstructionRows(FunctionDetailActivity activity, LinearLayout insnList, int from, int to, RowPalette palette) {
        for (int i = from; i < to && i < activity.instructions.size(); i++) {
            ArmInstruction inst = activity.instructions.get(i);
            LinearLayout row = makeInsnRow(activity, inst, palette);
            insnList.addView(row);
            activity.renderedInstructionRows.put(inst.address, row);
        }
    }
    void applyInsnRowSelectionBg(FunctionDetailActivity activity, View row, boolean selected) {
        if (selected) {
            row.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSecondaryContainer, Color.TRANSPARENT));
        } else {
            row.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        }
    }
    SpannableStringBuilder highlightAsmSyntax(FunctionDetailActivity activity, String text) {
        SpannableStringBuilder sb = new SpannableStringBuilder(text);
        if (text == null || text.isEmpty()) return sb;
        int colorOpcode = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSecondary, Color.TRANSPARENT);  // cyan / light blue
        int colorReg = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);     // light grey / white
        int colorHex = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorTertiary, Color.TRANSPARENT);      // purple / lavender
        int colorAnnot = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);     // green
        int colorComment = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT); // muted grey

        // Opcode (first token)
        int endOp = text.indexOf(' ');
        if (endOp <= 0) endOp = text.length();
        sb.setSpan(new ForegroundColorSpan(colorOpcode), 0, endOp, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new StyleSpan(Typeface.BOLD), 0, endOp, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);

        // Registers
        activity.applySpan(sb, Pattern.compile("\\b([xwXW]\\d{1,2}|wzr|xzr|sp|SP|xPP|xFP|xLR|xSP|xTHR|xDT|xHEAP|xNULL|r\\d{1,2}|lr|pc|fp)\\b"), colorReg);
        // Hex offsets, immediates, and branch target labels
        activity.applySpan(sb, Pattern.compile("-?#?0x[0-9a-fA-F]+|#?-?\\d+\\b|\\b(sub|loc)_[0-9a-fA-F]+\\b"), colorHex);
        // Inline annotations / resolved target names / strings
        activity.applySpan(sb, Pattern.compile("<[^>]+>|\"[^\"\\n]*\""), colorAnnot);
        // Secondary comments
        activity.applySpan(sb, Pattern.compile("(//|;).*$"), colorComment);
        return sb;
    }

    void addDisassemblyFooter(FunctionDetailActivity activity, LinearLayout footer, LinearLayout insnList, RowPalette palette) {
        footer.removeAllViews();
        int remainingInstr = activity.instructions.size() - activity.visibleInstructionCount;
        if (remainingInstr > 0) {
            MaterialButton more = UiButtons.create(activity,
                    activity.getString(R.string.so_editor_show_more, remainingInstr),
                    UiButtons.Variant.OUTLINED);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, activity.dp(4), 0, activity.dp(4));
            more.setLayoutParams(lp);
            more.setOnClickListener(v -> {
                int next = Math.min(activity.instructions.size(),
                        activity.visibleInstructionCount + FunctionDetailActivity.INSTRUCTION_PAGE_SIZE);
                appendInstructionRows(activity, insnList, activity.visibleInstructionCount, next, palette);
                activity.visibleInstructionCount = next;
                addDisassemblyFooter(activity, footer, insnList, palette);
            });
            footer.addView(more);
        }
        if (activity.supportedElf && activity.currentFunction != null
                && activity.currentFunction.fileOffset >= 0 && activity.currentFunction.size > activity.loadedBytes) {
            MaterialButton loadMore = UiButtons.create(activity,
                    R.string.so_editor_load_more_code, UiButtons.Variant.OUTLINED);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, activity.dp(4), 0, activity.dp(4));
            loadMore.setLayoutParams(lp);
            loadMore.setOnClickListener(v -> activity.loadMoreCode());
            footer.addView(loadMore);
        }
    }

    LinearLayout makeInsnRow(FunctionDetailActivity activity, ArmInstruction inst, RowPalette palette) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(activity.dp(4), activity.dp(4), activity.dp(4), activity.dp(4));
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);

        TextView addr = new TextView(activity);
        addr.setText(activity.formatHex(inst.address));
        addr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        addr.setTypeface(Typeface.MONOSPACE);
        addr.setTextColor(palette.addr);
        addr.setWidth(activity.dp(76));
        AppFont.applyTo(addr);

        LinearLayout textColumn = new LinearLayout(activity);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        textColumn.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        String line = inst.fullAsm != null && !inst.fullAsm.isEmpty()
                ? inst.fullAsm : (inst.mnemonic != null ? inst.mnemonic : ".inst");
        long branchTarget = inst.branchTarget;
        String annotation = "";
        if (branchTarget > 0) {
            long lookup = FunctionDetailActivity.port().normalizeSymbolAddress(branchTarget, activity.isArm64);
            ArmFunction target = activity.functionByVa.get(lookup);
            if (target != null && (activity.currentFunction == null || target.vaddr != activity.currentFunction.vaddr)) {
                annotation = "  <" + target.getDisplayName() + ">";
            } else if (activity.functionIsDart && activity.dartFuncNames != null) {
                String dName = activity.dartFuncNames.get(lookup);
                if (dName != null && !dName.isEmpty()) {
                    annotation = "  <" + dName + ">";
                }
            }
        }

        if (annotation.isEmpty() && activity.functionIsDart && activity.dartPoolNotes != null && !activity.dartPoolNotes.isEmpty()
                && (line.contains("X27") || line.contains("x27"))) {
            int hash = line.indexOf('#');
            if (hash >= 0) {
                int endIdx = hash + 1;
                while (endIdx < line.length() && (Character.isDigit(line.charAt(endIdx))
                        || line.charAt(endIdx) == 'x' || line.charAt(endIdx) == 'X'
                        || (line.charAt(endIdx) >= 'a' && line.charAt(endIdx) <= 'f')
                        || (line.charAt(endIdx) >= 'A' && line.charAt(endIdx) <= 'F'))) {
                    endIdx++;
                }
                String tok = line.substring(hash + 1, endIdx);
                try {
                    long poolOff = (tok.startsWith("0x") || tok.startsWith("0X"))
                            ? Long.parseUnsignedLong(tok.substring(2), 16)
                            : Long.parseLong(tok);
                    String note = activity.dartPoolNotes.get(poolOff);
                    if (note != null && !note.isEmpty()) {
                        annotation = "  ; PP -> " + note;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (annotation.isEmpty() && activity.functionIsDart) {
            String low = line.toLowerCase(Locale.ROOT);
            if (low.startsWith("brk")) {
                annotation = "  ; Throw or rethrow stub";
            } else {
                String sem = activity.dartSemanticAnnotation(line);
                if (sem != null && !sem.isEmpty()) {
                    annotation = "  ; " + sem;
                }
            }
        }
        if (annotation.isEmpty() && !activity.functionIsDart && activity.isArm64
                && (line.contains("[X0") || line.contains("[x0")) && line.contains("#")) {
            int hash = line.indexOf('#');
            int endIdx = hash + 1;
            while (endIdx < line.length() && (Character.isDigit(line.charAt(endIdx))
                    || line.charAt(endIdx) == 'x' || line.charAt(endIdx) == 'X'
                    || (line.charAt(endIdx) >= 'a' && line.charAt(endIdx) <= 'f')
                    || (line.charAt(endIdx) >= 'A' && line.charAt(endIdx) <= 'F'))) endIdx++;
            String tok = line.substring(hash + 1, endIdx);
            try {
                long off = (tok.startsWith("0x") || tok.startsWith("0X"))
                        ? Long.parseUnsignedLong(tok.substring(2), 16) : Long.parseLong(tok);
                String jni = FunctionDetailActivity.port().lookupJniEnv64(off);
                if (jni != null) annotation = "  ; JNIEnv->" + jni;
            } catch (NumberFormatException ignored) {}
        }
        TextView asm = new TextView(activity);
        String displayLine = activity.formatDartStyleAsm(line, activity.functionIsDart && activity.isArm64);
        asm.setText(highlightAsmSyntax(activity, displayLine + annotation));
        asm.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        asm.setTypeface(Typeface.MONOSPACE);
        asm.setTextColor(palette.normal);
        AppFont.applyTo(asm);
        textColumn.addView(asm);

        TextView hex = new TextView(activity);
        hex.setText(inst.getHexBytes());
        hex.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        hex.setTypeface(Typeface.MONOSPACE);
        hex.setTextColor(palette.hex);
        AppFont.applyTo(hex);
        textColumn.addView(hex);

        row.addView(addr);
        row.addView(textColumn);
        if (branchTarget > 0) {
            TextView chevron = new TextView(activity);
            chevron.setText(">");
            chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            chevron.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            chevron.setTextColor(palette.branch);
            chevron.setPadding(activity.dp(12), activity.dp(8), activity.dp(8), activity.dp(8));
            chevron.setGravity(Gravity.CENTER_VERTICAL);
            chevron.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
            chevron.setClickable(true);
            chevron.setFocusable(true);
            chevron.setOnClickListener(v -> activity.navigateToAddress(branchTarget));
            row.addView(chevron);
        }

        row.setContentDescription(activity.formatHex(inst.address) + ", " + line);
        row.setMinimumHeight(activity.dp(44));
        row.setClickable(true);
        row.setFocusable(true);
        boolean isSelected = activity.selectedInstructionVa > 0 && inst.address == activity.selectedInstructionVa;
        applyInsnRowSelectionBg(activity, row, isSelected);
        row.setOnClickListener(v -> {
            if (activity.selectedInstructionVa == inst.address) {
                // Second tap on already-selected instruction opens Edit activity.instructions dialog.
                activity.showEditInstructionsDialog(inst);
            } else {
                // First tap selects and highlights the instruction without opening the dialog.
                long prevVa = activity.selectedInstructionVa;
                activity.selectedInstructionVa = inst.address;
                if (prevVa > 0) {
                    View prevRow = activity.renderedInstructionRows.get(prevVa);
                    if (prevRow != null) applyInsnRowSelectionBg(activity, prevRow, false);
                }
                applyInsnRowSelectionBg(activity, row, true);
                if (activity.subtitleView != null) {
                    activity.subtitleView.setText(activity.getDisplayName() + " · VA " + activity.formatHex(inst.address));
                }
                activity.updateBottomBar();
            }
        });
        row.setOnLongClickListener(v -> {
            activity.copyToClipboard(activity.formatHex(inst.address) + ": " + line
                    + " [" + inst.getHexBytes() + "]",
                    activity.getString(R.string.so_editor_instruction_label));
            return true;
        });
        return row;
    }
}
