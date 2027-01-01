package io.github.abdurazaaqmohammed.ui.apk;

import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;

/** Text/size/format row builders extracted from ApkOverlayAdvEditor initLambdas (W-13 pass 3). */
final class ApkOverlayAdvRows {

    private ApkOverlayAdvRows() {
    }

    static void buildTextRows(ApkOverlayAdvEditor editor, OverlayOptions.AdvWidget w,
            LinearLayout advProps, Runnable[] renderAdv) {
            TextInputLayout textInputBox = MpFields.outlinedText(editor.host.hostContext(), w.kind.equals("button")
                    ? editor.host.hostContext().getString(R.string.button_text) : editor.host.hostContext().getString(R.string.text_html_allowed), null, false);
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
            TextInputLayout sizeInputBox = MpFields.outlinedText(editor.host.hostContext(), "Text size sp", null, false);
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
            LinearLayout fmtRow = new LinearLayout(editor.host.hostContext());
            fmtRow.setOrientation(LinearLayout.HORIZONTAL);
            advProps.addView(fmtRow);
            editor.shell.addFormatRow(fmtRow, textInput);
            editor.shell.attachFormatMenu(textInput);
        }
    }
