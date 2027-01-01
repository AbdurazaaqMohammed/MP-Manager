package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.color.MaterialColors;

import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgBlock;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgEdge;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgEdgeKind;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DisasmLine;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * Control-flow tab for FunctionDetailActivity.
 * Extracted from FunctionDetailActivity. W-13 pass 2.
 */
final class FunctionDetailCfgTab {

    void renderControlFlowList(FunctionDetailActivity activity, int onSurface, int onSurfaceVariant) {
        if (activity.instructionsLoading) {
            activity.renderPlaceholderTab(activity.getString(R.string.so_editor_tab_hex_loading), onSurfaceVariant);
            return;
        }
        if (activity.currentCfg == null || activity.currentCfg.isEmpty()) {
            activity.renderPlaceholderTab(activity.getString(R.string.so_editor_no_insns), onSurfaceVariant);
            return;
        }

        LinearLayout sub = new LinearLayout(activity);
        sub.setOrientation(LinearLayout.HORIZONTAL);
        sub.setPadding(activity.dp(4), activity.dp(6), activity.dp(4), activity.dp(6));
        sub.setGravity(Gravity.CENTER_VERTICAL);

        TextView vaRange = new TextView(activity);
        vaRange.setText(activity.getString(R.string.so_editor_va_range,
                activity.formatHex(activity.currentFunction.vaddr),
                activity.formatHex(activity.currentFunction.vaddr + activity.currentFunction.size)));
        vaRange.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        AppFont.bold(vaRange);
        vaRange.setTextColor(onSurface);
        vaRange.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        AppFont.applyTo(vaRange);

        TextView count = new TextView(activity);
        String summaryMeta = activity.getString(R.string.so_editor_basic_blocks_count, activity.currentCfg.nodes.size())
                + " · " + activity.currentCfg.edgeCount() + " edges"
                + (activity.currentCfg.backEdgeCount > 0
                        ? " · " + activity.currentCfg.backEdgeCount + (activity.currentCfg.backEdgeCount == 1 ? " loop" : " loops")
                        : "");
        count.setText(summaryMeta);
        count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        count.setTextColor(onSurfaceVariant);
        AppFont.applyTo(count);

        sub.addView(vaRange);
        sub.addView(count);
        activity.contentContainer.addView(sub);

        View div = new View(activity);
        div.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        div.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        ((LinearLayout.LayoutParams) div.getLayoutParams()).setMargins(0, activity.dp(4), 0, activity.dp(8));
        activity.contentContainer.addView(div);

        if (activity.widgetCfg != null) {
            // Embedded vertical top-to-bottom CFG preview; tap anywhere to expand full screen.
            FrameLayout graphCard = new FrameLayout(activity);
            android.graphics.drawable.GradientDrawable cardBg = new android.graphics.drawable.GradientDrawable();
            cardBg.setCornerRadius(activity.dp(12));
            cardBg.setColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurfaceContainerLow, Color.TRANSPARENT));
            cardBg.setStroke(activity.dp(1), FunctionDetailActivity.withAlpha(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSecondary, Color.TRANSPARENT), 0x33));
            graphCard.setBackground(cardBg);
            graphCard.setClipToOutline(true);
            LinearLayout.LayoutParams gcLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, activity.dp(260));
            gcLp.bottomMargin = activity.dp(10);
            graphCard.setLayoutParams(gcLp);

            CfgView preview = new CfgView(activity);
            preview.setPreviewMode(true);
            preview.setGraph(activity.widgetCfg);
            preview.setOnExpandRequested(activity::showCfgDialog);
            graphCard.addView(preview, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            TextView expandBadge = new TextView(activity);
            expandBadge.setText("Tap for full screen ⤢");
            expandBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            AppFont.bold(expandBadge);
            expandBadge.setTextColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT));
            android.graphics.drawable.GradientDrawable badgeBg = new android.graphics.drawable.GradientDrawable();
            badgeBg.setCornerRadius(activity.dp(14));
            badgeBg.setColor(FunctionDetailActivity.withAlpha(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurfaceContainerHigh, Color.TRANSPARENT), 0xB8));
            expandBadge.setBackground(badgeBg);
            expandBadge.setPadding(activity.dp(10), activity.dp(4), activity.dp(10), activity.dp(4));
            AppFont.applyTo(expandBadge);
            FrameLayout.LayoutParams ebLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.END);
            ebLp.setMargins(activity.dp(8), activity.dp(8), activity.dp(8), activity.dp(8));
            expandBadge.setOnClickListener(v -> activity.showCfgDialog());
            graphCard.addView(expandBadge, ebLp);

            activity.contentContainer.addView(graphCard);
        }

        for (int i = 0; i < activity.currentCfg.nodes.size(); i++) {
            CfgBlock node = activity.currentCfg.nodes.get(i);
            CfgBlock next = i + 1 < activity.currentCfg.nodes.size()
                    ? activity.currentCfg.nodes.get(i + 1) : null;
            activity.contentContainer.addView(makeBlockCard(activity, node, next, onSurface, onSurfaceVariant));
        }
    }

    /** Returns MT-style inline Dart AOT semantic annotation for a CFG instruction, if any. */
    String dartSemanticAnnotation(FunctionDetailActivity activity, String rawText) {
        if (!activity.functionIsDart || rawText == null || rawText.isEmpty()) return null;
        String lower = rawText.toLowerCase(Locale.ROOT).replace('	', ' ').trim();
        // LoadClassId: ubfx xD, xS, #12, #20
        if (lower.startsWith("ubfx ") && lower.contains("#12") && lower.contains("#20")) {
            String[] parts = lower.substring(5).split(",");
            if (parts.length >= 2) {
                String dst = parts[0].trim().replace('x', 'r').replace('w', 'r');
                String src = parts[1].trim().replace('x', 'r').replace('w', 'r');
                return "LoadClassId · " + dst + " = classId(" + src + ")";
            }
        }
        // DecompressPointer: add xD, xD, x28, lsl #32
        if (lower.startsWith("add ") && lower.contains("x28") && lower.contains("lsl #32")) {
            String[] parts = lower.substring(4).split(",");
            if (parts.length >= 1) {
                String dst = parts[0].trim().replace('x', 'r');
                return "DecompressPointer · " + dst;
            }
        }
        // Global dispatch table load: ldr x30, [x21, x30, lsl #3]
        if (lower.startsWith("ldr ") && lower.contains("[x21")) {
            return "GDT[cid + disp]()";
        }
        // ObjectPool load: ldr xD, [x27, #imm]
        if ((lower.startsWith("ldr ") || lower.startsWith("ldur ")) && lower.contains("x27")) {
            int hash = lower.indexOf('#');
            if (hash >= 0) {
                int end = hash + 1;
                while (end < lower.length() && lower.charAt(end) != ']' && lower.charAt(end) != ',' && lower.charAt(end) != ' ') end++;
                String tok = lower.substring(hash + 1, end);
                try {
                    long off = tok.startsWith("0x") ? Long.parseUnsignedLong(tok.substring(2), 16) : Long.parseLong(tok);
                    String note = activity.dartPoolNotes != null ? activity.dartPoolNotes.get(off) : null;
                    if (note != null && !note.isEmpty()) {
                        return "PP[0x" + Long.toHexString(off) + "] · " + note;
                    }
                    return "PP[0x" + Long.toHexString(off) + "]";
                } catch (NumberFormatException ignored) {}
            }
        }
        // Dart field load: ldur wD, [xS, #imm]
        if (lower.startsWith("ldur ") && !lower.contains("x29") && !lower.contains("x27") && !lower.contains("x26")) {
            int lb = lower.indexOf('[');
            int hash = lower.indexOf('#');
            if (lb >= 0 && hash > lb) {
                String[] lhs = lower.substring(5, lb).split(",");
                String dst = lhs[0].trim().replace('w', 'r').replace('x', 'r');
                String baseReg = lower.substring(lb + 1, lower.indexOf(',', lb)).trim().replace('x', 'r');
                int end = hash + 1;
                while (end < lower.length() && lower.charAt(end) != ']' && lower.charAt(end) != ' ') end++;
                String off = lower.substring(hash + 1, end);
                if (!off.startsWith("-")) {
                    return "LoadField · " + dst + " = " + baseReg + ".field_" + off;
                }
            }
        }
        // Branch target function name
        if (lower.startsWith("bl ") && activity.dartFuncNames != null && !activity.dartFuncNames.isEmpty()) {
            int idx = lower.indexOf("0x");
            if (idx >= 0) {
                int end = idx + 2;
                while (end < lower.length() && Character.digit(lower.charAt(end), 16) >= 0) end++;
                try {
                    long target = Long.parseUnsignedLong(lower.substring(idx + 2, end), 16);
                    String fn = activity.dartFuncNames.get(target);
                    if (fn != null && !fn.isEmpty()) return "Call · " + fn;
                } catch (NumberFormatException ignored) {}
            }
        }
        return null;
    }

    LinearLayout makeBlockCard(FunctionDetailActivity activity, CfgBlock block, CfgBlock nextBlock,
                                       int onSurface, int onSurfaceVariant) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(activity.dp(12), activity.dp(10), activity.dp(12), activity.dp(10));
        card.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        card.setClickable(true);
        card.setFocusable(true);

        TextView header = new TextView(activity);
        header.setText(activity.formatHex(block.start));
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        AppFont.bold(header);
        header.setTextColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT));
        header.setPadding(0, 0, 0, activity.dp(6));
        AppFont.applyTo(header);
        card.addView(header);

        RowPalette palette = activity.currentPalette();
        for (DisasmLine insn : block.instructions) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(activity.dp(2), activity.dp(2), activity.dp(2), activity.dp(2));
            row.setGravity(Gravity.CENTER_VERTICAL);

            TextView addr = new TextView(activity);
            addr.setText(activity.formatHex(insn.address));
            addr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            addr.setTypeface(Typeface.MONOSPACE);
            addr.setTextColor(palette.addr);
            addr.setWidth(activity.dp(76));
            AppFont.applyTo(addr);

            LinearLayout rightCol = new LinearLayout(activity);
            rightCol.setOrientation(LinearLayout.VERTICAL);
            rightCol.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            String mnemonic = instMnemonic(insn.text);
            TextView text = new TextView(activity);
            text.setText(activity.highlightAsmSyntax(activity.formatDartStyleAsm(insn.text, activity.functionIsDart && activity.isArm64)));
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            text.setTypeface(Typeface.MONOSPACE);
            text.setTextColor(palette.normal);
            AppFont.applyTo(text);
            rightCol.addView(text);

            String semNote = activity.dartSemanticAnnotation(insn.text);
            if (semNote != null && !semNote.isEmpty()) {
                TextView noteTv = new TextView(activity);
                noteTv.setText(semNote);
                noteTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                noteTv.setTypeface(Typeface.MONOSPACE);
                noteTv.setTextColor(palette.branch);
                AppFont.applyTo(noteTv);
                rightCol.addView(noteTv);
            }

            row.addView(addr);
            row.addView(rightCol);
            card.addView(row);
        }

        // Branch & flow indicators (Condition true / Fall through / Jump / Return)
        if (!block.outgoing.isEmpty()) {
            LinearLayout edgesCol = new LinearLayout(activity);
            edgesCol.setOrientation(LinearLayout.VERTICAL);
            edgesCol.setPadding(activity.dp(2), activity.dp(6), activity.dp(2), activity.dp(2));
            for (CfgEdge edge : block.outgoing) {
                String edgeLabel;
                int edgeColor;
                if (edge.back) {
                    edgeLabel = "Jump → " + activity.formatHex(edge.to.start) + " (loop)";
                    edgeColor = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorTertiary, Color.TRANSPARENT);
                } else if (edge.kind == CfgEdgeKind.TRUE) {
                    edgeLabel = "Condition true → " + activity.formatHex(edge.to.start);
                    edgeColor = palette.branch;
                } else if (edge.kind == CfgEdgeKind.FALSE
                        || edge.kind == CfgEdgeKind.FALLTHROUGH) {
                    edgeLabel = "Fall through → " + activity.formatHex(edge.to.start);
                    edgeColor = palette.load;
                } else {
                    edgeLabel = "Jump → " + activity.formatHex(edge.to.start);
                    edgeColor = palette.load;
                }
                TextView eTv = new TextView(activity);
                eTv.setText(edgeLabel);
                eTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                eTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                eTv.setTextColor(edgeColor);
                eTv.setPadding(activity.dp(6), activity.dp(4), activity.dp(6), activity.dp(4));
                eTv.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
                eTv.setClickable(true);
                eTv.setFocusable(true);
                final long targetVa = edge.to.start;
                eTv.setOnClickListener(v -> {
                    if (activity.findInstructionIndex(targetVa) >= 0) {
                        activity.scrollToInstruction(targetVa);
                    }
                });
                AppFont.applyTo(eTv);
                edgesCol.addView(eTv);
            }
            card.addView(edgesCol);
        } else {
            TextView retTv = new TextView(activity);
            retTv.setText("Return / Exit");
            retTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            retTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            retTv.setTextColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorTertiary, Color.TRANSPARENT));
            retTv.setPadding(activity.dp(2), activity.dp(6), activity.dp(2), activity.dp(2));
            AppFont.applyTo(retTv);
            card.addView(retTv);
        }

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(0, activity.dp(4), 0, 0);

        TextView next = new TextView(activity);
        next.setText(R.string.so_editor_next_block);
        next.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        next.setTextColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT));
        next.setMinHeight(activity.dp(44));
        next.setGravity(Gravity.CENTER_VERTICAL);
        next.setPadding(activity.dp(4), 0, activity.dp(4), 0);
        AppFont.applyTo(next);
        next.setClickable(true);
        next.setFocusable(true);
        next.setOnClickListener(v -> {
            long targetVa = nextBlock != null ? nextBlock.start : block.end;
            if (activity.findInstructionIndex(targetVa) >= 0) {
                activity.scrollToInstruction(targetVa);
            } else if (nextBlock == null) {
                activity.showCfgDialog();
            }
        });
        footer.addView(next);

        card.addView(footer);

        card.setOnClickListener(v -> {
            if (activity.findInstructionIndex(block.start) >= 0) {
                activity.scrollToInstruction(block.start);
            }
        });
        return card;
    }

    private String instMnemonic(String text) {
        if (text == null || text.isEmpty()) return "";
        int end = text.indexOf(' ');
        return end > 0 ? text.substring(0, end) : text;
    }
}
