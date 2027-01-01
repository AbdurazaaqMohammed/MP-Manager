package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.graphics.Color;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.nativelib.ElfParser;

import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.viewer.elf.SOEditorActivity.StringEntry;

/**
 * Xrefs bottom sheet for SOEditorActivity.
 * Extracted from SOEditorActivity. W-13 pass 1.
 */
final class SOEditorXrefsSheet {

    private SOEditorXrefsSheet() {
    }

    static void showXrefsSheet(SOEditorActivity activity, StringEntry se) {
        com.google.android.material.bottomsheet.BottomSheetDialog sheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(activity);

        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(activity.dp(16), activity.dp(16), activity.dp(16), activity.dp(16));

        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int colorPrimary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        // Header
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);

        TextView sheetTitle = new TextView(activity);
        sheetTitle.setText(se.text);
        sheetTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        AppFont.bold(sheetTitle);
        sheetTitle.setTextColor(onSurface);
        AppFont.applyTo(sheetTitle);
        header.addView(sheetTitle);

        TextView sheetSub = new TextView(activity);
        sheetSub.setText(String.format(Locale.US, "Find xrefs · %s",
                se.hasVa ? String.format(Locale.US, "VA %08X", se.va & 0xFFFFFFFFL)
                        : String.format(Locale.US, "OFF %08X", se.offset & 0xFFFFFFFFL)));
        sheetSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sheetSub.setTextColor(onSurfaceVariant);
        AppFont.applyTo(sheetSub);
        header.addView(sheetSub);

        container.addView(header);

