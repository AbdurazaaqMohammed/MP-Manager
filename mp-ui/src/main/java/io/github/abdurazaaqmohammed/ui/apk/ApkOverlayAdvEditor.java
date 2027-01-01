package io.github.abdurazaaqmohammed.ui.apk;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Base64;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions;
import io.github.abdurazaaqmohammed.feature.apk.ApkOverlayToolsConversion;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Advanced overlay widget editor extracted from ApkOverlayTools (W-13 pass 1). */
final class ApkOverlayAdvEditor {

    private final ApkOverlayTools shell;
    private final ApkOverlayTools.Host host;
    private final OverlayForm form;
    private final FrameLayout advCanvas;
    private final LinearLayout advProps;
    private final List<OverlayOptions.AdvWidget> advWidgets;
    private final OverlayOptions.AdvWidget[] advSelected;
    private final float advDensity;
    private final Runnable[] renderAdv = new Runnable[1];
    private final Runnable[] showAdvProps = new Runnable[1];

    ApkOverlayAdvEditor(ApkOverlayTools shell, View view, FrameLayout advCanvas, LinearLayout advProps,
            List<OverlayOptions.AdvWidget> advWidgets, OverlayOptions.AdvWidget[] advSelected,
            float advDensity, OverlayForm form) {
        this.shell = shell;
        this.host = shell.host;
        this.advCanvas = advCanvas;
        this.advProps = advProps;
        this.advWidgets = advWidgets;
        this.advSelected = advSelected;
        this.advDensity = advDensity;
        this.form = form;
        initLambdas();
    }

