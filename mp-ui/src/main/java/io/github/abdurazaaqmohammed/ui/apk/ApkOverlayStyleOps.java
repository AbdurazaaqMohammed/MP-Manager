package io.github.abdurazaaqmohammed.ui.apk;

import android.content.res.ColorStateList;
import androidx.core.text.HtmlCompat;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.apk.OverlayErrorRules;
import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions;
import io.github.abdurazaaqmohammed.domain.apk.OverlayPathRules;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

import java.util.Arrays;

/** Style controls and widget drag helpers extracted from ApkOverlayTools (W-13 pass 2). */
final class ApkOverlayStyleOps {

    private final ApkOverlayTools shell;
    private final ApkOverlayTools.Host host;

    ApkOverlayStyleOps(ApkOverlayTools shell) {
        this.shell = shell;
        this.host = shell.host;
    }

    private void feedback(int resId) {
        shell.feedback(resId);
    }

    private void feedback(CharSequence message) {
        shell.feedback(message);
    }

    void setupStyleControls(View view, OverlayForm f, Runnable updatePreview) {
        View styleBox = view.findViewById(R.id.overlayStyleBox);
        view.findViewById(R.id.overlayStyleToggle).setOnClickListener(v -> {
            boolean show = styleBox.getVisibility() != View.VISIBLE;
            styleBox.setVisibility(show ? View.VISIBLE : View.GONE);
        });
        String[] orients = {"Top to bottom", "Left to right", "Top-left to bottom-right", "Bottom-left to top-right"};
        f.orientTv.setAdapter(new ArrayAdapter<>(host.hostContext(),
                android.R.layout.simple_dropdown_item_1line, orients));
        f.orientTv.setText(orients[0], false);
        f.bg1Btn.setOnClickListener(v -> shell.showColorWheel(f.bgC1, (argb, hex) -> {
            f.bgC1 = argb;
            refreshStyleLabels(f);
            updatePreview.run();
        }));
        f.bg2Btn.setOnClickListener(v -> shell.showColorWheel(f.bgC2set ? f.bgC2 : -16776961, (argb, hex) -> {
            f.bgC2 = argb;
            f.bgC2set = true;
            refreshStyleLabels(f);
            updatePreview.run();
        }));
        f.bg2Btn.setOnLongClickListener(v -> {
            f.bgC2set = false;
            refreshStyleLabels(f);
            updatePreview.run();
            feedback(host.hostContext().getString(R.string.overlay_gradient_cleared));
            return true;
        });
        f.borderColorBtn.setOnClickListener(v -> shell.showColorWheel(f.borderC, (argb, hex) -> {
            f.borderC = argb;
            refreshStyleLabels(f);
            updatePreview.run();
        }));
        f.renderAnimChips = () -> {
            if (f.animColorsRow == null) return;
            f.animColorsRow.removeAllViews();
            if (f.animColors.size() < 2) {
                while (f.animColors.size() < 2) f.animColors.add(f.animColors.isEmpty() ? -16776961 : -65536);
            }
            for (int i = 0; i < f.animColors.size(); i++) {
                final int idx = i;
                int color = f.animColors.get(idx);
                MaterialButton chip = UiButtons.create(host.hostContext(), "", UiButtons.Variant.PRIMARY);
                chip.setCornerRadius(shell.dp(24));
                try {
                    chip.setBackgroundTintList(ColorStateList.valueOf(color));
                } catch (Exception ignored) {
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(shell.dp(48), shell.dp(48));
                int m = shell.dp(4);
                lp.setMargins(m, 0, m, 0);
                chip.setLayoutParams(lp);
                chip.setOnClickListener(x -> shell.showColorWheel(color, (argb, hex) -> {
                    f.animColors.set(idx, argb);
                    f.renderAnimChips.run();
                    updatePreview.run();
                }));
                chip.setOnLongClickListener(x -> {
                    if (f.animColors.size() > 2) {
                        f.animColors.remove(idx);
                        f.renderAnimChips.run();
                        updatePreview.run();
                    } else {
                        feedback(host.hostContext().getString(R.string.overlay_need_two_colors));
                    }
                    return true;
                });
                f.animColorsRow.addView(chip);
            }
            MaterialButton add = UiButtons.create(host.hostContext(), "", UiButtons.Variant.PRIMARY);
            add.setBackgroundResource(R.drawable.add_24px);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(shell.dp(48), shell.dp(48));
            int am = shell.dp(4);
            alp.setMargins(am, 0, am, 0);
            add.setLayoutParams(alp);
            add.setOnClickListener(x -> shell.showColorWheel(-65536, (argb, hex) -> {
                f.animColors.add(argb);
                f.renderAnimChips.run();
                updatePreview.run();
            }));
            f.animColorsRow.addView(add);
        };
        f.renderAnimChips.run();
        f.titleColorBtn.setOnClickListener(v -> shell.showColorWheel(f.titleC == 0 ? -16777216 : f.titleC, (argb, hex) -> {
            f.titleC = argb;
            if (f.titleColorHex != null) f.titleColorHex.setText(hex);
            refreshStyleLabels(f);
            updatePreview.run();
        }));
        f.titleColorBtn.setOnLongClickListener(v -> {
            f.titleC = 0;
            if (f.titleColorHex != null) f.titleColorHex.setText("");
            refreshStyleLabels(f);
            updatePreview.run();
            return true;
        });
        if (f.titleColorHex != null) {
            f.titleColorHex.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                }

                public void onTextChanged(CharSequence s, int a, int b, int c) {
                    int parsed = parseHexColor(s.toString(), 0);
                    if (parsed != 0 || s.toString().trim().isEmpty()) {
                        f.titleC = parsed;
                        refreshStyleLabels(f);
                        updatePreview.run();
                    }
                }

                public void afterTextChanged(Editable s) {
                }
            });
        }
        f.bgSwitch.setOnCheckedChangeListener((b, c) -> updatePreview.run());
        f.animSwitch.setOnCheckedChangeListener((b, c) -> {
            f.animOn = c;
            if (f.animBox != null) f.animBox.setVisibility(c ? View.VISIBLE : View.GONE);
            updatePreview.run();
        });
        if (f.animBox != null) {
            f.animBox.setVisibility(f.animSwitch.isChecked() ? View.VISIBLE : View.GONE);
        }
        TextWatcher styleWatcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
                updatePreview.run();
            }

            public void afterTextChanged(Editable s) {
            }
        };
        f.radiusInput.addTextChangedListener(styleWatcher);
        f.borderWidthInput.addTextChangedListener(styleWatcher);
        f.speedInput.addTextChangedListener(styleWatcher);
        refreshStyleLabels(f);
    }

    static String shortHex(int color) { return OverlayPathRules.defaultInstance.shortHex(color); }

    void refreshStyleLabels(OverlayForm f) {
        f.bg1Btn.setText(host.hostContext().getString(R.string.bg_format, shortHex(f.bgC1)));
        f.bg2Btn.setText(f.bgC2set ? host.hostContext().getString(R.string.grad_format, shortHex(f.bgC2)) : host.hostContext().getString(R.string.gradient_none));
        f.borderColorBtn.setText(host.hostContext().getString(R.string.border_format, shortHex(f.borderC)));
        if (f.titleColorBtn != null) {
            f.titleColorBtn.setText("");
            try {
                if (f.titleC == 0) {
                    f.titleColorBtn.setBackgroundTintList(null);
                } else {
                    f.titleColorBtn.setBackgroundTintList(
                            ColorStateList.valueOf(f.titleC));
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static int parseHexColor(String text, int def) { return OverlayErrorRules.defaultInstance.parseHexColor(text, def); }

    static float parseFloatSafe(String text, float def) {
        try {
            return Float.parseFloat(text.trim());
        } catch (Exception e) {
            return def;
        }
    }

    static int parseIntSafe(String text, int def) { return OverlayErrorRules.defaultInstance.parseIntSafe(text, def); }

    void updateStylePreview(OverlayForm f) {
        try {
            float density = host.hostContext().getResources().getDisplayMetrics().density;
            f.radiusDp = parseFloatSafe(shell.textOf(f.radiusInput), 16f);
            f.borderDp = parseFloatSafe(shell.textOf(f.borderWidthInput), 0f);
            f.animMs = Math.max(100, parseIntSafe(shell.textOf(f.speedInput), 2500));
            String orientText = f.orientTv.getText() == null ? "" : f.orientTv.getText().toString();
            if (orientText.startsWith("Left")) f.orient = 1;
            else if (orientText.startsWith("Top-left")) f.orient = 2;
            else if (orientText.startsWith("Bottom")) f.orient = 3;
            else f.orient = 0;
            f.animOn = f.animSwitch.isChecked();
            int onSurface = MaterialColors.getColor(host.hostContext(),
                    com.google.android.material.R.attr.colorOnSurface, 0xFF000000);
            if (f.titleC != 0) f.dlgPreviewTitle.setTextColor(f.titleC);
            else f.dlgPreviewTitle.setTextColor(onSurface);
            f.dlgPreviewMsg.setTextColor(onSurface);
            boolean styled = f.bgSwitch.isChecked() || f.borderDp > 0;
            if (!styled) {
                f.dlgPreviewBox.setBackground(null);
                return;
            }
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(f.radiusDp * density);
            if (f.bgSwitch.isChecked()) {
                if (f.bgC2set) {
                    gd.setColors(new int[]{f.bgC1, f.bgC2});
                    GradientDrawable.Orientation[] values = {
                            GradientDrawable.Orientation.TOP_BOTTOM,
                            GradientDrawable.Orientation.LEFT_RIGHT,
                            GradientDrawable.Orientation.TL_BR,
                            GradientDrawable.Orientation.BL_TR};
                    gd.setOrientation(values[Math.max(0, Math.min(3, f.orient))]);
                } else {
                    gd.setColor(f.bgC1);
                }
            }
            if (f.borderDp > 0) {
                gd.setStroke((int) (f.borderDp * density + 0.5f), f.borderC);
            }
            f.dlgPreviewBox.setBackground(gd);
        } catch (Exception ignored) {
        }
    }

    static CharSequence displayText(String raw, boolean richText) {
        if (raw == null) raw = "";
        if (!richText) return raw;
        try {
            return HtmlCompat.fromHtml(raw,
                    HtmlCompat.FROM_HTML_MODE_LEGACY);
        } catch (Exception e) {
            return raw;
        }
    }

    GradientDrawable buildButtonDrawable(
            OverlayOptions.AdvWidget w) {
        float density = host.hostContext().getResources().getDisplayMetrics().density;
        GradientDrawable gd =
                new GradientDrawable();
        if (w.btnBg != 0 && w.btnBg2 != 0) {
            gd.setColors(new int[]{w.btnBg, w.btnBg2});
        } else if (w.btnBg != 0) {
            gd.setColor(w.btnBg);
        } else {
            return gd;
        }
        if (w.btnCornerRadiusDp > 0) gd.setCornerRadius(w.btnCornerRadiusDp * density);
        float borderDp = w.btnBorderWidthDp > 0 ? w.btnBorderWidthDp : (w.btnAnim ? 2f : 0f);
        if (borderDp > 0) {
            int bc = w.btnBorderColor != -1 ? w.btnBorderColor : w.btnBg;
            gd.setStroke(Math.max(1, (int) (borderDp * density + 0.5f)), bc);
        }
        return gd;
    }

    static int[] snapWidget(OverlayOptions.AdvWidget self, View dragged,
                                    int lPx, int tPx, FrameLayout canvas, float density) {
        int thresh = (int) (8 * density + 0.5f);

        int nl = lPx;
        int nt = tPx;
        int vw = dragged.getWidth() > 0 ? dragged.getWidth() : (int) (80 * density);
        int vh = dragged.getHeight() > 0 ? dragged.getHeight() : (int) (48 * density);
        int[] xs = new int[]{0, Math.max(0, (canvas.getWidth() - vw) / 2)};
        int[] ys = new int[]{0};
        if (canvas.getChildCount() > 0) {
            int[] extra = new int[canvas.getChildCount() * 3 + 2];
            System.arraycopy(xs, 0, extra, 0, xs.length);
            int n = xs.length;
            for (int i = 0; i < canvas.getChildCount(); i++) {
                View sib = canvas.getChildAt(i);
                if (sib == dragged) continue;
                extra[n++] = sib.getLeft();
                extra[n++] = sib.getRight();
                extra[n++] = sib.getLeft() + sib.getWidth() / 2;
            }
            xs = Arrays.copyOf(extra, n);
            int[] yextra = new int[canvas.getChildCount() * 3 + 1];
            yextra[0] = 0;
            int m = 1;
            for (int i = 0; i < canvas.getChildCount(); i++) {
                View sib = canvas.getChildAt(i);
                if (sib == dragged) continue;
                yextra[m++] = sib.getTop();
                yextra[m++] = sib.getBottom();
                yextra[m++] = sib.getTop() + sib.getHeight() / 2;
            }
            ys = Arrays.copyOf(yextra, m);
        }
        int[] xEdges = new int[]{nl, nl + vw, nl + vw / 2};
        int bestDx = 0;
        boolean foundX = false;
        for (int xEdge : xEdges) {
            for (int gx : xs) {
                int d = gx - xEdge;
                if (Math.abs(d) <= thresh && (!foundX || Math.abs(d) < Math.abs(bestDx))) {
                    bestDx = d;
                    foundX = true;
                }
            }
        }
        if (foundX) nl += bestDx;
        int[] yEdges = new int[]{nt, nt + vh, nt + vh / 2};
        int bestDy = 0;
        boolean foundY = false;
        for (int yEdge : yEdges) {
            for (int gy : ys) {
                int d = gy - yEdge;
                if (Math.abs(d) <= thresh && (!foundY || Math.abs(d) < Math.abs(bestDy))) {
                    bestDy = d;
                    foundY = true;
                }
            }
        }
        if (foundY) nt += bestDy;
        return new int[]{Math.max(0, nl), Math.max(0, nt)};
    }
}
