package io.github.abdurazaaqmohammed.ui.apk;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.ColorWheelView;

/** Format menu and range-wrap helpers extracted from ApkOverlayTools (W-13 pass 2). */
final class ApkOverlayFormatOps {

    private final ApkOverlayTools shell;
    private final ApkOverlayTools.Host host;

    ApkOverlayFormatOps(ApkOverlayTools shell) {
        this.shell = shell;
        this.host = shell.host;
    }

    private void feedback(int resId) {
        shell.feedback(resId);
    }

    private void feedback(CharSequence message) {
        shell.feedback(message);
    }

    void attachFormatMenu(EditText target) {
        if (target == null) return;
        target.setCustomSelectionActionModeCallback(new ActionMode.Callback() {
            public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                menu.add(0, 101, 0, R.string.bold);
                menu.add(0, 102, 1, R.string.italic);
                menu.add(0, 103, 2, R.string.underline);
                menu.add(0, 104, 3, R.string.color);
                menu.add(0, 105, 4, android.R.string.copy);
                menu.add(0, 106, 5, android.R.string.cut);
                menu.add(0, 107, 6, android.R.string.paste);
                menu.add(0, 108, 7, R.string.share_text);
                menu.add(0, 109, 8, android.R.string.selectAll);
                return true;
            }

            public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                return false;
            }

            public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                int start = target.getSelectionStart();
                int end = target.getSelectionEnd();
                if (start < 0 || end < 0) return false;
                if (start > end) {
                    int tmp = start;
                    start = end;
                    end = tmp;
                }
                switch (item.getItemId()) {
                    case 101:
                        wrapRange(target, start, end, "<b>", "</b>");
                        break;
                    case 102:
                        wrapRange(target, start, end, "<i>", "</i>");
                        break;
                    case 103:
                        wrapRange(target, start, end, "<u>", "</u>");
                        break;
                    case 104:
                        mode.finish();
                        shell.showColorWheelDialog(target, start, end);
                        return true;
                    case 105:
                        copyRange(start, end);
                        break;
                    case 106:
                        copyRange(start, end);
                        replaceRange(start, end, "");
                        break;
                    case 107:
                        pasteAt(start, end);
                        break;
                    case 108: {
                        String text = start == end ? shell.textOf(target)
                                : target.getText().toString().substring(start, end);
                        Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, text);
                        host.hostContext().startActivity(Intent.createChooser(share, "Share"));
                        break;
                    }
                    case 109:
                        target.selectAll();
                        return true;
                    default:
                        return false;
                }
                mode.finish();
                return true;
            }

            public void onDestroyActionMode(ActionMode mode) {
            }

            private void copyRange(int start, int end) {
                try {
                    String text = target.getText().toString().substring(start, end);
                    ClipboardManager cm = (ClipboardManager)
                            host.hostContext().getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("text", text));
                    feedback(host.hostContext().getString(R.string.copied_style));
                } catch (Exception ignored) {
                }
            }

            private void replaceRange(int start, int end, String replacement) {
                try {
                    Editable text = target.getText();
                    if (text != null) text.replace(start, end, replacement);
                } catch (Exception ignored) {
                }
            }

            private void pasteAt(int start, int end) {
                try {
                    ClipboardManager cm = (ClipboardManager)
                            host.hostContext().getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0) return;
                    CharSequence paste = cm.getPrimaryClip().getItemAt(0).coerceToText(host.hostContext());
                    if (paste != null) replaceRange(start, end, paste.toString());
                } catch (Exception ignored) {
                }
            }
        });
    }

    private static void wrapRange(EditText target, int start, int end, String open, String close) {
        if (target == null || target.getText() == null) return;
        try {
            Editable text = target.getText();
            int len = text.length();
            start = Math.max(0, Math.min(start, len));
            end = Math.max(0, Math.min(end, len));
            if (start == end) {
                text.insert(start, open + close);
                target.setSelection(start + open.length());
            } else {
                text.insert(end, close);
                text.insert(start, open);
                target.setSelection(end + open.length() + close.length());
            }
        } catch (Exception ignored) {
        }
    }

    void addFormatRow(LinearLayout row, EditText target) {
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int margin = shell.dp(3);
        int btnHeight = shell.dp(36);
        int smallWidth = shell.dp(44);
        String[][] buttons = {{"B", "<b>", "</b>"}, {"I", "<i>", "</i>"}, {"U", "<u>", "</u>"}};
        for (String[] spec : buttons) {
            MaterialButton btn = UiButtons.create(host.hostContext(), spec[0], UiButtons.Variant.PRIMARY);
            btn.setSingleLine(true);
            btn.setMaxLines(1);
            btn.setMinWidth(0);
            btn.setMinimumWidth(0);
            btn.setMinHeight(0);
            btn.setMinimumHeight(0);
            btn.setPadding(0, 0, 0, 0);
            btn.setFocusable(false);
            btn.setFocusableInTouchMode(false);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(smallWidth, btnHeight);
            params.setMargins(margin, 0, margin, 0);
            btn.setOnClickListener(v -> wrapSelection(target, spec[1], spec[2]));
            row.addView(btn, params);
        }
        MaterialButton colorBtn = UiButtons.create(host.hostContext(), R.string.color, UiButtons.Variant.PRIMARY);
        colorBtn.setSingleLine(true);
        colorBtn.setMaxLines(1);
        colorBtn.setMinWidth(0);
        colorBtn.setMinimumWidth(0);
        colorBtn.setMinHeight(0);
        colorBtn.setMinimumHeight(0);
        colorBtn.setPadding(shell.dp(8), 0, shell.dp(8), 0);
        colorBtn.setFocusable(false);
        colorBtn.setFocusableInTouchMode(false);
        LinearLayout.LayoutParams colorParams = new LinearLayout.LayoutParams(0, btnHeight, 1f);
        colorParams.setMargins(margin, 0, margin, 0);
        colorBtn.setOnClickListener(v -> showColorWheelDialog(target));
        row.addView(colorBtn, colorParams);
    }

    private static void wrapSelection(EditText target, String open, String close) {
        if (target == null) return;
        try {
            int start = target.getSelectionStart();
            int end = target.getSelectionEnd();
            if (start < 0 || end < 0) {
                target.append(open + close);
                target.setSelection(target.getText().length() - close.length());
                return;
            }
            if (start > end) {
                int tmp = start;
                start = end;
                end = tmp;
            }
            Editable text = target.getText();
            if (text == null) return;
            if (start == end) {
                text.insert(start, open + close);
                target.setSelection(start + open.length());
            } else {
                text.insert(end, close);
                text.insert(start, open);
                target.setSelection(end + open.length() + close.length());
            }
        } catch (Exception ignored) {
        }
    }

    private void showColorWheelDialog(EditText target) {
        int start = -1;
        int end = -1;
        try {
            start = target.getSelectionStart();
            end = target.getSelectionEnd();
        } catch (Exception ignored) {
        }
        showColorWheelDialog(target, start, end);
    }

    interface ColorPicked {
        void onColor(int argb, String hex);
    }

    void showColorWheel(int initialArgb, ColorPicked onApply) {
        LinearLayout root = new LinearLayout(host.hostContext());
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = shell.dp(16);
        root.setPadding(pad, pad, pad, 0);
        ColorWheelView wheel = new ColorWheelView(host.hostContext());
        LinearLayout.LayoutParams wheelParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, shell.dp(300));
        root.addView(wheel, wheelParams);
        LinearLayout previewRow = new LinearLayout(host.hostContext());
        previewRow.setOrientation(LinearLayout.HORIZONTAL);
        previewRow.setGravity(Gravity.CENTER_VERTICAL);
        View previewSwatch = new View(host.hostContext());
        LinearLayout.LayoutParams swatchParams = new LinearLayout.LayoutParams(shell.dp(48), shell.dp(48));
        swatchParams.rightMargin = shell.dp(8);
        previewRow.addView(previewSwatch, swatchParams);
        TextInputLayout hexInputBox = MpFields.outlinedText(host.hostContext(), "#RRGGBB", null, false);
        EditText hexInput = hexInputBox.getEditText();
        hexInput.setSingleLine(true);
        previewRow.addView(hexInputBox,
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(previewRow);
        SeekBar alphaBar = new SeekBar(host.hostContext());
        alphaBar.setMax(255);
        alphaBar.setProgress(255);
        root.addView(alphaBar);
        LinearLayout presetRow = new LinearLayout(host.hostContext());
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        int[] presets = {0xFFF44336, 0xFFE91E63, 0xFF9C27B0, 0xFF2196F3, 0xFF00BCD4,
                0xFF4CAF50, 0xFFFFEB3B, 0xFFFF9800, 0xFFFFC107, 0xFFFFFFFF, 0xFF9E9E9E, 0xFF000000};
        for (int color : presets) {
            TextView swatch = new TextView(host.hostContext());
            swatch.setBackgroundColor(color);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, shell.dp(32), 1f);
            int margin = shell.dp(2);
            params.setMargins(margin, margin, margin, margin);
            final int presetColor = color;
            swatch.setOnClickListener(v -> wheel.setColor(presetColor));
            presetRow.addView(swatch, params);
        }
        root.addView(presetRow);

        final boolean[] syncing = new boolean[1];
        Runnable syncFromWheel = () -> {
            if (syncing[0]) return;
            syncing[0] = true;
            try {
                int color = wheel.getColor(alphaBar.getProgress());
                previewSwatch.setBackgroundColor(color);
                String hex = String.format(alphaBar.getProgress() == 255 ? "#%06X" : "#%08X",
                        alphaBar.getProgress() == 255 ? (color & 0xFFFFFF) : color);
                String cur = hexInput.getText() == null ? "" : hexInput.getText().toString();
                if (!hex.equalsIgnoreCase(cur)) hexInput.setText(hex);
            } finally {
                syncing[0] = false;
            }
        };
        wheel.setListener(syncFromWheel);
        alphaBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                syncFromWheel.run();
            }

            public void onStartTrackingTouch(SeekBar s) {
            }

            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        hexInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (syncing[0]) return;
                syncing[0] = true;
                try {
                    String hex = s.toString().trim();
                    if (!hex.startsWith("#")) hex = "#" + hex;
                    if (hex.matches("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")) {
                        try {
                            int parsed = (int) Long.parseLong(hex.substring(1), 16)
                                    | (hex.length() == 7 ? 0xFF000000 : 0);
                            if ((parsed & 0xFFFFFF) != (wheel.getColor(255) & 0xFFFFFF)) {
                                wheel.setColor(parsed);
                            }
                        } catch (Exception ignored) {
                        }
                    }
                } finally {
                    syncing[0] = false;
                }
            }

            public void afterTextChanged(Editable s) {
            }
        });
        syncFromWheel.run();
        wheel.setColor(initialArgb);
        DialogUtil.confirm(BaseDialog.pinnedButtonBarBuilder(host.hostContext())
                .setTitle(R.string.pick_a_color)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.apply, (d, w) -> {
                    String hex = hexInput.getText() == null ? "" : hexInput.getText().toString().trim();
                    if (!hex.startsWith("#")) hex = "#" + hex;
                    if (!hex.matches("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")) {
                        feedback(R.string.invalid_hex_color);
                        return;
                    }
                    hex = hex.toUpperCase();
                    int argb;
                    try {
                        argb = (int) Long.parseLong(hex.substring(1), 16)
                                | (hex.length() == 7 ? 0xFF000000 : 0);
                    } catch (Exception e) {
                        feedback(R.string.invalid_hex_color);
                        return;
                    }
                    onApply.onColor(argb, hex);
                })
                );
    }

    void showColorWheelDialog(EditText target, int snapshotStart, int snapshotEnd) {
        final int[] snapshot = new int[]{snapshotStart, snapshotEnd};
        showColorWheel(0xFFFF0000, (argb, hex) -> {
            String tag = "<font color=\"" + hex + "\">";
            if (snapshot[0] >= 0 && snapshot[1] >= 0 && target.getText() != null) {
                int len = target.getText().length();
                int start = Math.max(0, Math.min(snapshot[0], len));
                int end = Math.max(0, Math.min(snapshot[1], len));
                if (start > end) {
                    int tmp = start;
                    start = end;
                    end = tmp;
                }
                try {
                    target.setSelection(start, end);
                } catch (Exception ignored) {
                }
            }
            wrapSelection(target, tag, "</font>");
        });
    }
}