    private void initLambdas() {
        showAdvProps[0] = () -> {
            advProps.removeAllViews();
            OverlayOptions.AdvWidget w = advSelected[0];
            if (w == null) {
                TextView hint = new TextView(host.hostContext());
                hint.setText(host.hostContext().getString(R.string.tap_widget_hint));
                hint.setTextSize(13);
                advProps.addView(hint);
                return;
            }
            TextView header = new TextView(host.hostContext());
            header.setText(host.hostContext().getString(R.string.selected_format, w.kind));
            AppFont.bold(header);
            header.setTextSize(15);
            advProps.addView(header);
            io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar styleRow2 =
                    new io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar(host.hostContext());
            styleRow2.setGapsDp(8, 6);
            styleRow2.setPadding(0, dp(4), 0, dp(4));
            MaterialButton copyBtn = UiButtons.create(
                    host.hostContext(), host.hostContext().getString(R.string.copy_style), R.drawable.ic_copy, UiButtons.Variant.OUTLINED);
            UiButtons.configureCompactPill(copyBtn);
            copyBtn.setOnClickListener(x -> {
                ApkOverlayTools.styleClipboard = ApkOverlayToolsConversion.copyAdvWidget(w);
                feedback(host.hostContext().getString(R.string.style_copied_format, w.kind));
                showAdvProps[0].run();
            });
            styleRow2.addView(copyBtn);
            MaterialButton pasteBtn = UiButtons.create(
                    host.hostContext(), host.hostContext().getString(R.string.paste_style), UiButtons.Variant.TONAL);
            UiButtons.configureCompactPill(pasteBtn);
            boolean canPaste = ApkOverlayTools.styleClipboard != null && w.kind.equals(ApkOverlayTools.styleClipboard.kind);
            pasteBtn.setEnabled(canPaste);
            pasteBtn.setAlpha(canPaste ? 1f : 0.5f);
            pasteBtn.setOnClickListener(x -> {
                if (ApkOverlayTools.styleClipboard == null || !w.kind.equals(ApkOverlayTools.styleClipboard.kind)) return;
                ApkOverlayToolsConversion.pasteStyle(w, ApkOverlayTools.styleClipboard);
                renderAdv[0].run();
                showAdvProps[0].run();
                feedback(host.hostContext().getString(R.string.style_pasted));
            });
            styleRow2.addView(pasteBtn);
            advProps.addView(styleRow2, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            MaterialButton delBtn = UiButtons.create(
                    host.hostContext(), host.hostContext().getString(R.string.delete_widget), R.drawable.baseline_delete_24, UiButtons.Variant.OUTLINED);
            UiButtons.configureCompactPill(delBtn);
            UiButtons.applyErrorStyle(delBtn, true);
            delBtn.setOnClickListener(x -> {
                advWidgets.remove(w);
                advSelected[0] = null;
                renderAdv[0].run();
                showAdvProps[0].run();
            });
            LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            delLp.topMargin = dp(4);
            advProps.addView(delBtn, delLp);
            if (w.kind.equals("image")) {
                ImageView thumb = new ImageView(host.hostContext());
                thumb.setAdjustViewBounds(true);
                if (w.imageB64 != null && !w.imageB64.isEmpty()) {
                    try {
                        byte[] bytes = Base64.decode(w.imageB64, Base64.DEFAULT);
                        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                        if (bitmap != null) thumb.setImageBitmap(bitmap);
                    } catch (Exception ignored) {
                    }
                }
                advProps.addView(thumb, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(160)));
                MaterialButton pickBtn = UiButtons.create(
                        host.hostContext(), host.hostContext().getString(R.string.choose_image), UiButtons.Variant.TONAL);
                pickBtn.setOnClickListener(x -> pickImage((bmp, b64) -> {
                    w.imageB64 = b64;
                    renderAdv[0].run();
                    showAdvProps[0].run();
                }));
                advProps.addView(pickBtn, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return;
            }
            TextInputLayout textInputBox = MpFields.outlinedText(host.hostContext(), w.kind.equals("button")
                    ? host.hostContext().getString(R.string.button_text) : host.hostContext().getString(R.string.text_html_allowed), null, false);
            EditText textInput = textInputBox.getEditText();
            textInput.setText(w.text == null ? "" : w.text);
            advProps.addView(textInputBox);
            textInput.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                }

                public void onTextChanged(CharSequence s, int a, int b, int c) {
                    w.text = s.toString();
                    renderAdv[0].run();
                }

                public void afterTextChanged(Editable s) {
                }
            });
            TextInputLayout sizeInputBox = MpFields.outlinedText(host.hostContext(), "Text size sp", null, false);
            EditText sizeInput = sizeInputBox.getEditText();
            sizeInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            sizeInput.setText(String.valueOf(w.textSizeSp));
            advProps.addView(sizeInputBox);
            sizeInput.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                }

                public void onTextChanged(CharSequence s, int a, int b, int c) {
                    try {
                        w.textSizeSp = Float.parseFloat(s.toString());
                        renderAdv[0].run();
                    } catch (Exception ignored) {
                    }
                }

                public void afterTextChanged(Editable s) {
                }
            });
            LinearLayout fmtRow = new LinearLayout(host.hostContext());
            fmtRow.setOrientation(LinearLayout.HORIZONTAL);
            advProps.addView(fmtRow);
            addFormatRow(fmtRow, textInput);
            attachFormatMenu(textInput);
            LinearLayout colorRow = new LinearLayout(host.hostContext());
            colorRow.setOrientation(LinearLayout.HORIZONTAL);
            MaterialButton fontBtn = UiButtons.create(host.hostContext(), widgetFontLabel(w), UiButtons.Variant.OUTLINED);
            UiButtons.configureCompactPill(fontBtn);
            fontBtn.setOnClickListener(x -> showFontPicker(w, fontBtn));
            colorRow.addView(fontBtn, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            advProps.addView(colorRow);
            io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar styleRow =
                    new io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar(host.hostContext());
            styleRow.setGapsDp(6, 6);
            styleRow.setPadding(0, dp(4), 0, dp(4));
            MaterialButton boldBtn = UiButtons.create(host.hostContext(), "B", UiButtons.Variant.TONAL);
            UiButtons.configureCompactPill(boldBtn);
            final boolean[] isBold = {(w.fontStyle & 1) != 0};
            final boolean[] isItalic = {(w.fontStyle & 2) != 0};
            boldBtn.setAlpha(isBold[0] ? 1f : 0.55f);
            MaterialButton italicBtn = UiButtons.create(host.hostContext(), "I", UiButtons.Variant.TONAL);
            UiButtons.configureCompactPill(italicBtn);
            italicBtn.setAlpha(isItalic[0] ? 1f : 0.55f);
            boldBtn.setOnClickListener(x -> {
                isBold[0] = !isBold[0];
                w.fontStyle = (isBold[0] ? 1 : 0) | (isItalic[0] ? 2 : 0);
                boldBtn.setAlpha(isBold[0] ? 1f : 0.55f);
                renderAdv[0].run();
            });
            italicBtn.setOnClickListener(x -> {
                isItalic[0] = !isItalic[0];
                w.fontStyle = (isBold[0] ? 1 : 0) | (isItalic[0] ? 2 : 0);
                italicBtn.setAlpha(isItalic[0] ? 1f : 0.55f);
                renderAdv[0].run();
            });
            styleRow.addView(boldBtn);
            styleRow.addView(italicBtn);
            MaterialButton inheritBtn = UiButtons.create(
                    host.hostContext(), host.hostContext().getString(R.string.dialog_font), UiButtons.Variant.OUTLINED);
            UiButtons.configureCompactPill(inheritBtn);
            inheritBtn.setOnClickListener(x -> {
                w.font = "";
                w.fontPath = "";
                fontBtn.setText(widgetFontLabel(w));
                renderAdv[0].run();
                feedback(host.hostContext().getString(R.string.overlay_using_dialog_font));
            });
            styleRow.addView(inheritBtn);
            advProps.addView(styleRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (w.kind.equals("button")) {
                io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar btnBgRow =
                        new io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar(host.hostContext());
                btnBgRow.setGapsDp(8, 6);
                btnBgRow.setPadding(0, dp(2), 0, dp(4));
                MaterialButton bgBtn = UiButtons.create(
                        host.hostContext(),
                        w.btnBg == 0 ? host.hostContext().getString(R.string.bg_color_label) : host.hostContext().getString(R.string.bg_format, shortHex(w.btnBg)),
                        UiButtons.Variant.OUTLINED);
                UiButtons.configureCompactPill(bgBtn);
                bgBtn.setOnClickListener(x -> showColorWheel(w.btnBg == 0 ? -7829368 : w.btnBg, (argb, hex) -> {
                    w.btnBg = argb;
                    bgBtn.setText(host.hostContext().getString(R.string.bg_format, hex));
                    renderAdv[0].run();
                }));
                bgBtn.setOnLongClickListener(x -> {
                    w.btnBg = 0;
                    bgBtn.setText(host.hostContext().getString(R.string.bg_color_label));
                    renderAdv[0].run();
                    return true;
                });
                btnBgRow.addView(bgBtn);
                MaterialButton gradBtn = UiButtons.create(
                        host.hostContext(),
                        w.btnBg2 == 0 ? host.hostContext().getString(R.string.gradient_label) : host.hostContext().getString(R.string.grad_format, shortHex(w.btnBg2)),
                        UiButtons.Variant.OUTLINED);
                UiButtons.configureCompactPill(gradBtn);
                gradBtn.setOnClickListener(x -> showColorWheel(w.btnBg2 == 0 ? -16776961 : w.btnBg2, (argb, hex) -> {
                    w.btnBg2 = argb;
                    gradBtn.setText(host.hostContext().getString(R.string.grad_format, hex));
                    renderAdv[0].run();
                }));
                gradBtn.setOnLongClickListener(x -> {
                    w.btnBg2 = 0;
                    gradBtn.setText(host.hostContext().getString(R.string.gradient_label));
                    renderAdv[0].run();
                    feedback(host.hostContext().getString(R.string.overlay_gradient_cleared));
                    return true;
                });
                btnBgRow.addView(gradBtn);
                advProps.addView(btnBgRow, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                LinearLayout btnShapeRow = new LinearLayout(host.hostContext());
                btnShapeRow.setOrientation(LinearLayout.HORIZONTAL);
                TextInputLayout cornerInputBox = MpFields.outlinedText(host.hostContext(), "Corner dp", null, false);
                EditText cornerInput = cornerInputBox.getEditText();
                cornerInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                cornerInput.setText(w.btnCornerRadiusDp > 0 ? String.valueOf(w.btnCornerRadiusDp) : "");
                btnShapeRow.addView(cornerInputBox,
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                cornerInput.addTextChangedListener(new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                    }

                    public void onTextChanged(CharSequence s, int a, int b, int c) {
                        try {
                            w.btnCornerRadiusDp = s.length() == 0 ? 0 : Float.parseFloat(s.toString());
                            renderAdv[0].run();
                        } catch (Exception ignored) {
                        }
                    }

                    public void afterTextChanged(Editable s) {
                    }
                });
                TextInputLayout padInputBox = MpFields.outlinedText(host.hostContext(), "Padding dp", null, false);
                EditText padInput = padInputBox.getEditText();
                padInput.setInputType(InputType.TYPE_CLASS_NUMBER);
                padInput.setText(w.btnPaddingDp > 0 ? String.valueOf(w.btnPaddingDp) : "");
                btnShapeRow.addView(padInputBox,
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                padInput.addTextChangedListener(new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                    }

                    public void onTextChanged(CharSequence s, int a, int b, int c) {
                        try {
                            w.btnPaddingDp = s.length() == 0 ? 0 : Integer.parseInt(s.toString());
                            renderAdv[0].run();
                        } catch (Exception ignored) {
                        }
                    }

                    public void afterTextChanged(Editable s) {
                    }
                });
                advProps.addView(btnShapeRow);
                LinearLayout btnBorderRow = new LinearLayout(host.hostContext());
                btnBorderRow.setOrientation(LinearLayout.HORIZONTAL);
                TextInputLayout borderInputBox = MpFields.outlinedText(host.hostContext(), "Border dp", null, false);
                EditText borderInput = borderInputBox.getEditText();
                borderInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                borderInput.setText(w.btnBorderWidthDp > 0 ? String.valueOf(w.btnBorderWidthDp) : "");
                btnBorderRow.addView(borderInputBox,
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                borderInput.addTextChangedListener(new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                    }

                    public void onTextChanged(CharSequence s, int a, int b, int c) {
                        try {
                            w.btnBorderWidthDp = s.length() == 0 ? 0 : Float.parseFloat(s.toString());
                            renderAdv[0].run();
                        } catch (Exception ignored) {
                        }
                    }

                    public void afterTextChanged(Editable s) {
                    }
                });
                MaterialButton borderBtn = UiButtons.create(
                        host.hostContext(),
                        w.btnBorderColor == -1 ? host.hostContext().getString(R.string.border_color) : host.hostContext().getString(R.string.border_format, shortHex(w.btnBorderColor)),
                        UiButtons.Variant.OUTLINED);
                UiButtons.configureCompactPill(borderBtn);
                borderBtn.setOnClickListener(x -> showColorWheel(
                        w.btnBorderColor == -1 ? -1 : w.btnBorderColor, (argb, hex) -> {
                            w.btnBorderColor = argb;
                            borderBtn.setText(host.hostContext().getString(R.string.border_format, hex));
                            renderAdv[0].run();
                        }));
                borderBtn.setOnLongClickListener(x -> {
                    w.btnBorderColor = -1;
                    borderBtn.setText(host.hostContext().getString(R.string.border_color));
                    renderAdv[0].run();
                    return true;
                });
                btnBorderRow.addView(borderBtn, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                advProps.addView(btnBorderRow);
                MaterialSwitch animBtnSwitch = new MaterialSwitch(host.hostContext());
                animBtnSwitch.setText(host.hostContext().getString(R.string.animated_border));
                animBtnSwitch.setChecked(w.btnAnim);
                advProps.addView(animBtnSwitch);
                LinearLayout animBtnBox = new LinearLayout(host.hostContext());
                animBtnBox.setOrientation(LinearLayout.VERTICAL);
                advProps.addView(animBtnBox);
                final Runnable[] renderBtnAnim = new Runnable[1];
                renderBtnAnim[0] = () -> {
                    animBtnBox.removeAllViews();
                    if (!w.btnAnim) return;
                    if (w.btnAnimColors == null) w.btnAnimColors = new ArrayList<>();
                    if (w.btnAnimColors.size() < 2) {
                        while (w.btnAnimColors.size() < 2) {
                            w.btnAnimColors.add(w.btnAnimColors.isEmpty() ? -16776961 : -65536);
                        }
                    }
                    LinearLayout chipRow = new LinearLayout(host.hostContext());
                    chipRow.setOrientation(LinearLayout.HORIZONTAL);
                    animBtnBox.addView(chipRow);
                    for (int i = 0; i < w.btnAnimColors.size(); i++) {
                        final int idx = i;
                        int color = w.btnAnimColors.get(idx);
                        MaterialButton chip = UiButtons.create(host.hostContext(), "", UiButtons.Variant.PRIMARY);
                        chip.setCornerRadius(dp(24));
                        try {
                            chip.setBackgroundTintList(ColorStateList.valueOf(color));
                        } catch (Exception ignored) {
                        }
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(48), dp(48));
                        int m = dp(4);
                        lp.setMargins(m, 0, m, 0);
                        chip.setLayoutParams(lp);
                        chip.setOnClickListener(x -> showColorWheel(color, (argb, hex) -> {
                            w.btnAnimColors.set(idx, argb);
                            renderBtnAnim[0].run();
                            renderAdv[0].run();
                        }));
                        chip.setOnLongClickListener(x -> {
                            if (w.btnAnimColors.size() > 2) {
                                w.btnAnimColors.remove(idx);
                                renderBtnAnim[0].run();
                                renderAdv[0].run();
                            } else {
                                feedback(host.hostContext().getString(R.string.overlay_need_two_colors));
                            }
                            return true;
                        });
                        chipRow.addView(chip);
                    }
                    MaterialButton add = UiButtons.create(host.hostContext(), "", UiButtons.Variant.PRIMARY);
                    add.setBackgroundResource(R.drawable.add_24px);
                    LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(48), dp(48));
                    int am = dp(4);
                    alp.setMargins(am, 0, am, 0);
                    add.setLayoutParams(alp);
                    add.setOnClickListener(x -> showColorWheel(-65536, (argb, hex) -> {
                        w.btnAnimColors.add(argb);
                        renderBtnAnim[0].run();
                        renderAdv[0].run();
                    }));
                    chipRow.addView(add);
                    TextInputLayout speedInputBox = MpFields.outlinedText(host.hostContext(), "Animation speed ms", null, false);
                    EditText speedInput = speedInputBox.getEditText();
                    speedInput.setInputType(InputType.TYPE_CLASS_NUMBER);
                    if (w.btnAnimSpeedMs > 0) speedInput.setText(String.valueOf(w.btnAnimSpeedMs));
                    speedInput.addTextChangedListener(new TextWatcher() {
                        public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                        }

                        public void onTextChanged(CharSequence s, int a, int b, int c) {
                            try {
                                w.btnAnimSpeedMs = s.length() == 0 ? 0 : Integer.parseInt(s.toString());
                            } catch (Exception ignored) {
                            }
                        }

                        public void afterTextChanged(Editable s) {
                        }
                    });
                    animBtnBox.addView(speedInputBox);
                    MaterialSwitch rainbowBtnSwitch = new MaterialSwitch(host.hostContext());
                    rainbowBtnSwitch.setText(host.hostContext().getString(R.string.rainbow_rgb_mode));
                    rainbowBtnSwitch.setChecked(w.btnAnimRainbow);
                    rainbowBtnSwitch.setOnCheckedChangeListener((b, c) -> w.btnAnimRainbow = c);
                    animBtnBox.addView(rainbowBtnSwitch);
                };
                animBtnSwitch.setOnCheckedChangeListener((b, c) -> {
                    w.btnAnim = c;
                    if (c && (w.btnAnimColors == null || w.btnAnimColors.isEmpty())) {
                        w.btnAnimColors = new ArrayList<>(Arrays.asList(-16776961, -65536));
                    }
                    renderBtnAnim[0].run();
                    renderAdv[0].run();
                });
                renderBtnAnim[0].run();
                String dismiss = host.rss().getString(R.string.dismiss);
                String openUrl = host.rss().getString(R.string.open_url);
                Runnable[] syncUrlBox = new Runnable[1];
                TextInputLayout actionBox = MpFields.exposedSelect(host.hostContext(), host.rss().getString(R.string.tap_action),
                        new CharSequence[]{dismiss, openUrl},
                        w.btnAction == null || dismiss.equals(w.btnAction) ? 0 : 1,
                        pos -> { w.btnAction = pos == 1 ? openUrl : dismiss; syncUrlBox[0].run(); });
                MaterialAutoCompleteTextView actionTv = (MaterialAutoCompleteTextView) actionBox.getEditText();
                advProps.addView(actionBox);
                TextInputLayout urlBox = MpFields.outlinedText(host.hostContext(),
                        host.rss().getString(R.string.url_for_open_url), null, false);
                EditText urlInput = urlBox.getEditText();
                urlInput.setText(w.url == null ? "" : w.url);
                advProps.addView(urlBox);
                syncUrlBox[0] = () -> urlBox.setVisibility(
                        actionTv.getText() != null && actionTv.getText().toString().equals(openUrl)
                                ? View.VISIBLE : View.GONE);
                syncUrlBox[0].run();
                urlInput.addTextChangedListener(new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                    }

                    public void onTextChanged(CharSequence s, int a, int b, int c) {
                        w.url = s.toString();
                    }

                    public void afterTextChanged(Editable s) {
                    }
                });
            }
        };
        renderAdv[0] = () -> {
            advCanvas.removeAllViews();
            boolean richText = form.dlgHtml != null && form.dlgHtml.isChecked();
            for (OverlayOptions.AdvWidget w : new ArrayList<>(advWidgets)) {
                View vw;
                if (w.kind.equals("image")) {
                    ImageView iv = new ImageView(host.hostContext());
                    iv.setAdjustViewBounds(true);
                    if (w.imageB64 != null && !w.imageB64.isEmpty()) {
                        try {
                            byte[] bytes = Base64.decode(w.imageB64, Base64.DEFAULT);
                            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                            if (bitmap != null) iv.setImageBitmap(bitmap);
                        } catch (Exception ignored) {
                        }
                    } else {
                        iv.setBackgroundColor(imagePlaceholderColor(host.hostContext()));
                    }
                    vw = iv;
                } else if (w.kind.equals("button")) {
                    MaterialButton btn = UiButtons.create(host.hostContext(), displayText(w.text == null || w.text.isEmpty() ? host.rss().getString(R.string.button) : w.text, richText), UiButtons.Variant.PRIMARY);
                    btn.setTextSize(w.textSizeSp > 0 ? w.textSizeSp : 14f);
                    if (w.textColor != 0) btn.setTextColor(w.textColor);
                    applyWidgetTypeface(btn, w, form);
                    btn.setBackground(buildButtonDrawable(w));
                    vw = btn;
                } else {
                    TextView tv = new TextView(host.hostContext());
                    tv.setText(displayText(w.text == null || w.text.isEmpty() ? "Text" : w.text, richText));
                    tv.setTextSize(w.textSizeSp > 0 ? w.textSizeSp : 16f);
                    if (w.textColor != 0) tv.setTextColor(w.textColor);
                    applyWidgetTypeface(tv, w, form);
                    vw = tv;
                }
                if (w == advSelected[0]) vw.setAlpha(0.65f);
                vw.setTag(w);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.leftMargin = (int) (w.leftDp * advDensity);
                lp.topMargin = (int) (w.topDp * advDensity);
                vw.setLayoutParams(lp);
                vw.setOnTouchListener(new View.OnTouchListener() {
                    float lastX;
                    float lastY;
                    boolean moved;
                    boolean dragging;
                    int snapLockX = Integer.MIN_VALUE;
                    int snapLockY = Integer.MIN_VALUE;

                    public boolean onTouch(View v, MotionEvent event) {
                        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) v.getLayoutParams();
                        switch (event.getActionMasked()) {
                            case MotionEvent.ACTION_DOWN:
                                lastX = event.getRawX();
                                lastY = event.getRawY();
                                moved = false;
                                dragging = true;
                                snapLockX = Integer.MIN_VALUE;
                                snapLockY = Integer.MIN_VALUE;
                                if (v.getParent() != null) {
                                    v.getParent().requestDisallowInterceptTouchEvent(true);
                                }
                                return true;
                            case MotionEvent.ACTION_MOVE: {
                                if (!dragging) return false;
                                float dx = event.getRawX() - lastX;
                                float dy = event.getRawY() - lastY;
                                if (!moved && Math.hypot(dx, dy) < 6) return true;
                                moved = true;
                                int rawL = Math.max(0, (int) (p.leftMargin + dx));
                                int rawT = Math.max(0, (int) (p.topMargin + dy));
                                int nl = rawL;
                                int nt = rawT;
                                if (form.advSnapSwitch != null && form.advSnapSwitch.isChecked()) {
                                    int threshPx = (int) (8 * advDensity + 0.5f);
                                    int slackPx = (int) (4 * advDensity + 0.5f);
                                    int[] cand = snapWidget(w, v, rawL, rawT, advCanvas, advDensity);
                                    if (snapLockX != Integer.MIN_VALUE
                                            && Math.abs(rawL - snapLockX) <= threshPx + slackPx) {
                                        nl = snapLockX;
                                    } else {
                                        nl = cand[0];
                                        snapLockX = (cand[0] != rawL) ? cand[0] : Integer.MIN_VALUE;
                                    }
                                    if (snapLockY != Integer.MIN_VALUE
                                            && Math.abs(rawT - snapLockY) <= threshPx + slackPx) {
                                        nt = snapLockY;
                                    } else {
                                        nt = cand[1];
                                        snapLockY = (cand[1] != rawT) ? cand[1] : Integer.MIN_VALUE;
                                    }
                                } else {
                                    snapLockX = Integer.MIN_VALUE;
                                    snapLockY = Integer.MIN_VALUE;
                                }
                                p.leftMargin = nl;
                                p.topMargin = nt;
                                v.setLayoutParams(p);
                                w.leftDp = Math.round(nl / advDensity);
                                w.topDp = Math.round(nt / advDensity);
                                lastX = event.getRawX();
                                lastY = event.getRawY();
                                return true;
                            }
                            case MotionEvent.ACTION_UP:
                                dragging = false;
                                snapLockX = Integer.MIN_VALUE;
                                snapLockY = Integer.MIN_VALUE;
                                if (v.getParent() != null) {
                                    v.getParent().requestDisallowInterceptTouchEvent(false);
                                }
                                if (!moved) {
                                    advSelected[0] = w;
                                    renderAdv[0].run();
                                    showAdvProps[0].run();
                                }
                                return true;
                            case MotionEvent.ACTION_CANCEL:
                                dragging = false;
                                snapLockX = Integer.MIN_VALUE;
                                snapLockY = Integer.MIN_VALUE;
                                if (v.getParent() != null) {
                                    v.getParent().requestDisallowInterceptTouchEvent(false);
                                }
                                return true;
                        }
                        return false;
                    }
                });
                advCanvas.addView(vw);
            }
        };
    }

    private int dp(int dp) {
        return shell.dp(dp);
    }

    private void feedback(CharSequence message) {
        shell.feedback(message);
    }

    private void feedback(int resId) {
        shell.feedback(resId);
    }

    private void pickImage(ApkOverlayTools.ImagePicked cb) {
        shell.pickImage(cb);
    }

    private void showColorWheel(int initialArgb, ApkOverlayFormatOps.ColorPicked onApply) {
        shell.showColorWheel(initialArgb, onApply);
    }

    private void showFontPicker(OverlayOptions.AdvWidget w, MaterialButton fontBtn) {
        shell.showFontPicker(w, fontBtn);
    }

    private void addFormatRow(LinearLayout row, EditText target) {
        shell.addFormatRow(row, target);
    }

    private void attachFormatMenu(EditText target) {
        shell.attachFormatMenu(target);
    }

    private String widgetFontLabel(OverlayOptions.AdvWidget w) {
        return shell.widgetFontLabel(w);
    }

    private GradientDrawable buildButtonDrawable(OverlayOptions.AdvWidget w) {
        return shell.buildButtonDrawable(w);
    }

    private static String shortHex(int color) {
        return ApkOverlayTools.shortHex(color);
    }

    private static CharSequence displayText(String raw, boolean richText) {
        return ApkOverlayTools.displayText(raw, richText);
    }

    private static int imagePlaceholderColor(android.content.Context context) {
        return ApkOverlayTools.imagePlaceholderColor(context);
    }

    private static void applyWidgetTypeface(TextView tv, OverlayOptions.AdvWidget w, OverlayForm f) {
        ApkOverlayTools.applyWidgetTypeface(tv, w, f);
    }

    private static int[] snapWidget(OverlayOptions.AdvWidget self, View dragged,
            int lPx, int tPx, FrameLayout canvas, float density) {
        return ApkOverlayTools.snapWidget(self, dragged, lPx, tPx, canvas, density);
    }

    Runnable renderAdvRunnable() {
        return renderAdv[0];
    }

    Runnable showAdvPropsRunnable() {
        return showAdvProps[0];
    }

    List<OverlayOptions.AdvWidget> widgets() {
        return advWidgets;
    }

    OverlayOptions.AdvWidget[] selected() {
        return advSelected;
    }
}
