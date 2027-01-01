package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.graphics.Color;
import android.content.Context;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.widget.AppCompatEditText;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.viewer.elf.SOEditorActivity.FunctionEntry;

/**
 * File marks overlay screen for SOEditorActivity.
 * Extracted from SOEditorOverlayScreens. W-13 satellite shrink.
 */
final class SOEditorFileMarksScreen {

    static void open(SOEditorActivity activity, SOEditorOverlayScreens host) {
        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int primary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        LinearLayout screen = host.createOverlayScaffold(activity, "File marks", false);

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
                    host.openFileMarksScreen(activity);
                });

                row.addView(textCol);
                row.addView(del);
                row.setOnClickListener(v -> host.jumpToVa(activity, fm.va, host.convertAddress(activity, fm.va, true)));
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

    static List<FileMarkItem> loadFileMarks(SOEditorActivity activity) {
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

    static String findFunctionName(SOEditorActivity activity, long va) {
        for (FunctionEntry fe : activity.allFunctions) {
            if (fe.va == va && fe.name != null && !fe.name.isEmpty()) return fe.name;
        }
        return String.format(Locale.US, "sub_%x", va & 0xFFFFFFFFL);
    }
}