        // Xref rows list (scrollable) - declared early for lambda capture
        final ScrollView xrefScroll = new ScrollView(activity);
        xrefScroll.setFillViewport(true);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, activity.dp(260));
        xrefScroll.setLayoutParams(scrollLp);

        final LinearLayout listContainer = new LinearLayout(activity);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        xrefScroll.addView(listContainer);
        container.addView(xrefScroll);

        // Footer count
        final TextView footerCount = new TextView(activity);
        footerCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        footerCount.setTextColor(onSurfaceVariant);
        footerCount.setPadding(0, activity.dp(8), 0, 0);
        AppFont.applyTo(footerCount);
        container.addView(footerCount);

        // Sub-tab bar
        LinearLayout tabBar = new LinearLayout(activity);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setPadding(0, activity.dp(12), 0, activity.dp(12));

        String[] tabLabels = {
                activity.getString(R.string.so_editor_xrefs_tab_all),
                activity.getString(R.string.so_editor_xrefs_tab_call),
                activity.getString(R.string.so_editor_xrefs_tab_jump),
                activity.getString(R.string.so_editor_xrefs_tab_data)
        };
        int[] tabKinds = { -1, 0, 1, 2 }; // CALL=0, BRANCH=1, DATA=2

        final int[] selectedKind = { -1 };

        for (int ti = 0; ti < tabLabels.length; ti++) {
            final int kind = tabKinds[ti];
            TextView t = new TextView(activity);
            t.setText(tabLabels[ti]);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            AppFont.setBold(t, ti == 0);
            t.setTextColor(ti == 0 ? colorPrimary : onSurfaceVariant);
            t.setGravity(Gravity.CENTER);
            t.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            t.setPadding(activity.dp(8), activity.dp(8), activity.dp(8), activity.dp(8));
            AppFont.applyTo(t);
            t.setTag(kind);
            t.setClickable(true);
            t.setFocusable(true);
            t.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
            t.setOnClickListener(v -> {
                selectedKind[0] = kind;
                refreshXrefTabs(activity, tabBar, kind);
                renderXrefRows(activity, listContainer, se, kind, onSurface, onSurfaceVariant, colorPrimary);
                updateXrefFooter(activity, footerCount, listContainer, se, kind);
            });
            tabBar.addView(t);

            // Underline
            View underline = new View(activity);
            underline.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, activity.dp(2)));
            underline.setBackgroundColor(ti == 0 ? colorPrimary
                    : MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
            underline.setTag(1000 + ti);
            tabBar.addView(underline);
        }

        container.addView(tabBar);

        // Initial render (All tab)
        refreshXrefTabs(activity, tabBar, -1);
        renderXrefRows(activity, listContainer, se, -1, onSurface, onSurfaceVariant, colorPrimary);
        updateXrefFooter(activity, footerCount, listContainer, se, -1);

        sheet.setContentView(container);
        sheet.show();
    }

    static void refreshXrefTabs(SOEditorActivity activity, LinearLayout tabBar, int selectedKind) {
        int colorPrimary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int surface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
        for (int i = 0; i < tabBar.getChildCount(); i++) {
            View v = tabBar.getChildAt(i);
            Object tag = v.getTag();
            if (tag instanceof Integer) {
                int id = (Integer) tag;
                if (id >= 0 && id < 1000 && v instanceof TextView) {
                    boolean active = id == selectedKind;
                    ((TextView) v).setTextColor(active ? colorPrimary : onSurfaceVariant);
                    AppFont.setBold((TextView) v, active);
                } else if (id >= 1000) {
                    int tabIndex = id - 1000;
                    int kind = new int[]{-1, 0, 1, 2}[tabIndex];
                    v.setBackgroundColor(kind == selectedKind ? colorPrimary : surface);
                }
            }
        }
    }

    static void renderXrefRows(SOEditorActivity activity, LinearLayout container, StringEntry se, int kind,
                                int onSurface, int onSurfaceVariant, int colorPrimary) {
        container.removeAllViews();
        // Synthetic xref rows for demonstration (real xrefs require disassembly analysis)
        List<StringEntry> xrefs = new ArrayList<>();
        if (activity.elf != null) {
            try {
                ElfParser.Section[] sections = activity.elf.sections();
                for (ElfParser.Section sec : sections) {
                    if (sec.name == null) continue;
                    if (!sec.name.equals(".rodata") && !sec.equals(".data")) continue;
                    byte[] data = activity.elf.readBytes(sec.offset, (int) Math.min(sec.size, 2 * 1024 * 1024));
                    if (data == null) continue;
                    // Look for references to the string's VA/offset as a pointer
                    long target = se.hasVa ? se.va : se.offset;
                    int ptrSize = activity.elf.is64 ? 8 : 4;
                    for (int i = 0; i + ptrSize <= data.length; i += ptrSize) {
                        long val;
                        if (activity.elf.is64) {
                            val = 0;
                            for (int j = 0; j < 8; j++) val |= ((long) (data[i + j] & 0xFF)) << (8 * j);
                        } else {
                            val = 0;
                            for (int j = 0; j < 4; j++) val |= ((long) (data[i + j] & 0xFF)) << (8 * j);
                        }
                        if (val == target) {
                            StringEntry xe = new StringEntry();
                            xe.text = ".quad 0x" + Long.toHexString(target & 0xFFFFFFFFL);
                            xe.va = sec.addr != 0 ? sec.addr + i : -1;
                            xe.offset = sec.offset + i;
                            xe.hasVa = sec.addr != 0;
                            xe.section = sec.name;
                            xrefs.add(xe);
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        if (xrefs.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText(activity.getString(R.string.so_editor_xrefs_scan_incomplete));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            empty.setTextColor(onSurfaceVariant);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, activity.dp(24), 0, activity.dp(24));
            AppFont.applyTo(empty);
            container.addView(empty);
        } else {
            for (StringEntry x : xrefs) {
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(activity.dp(12), activity.dp(8), activity.dp(12), activity.dp(8));
                row.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
                row.setClickable(true);

                TextView line1 = new TextView(activity);
                line1.setText(x.text);
                line1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                line1.setTextColor(onSurface);
                AppFont.applyTo(line1);
                row.addView(line1);

                String sub = String.format(Locale.US, "VA %08X · .quad 0x%08X · %s",
                        x.hasVa ? x.va & 0xFFFFFFFFL : 0L,
                        se.hasVa ? se.va & 0xFFFFFFFFL : 0L,
                        activity.getString(R.string.so_editor_xrefs_possible_ref));
                TextView line2 = new TextView(activity);
                line2.setText(sub);
                line2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                line2.setTextColor(onSurfaceVariant);
                AppFont.applyTo(line2);
                row.addView(line2);

                // Chevron
                ImageView chevron = new ImageView(activity);
                chevron.setImageResource(R.drawable.chevron_right_24px);
                chevron.setLayoutParams(new LinearLayout.LayoutParams(activity.dp(20), activity.dp(20)));
                DrawableCompat.setTint(chevron.getDrawable(), onSurfaceVariant);

                LinearLayout rowWrap = new LinearLayout(activity);
                rowWrap.setOrientation(LinearLayout.HORIZONTAL);
                rowWrap.setGravity(Gravity.CENTER_VERTICAL);
                rowWrap.addView(row);
                rowWrap.addView(chevron);

                container.addView(rowWrap);
            }
        }
    }

    static void updateXrefFooter(SOEditorActivity activity, TextView footer, LinearLayout container, StringEntry se, int kind) {
        int count = 0;
        for (int i = 0; i < container.getChildCount(); i++) {
            View v = container.getChildAt(i);
            if (v instanceof LinearLayout) count++;
        }
        footer.setText(String.format(Locale.US,
                activity.getString(R.string.so_editor_xrefs_found), count));
    }
}
