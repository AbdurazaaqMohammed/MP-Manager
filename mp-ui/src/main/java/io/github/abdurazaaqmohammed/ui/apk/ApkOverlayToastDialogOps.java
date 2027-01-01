package io.github.abdurazaaqmohammed.ui.apk;

import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.text.HtmlCompat;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsApkTools;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.feature.apk.ApkOverlayToolsConversion;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;

/** Toast/dialog editor screen extracted from ApkOverlayTools (W-13 pass 3). */
final class ApkOverlayToastDialogOps {

    private final ApkOverlayTools shell;
    private final ApkOverlayTools.Host host;

    ApkOverlayToastDialogOps(ApkOverlayTools shell) {
        this.shell = shell;
        this.host = shell.host;
    }

    void showToastMessageDialog(File file, List<String> selectedActivities) {
        UiStorePort.Store settings = UiPortsPrefs.uiStore().open(host.hostContext().getPackageName() + "_preferences");
        final boolean[] sign = new boolean[1];
        shell.overlayImageBase64 = null;
        View view = LayoutInflater.from(host.hostContext()).inflate(R.layout.dialog_overlay_editor, null);

        MaterialAutoCompleteTextView modeTv = view.findViewById(R.id.overlayModeTv);
        String toast = host.rss().getString(R.string.toast);
        String dialog = host.rss().getString(R.string.dialog);
        String adv = host.rss().getString(R.string.advanced);
        String[] modes = {toast, dialog, adv};
        modeTv.setAdapter(new ArrayAdapter<>(host.hostContext(), android.R.layout.simple_dropdown_item_1line, modes));
        modeTv.setText(modes[0], false);

        LinearLayout advancedSection = view.findViewById(R.id.overlayAdvancedSection);
        FrameLayout advCanvas = view.findViewById(R.id.overlayCanvas);
        LinearLayout advProps = view.findViewById(R.id.overlayPropsBox);
        final List<OverlayOptions.AdvWidget> advWidgets = new ArrayList<>();
        final OverlayOptions.AdvWidget[] advSelected = new OverlayOptions.AdvWidget[1];
        final float advDensity = host.hostContext().getResources().getDisplayMetrics().density;
        final OverlayForm form = shell.fillForm(view);
        ApkOverlayAdvEditor advEditor = new ApkOverlayAdvEditor(shell, view, advCanvas, advProps, advWidgets, advSelected, advDensity, form);

        view.findViewById(R.id.advAddText).setOnClickListener(v -> {
            OverlayOptions.AdvWidget w = new OverlayOptions.AdvWidget();
            w.kind = "text";
            w.text = host.rss().getString(R.string.text);
            w.textSizeSp = 16f;
            w.leftDp = 16;
            w.topDp = 16 * advEditor.advWidgets.size();
            advEditor.advWidgets.add(w);
            advEditor.advSelected[0] = w;
            advEditor.renderAdv[0].run();
            advEditor.showAdvProps[0].run();
        });
        view.findViewById(R.id.advAddImage).setOnClickListener(v -> {
            OverlayOptions.AdvWidget w = new OverlayOptions.AdvWidget();
            w.kind = "image";
            w.leftDp = 16;
            w.topDp = 16 * advEditor.advWidgets.size();
            advEditor.advWidgets.add(w);
            advEditor.advSelected[0] = w;
            advEditor.renderAdv[0].run();
            advEditor.showAdvProps[0].run();
            shell.pickImage((thumb, b64) -> {
                w.imageB64 = b64;
                advEditor.renderAdv[0].run();
                advEditor.showAdvProps[0].run();
            });
        });
        view.findViewById(R.id.advAddButton).setOnClickListener(v -> {
            OverlayOptions.AdvWidget w = new OverlayOptions.AdvWidget();
            w.kind = "button";
            w.text = "Button";
            w.textSizeSp = 14f;
            w.btnAction = "Dismiss";
            w.leftDp = 16;
            w.topDp = 16 * advEditor.advWidgets.size();
            advEditor.advWidgets.add(w);
            advEditor.advSelected[0] = w;
            advEditor.renderAdv[0].run();
            advEditor.showAdvProps[0].run();
        });
        advEditor.showAdvProps[0].run();

        LinearLayout toastSection = view.findViewById(R.id.overlayToastSection);
        TextInputEditText messageInput = view.findViewById(R.id.overlayToastMessage);
        MaterialAutoCompleteTextView durationTv = view.findViewById(R.id.overlayToastDuration);
        durationTv.setAdapter(new ArrayAdapter<>(host.hostContext(), android.R.layout.simple_dropdown_item_1line,
                new String[]{host.rss().getString(R.string.longs), host.rss().getString(R.string.shorts)}));
        MaterialAutoCompleteTextView gravityTv = view.findViewById(R.id.overlayToastGravity);
        gravityTv.setAdapter(new ArrayAdapter<>(host.hostContext(), android.R.layout.simple_dropdown_item_1line,
                new String[]{host.rss().getString(R.string.def), host.rss().getString(R.string.bottom), host.rss().getString(R.string.center), host.rss().getString(R.string.top)}));
        TextInputEditText xInput = view.findViewById(R.id.overlayToastX);
        TextInputEditText yInput = view.findViewById(R.id.overlayToastY);
        MaterialSwitch toastHtmlSwitch = view.findViewById(R.id.overlayToastHtml);
        MaterialSwitch toastB64Switch = view.findViewById(R.id.overlayToastB64);
        TextView toastPreview = view.findViewById(R.id.overlayToastPreview);
        shell.addFormatRow(view.findViewById(R.id.toastFormatRow), messageInput);

        LinearLayout dialogSection = view.findViewById(R.id.overlayDialogSection);
        final LinearLayout dialogSection2 = view.findViewById(R.id.overlayDialogSection2);
        final LinearLayout styleSection = view.findViewById(R.id.overlayStyleSection);
        TextInputEditText dlgTitleInput = view.findViewById(R.id.overlayDlgTitle);
        TextInputEditText dlgMsgInput = view.findViewById(R.id.overlayDlgMessage);
        TextInputEditText dlgPosInput = view.findViewById(R.id.overlayDlgPos);
        MaterialAutoCompleteTextView dlgPosAction = view.findViewById(R.id.overlayDlgPosAction);
        TextInputEditText dlgPosUrl = view.findViewById(R.id.overlayDlgPosUrl);
        TextInputEditText dlgNegInput = view.findViewById(R.id.overlayDlgNeg);
        MaterialAutoCompleteTextView dlgNegAction = view.findViewById(R.id.overlayDlgNegAction);
        TextInputEditText dlgNegUrl = view.findViewById(R.id.overlayDlgNegUrl);
        TextInputEditText dlgNeuInput = view.findViewById(R.id.overlayDlgNeu);
        MaterialAutoCompleteTextView dlgNeuAction = view.findViewById(R.id.overlayDlgNeuAction);
        TextInputEditText dlgNeuUrl = view.findViewById(R.id.overlayDlgNeuUrl);
        MaterialSwitch cancelSwitch = view.findViewById(R.id.overlayDlgCancelable);
        MaterialSwitch dlgHtmlSwitch = view.findViewById(R.id.overlayDlgHtml);
        MaterialSwitch dlgB64Switch = view.findViewById(R.id.overlayDlgB64);
        TextView dlgPreviewTitle = view.findViewById(R.id.overlayDlgPreviewTitle);
        TextView dlgPreviewMsg = view.findViewById(R.id.overlayDlgPreviewMsg);
        String[] buttonActions = {host.rss().getString(R.string.dismiss), host.rss().getString(R.string.open_url)};
        ArrayAdapter<String> actionAdapter = new ArrayAdapter<>(host.hostContext(),
                android.R.layout.simple_dropdown_item_1line, buttonActions);
        dlgPosAction.setAdapter(actionAdapter);
        dlgNegAction.setAdapter(actionAdapter);
        dlgNeuAction.setAdapter(actionAdapter);
        shell.addFormatRow(view.findViewById(R.id.dlgFormatRow), dlgMsgInput);
        shell.attachFormatMenu(messageInput);
        shell.attachFormatMenu(dlgMsgInput);
        shell.attachFormatMenu(dlgTitleInput);

        Runnable updatePreview = () -> {
            try {
                if (toastSection.getVisibility() == View.VISIBLE) {
                    String text = messageInput.getText() == null ? "" : messageInput.getText().toString();
                    if (toastHtmlSwitch.isChecked()) {
                        toastPreview.setText(HtmlCompat.fromHtml(text,
                                HtmlCompat.FROM_HTML_MODE_LEGACY));
                    } else {
                        toastPreview.setText(text);
                    }
                } else {
                    String title = dlgTitleInput.getText() == null ? "" : dlgTitleInput.getText().toString();
                    String msg = dlgMsgInput.getText() == null ? "" : dlgMsgInput.getText().toString();
                    if (dlgHtmlSwitch.isChecked()) {
                        dlgPreviewTitle.setText(HtmlCompat.fromHtml(title,
                                HtmlCompat.FROM_HTML_MODE_LEGACY));
                        dlgPreviewMsg.setText(HtmlCompat.fromHtml(msg,
                                HtmlCompat.FROM_HTML_MODE_LEGACY));
                    } else {
                        dlgPreviewTitle.setText(title);
                        dlgPreviewMsg.setText(msg);
                    }
                    Typeface dlgTf = ApkOverlayTools.loadTypeface(form.dlgFont, form.dlgFontPath);
                    try {
                        if (dlgTf != null) {
                            dlgPreviewTitle.setTypeface(dlgTf, Typeface.BOLD);
                            dlgPreviewMsg.setTypeface(dlgTf);
                        } else {
                            AppFont.bold(dlgPreviewTitle);
                            dlgPreviewMsg.setTypeface(null);
                        }
                    } catch (Exception ignored) {
                    }
                    shell.updateStylePreview(form);
                    shell.updatePreviewImage(form);
                    if (form.countdownSwitch.isChecked()) {
                        int sec = 3;
                        try {
                            String secStr = form.countdownSecInput.getText() == null ? "" : form.countdownSecInput.getText().toString().trim();
                            if (!secStr.isEmpty()) {
                                sec = Math.max(1, Math.min(60, Integer.parseInt(secStr)));
                            }
                        } catch (Exception ignored) {
                        }
                        form.previewCountdownRow.setVisibility(View.VISIBLE);
                        form.previewCountdownText.setText(sec + "s");
                    } else {
                        form.previewCountdownRow.setVisibility(View.GONE);
                    }
                }
            } catch (Exception ignored) {
            }
        };
        TextWatcher previewWatcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
                updatePreview.run();
            }

            public void afterTextChanged(Editable s) {
            }
        };
        messageInput.addTextChangedListener(previewWatcher);
        dlgTitleInput.addTextChangedListener(previewWatcher);
        dlgMsgInput.addTextChangedListener(previewWatcher);
        toastHtmlSwitch.setOnCheckedChangeListener((b, c) -> updatePreview.run());
        form.countdownSecInput.addTextChangedListener(previewWatcher);
        form.countdownSwitch.setOnCheckedChangeListener((b, c) -> {
            form.countdownBox.setVisibility(c ? View.VISIBLE : View.GONE);
            if (c && cancelSwitch.isChecked()) {
                cancelSwitch.setChecked(false);
            }
            updatePreview.run();
        });
        dlgHtmlSwitch.setOnCheckedChangeListener((b, c) -> {
            updatePreview.run();
            advEditor.renderAdv[0].run();
        });
        MaterialAutoCompleteTextView profileTv = view.findViewById(R.id.overlayProfileTv);
        shell.refreshProfiles(form, true);
        Runnable syncModeSections = () -> {
            String mode = modeTv.getText() == null ? toast : modeTv.getText().toString();
            boolean isToast = !dialog.equals(mode) && !adv.equals(mode);
            boolean isAdvanced = adv.equals(mode);
            boolean isDialog = dialog.equals(mode);
            toastSection.setVisibility(isToast ? View.VISIBLE : View.GONE);
            dialogSection.setVisibility(isDialog ? View.VISIBLE : View.GONE);
            if (dialogSection2 != null) dialogSection2.setVisibility(isDialog ? View.VISIBLE : View.GONE);
            if (styleSection != null) styleSection.setVisibility(isToast ? View.GONE : View.VISIBLE);
            if (form.audioSection != null) form.audioSection.setVisibility(isAdvanced ? View.VISIBLE : View.GONE);
            if (isToast) shell.stopAudioPreview(form);
            advancedSection.setVisibility(isAdvanced ? View.VISIBLE : View.GONE);
            shell.syncAudioUi(form);
        };
        modeTv.setOnItemClickListener((p, v, pos, id) -> {
            profileTv.setText("", false);
            shell.refreshProfiles(form, pos == 0);
            syncModeSections.run();
            updatePreview.run();
        });
        syncModeSections.run();
        shell.setupStyleControls(view, form, updatePreview);
        shell.activeAdvRender = advEditor.renderAdv[0];
        shell.bindUrlVisibility(form);
        shell.refreshFontLabels(form);
        shell.refreshAdvFontLabels(form);
        if (form.dlgFontBtn != null) {
            form.dlgFontBtn.setOnClickListener(v -> shell.showFontPickerDialog((font, path) -> {
                form.dlgFont = font;
                form.dlgFontPath = path;
                shell.refreshFontLabels(form);
                updatePreview.run();
            }, form.dlgFont, form.dlgFontPath, form.dlgFontBtn));
        }
        if (form.advFontBtn != null) {
            form.advFontBtn.setOnClickListener(v -> shell.showFontPickerDialog((font, path) -> {
                form.advFont = font;
                form.advFontPath = path;
                shell.refreshAdvFontLabels(form);
                advEditor.renderAdv[0].run();
            }, form.advFont, form.advFontPath, form.advFontBtn));
        }
        if (form.advFontApplyAllBtn != null) {
            form.advFontApplyAllBtn.setOnClickListener(v -> {
                for (OverlayOptions.AdvWidget w : advEditor.advWidgets) {
                    if (w == null || w.kind.equals("image")) continue;
                    w.font = form.advFont == null ? "" : form.advFont;
                    w.fontPath = form.advFontPath == null ? "" : form.advFontPath;
                }
                advEditor.renderAdv[0].run();
                advEditor.showAdvProps[0].run();
                shell.feedback(R.string.dialog_font_applied_to_all_widgets);
            });
        }
        updatePreview.run();
        profileTv.setOnItemClickListener((p, v, pos, id) -> {
            String name = profileTv.getText() == null ? "" : profileTv.getText().toString();
            if (name.isEmpty()) return;
            if (toastSection.getVisibility() == View.VISIBLE) {
                OverlayOptions.ToastOptions opts =
                        ApkOverlayToolsConversion.toToastOptions(UiPortsApkTools.apkToolsOverlayProfiles().getToast(name));
                if (opts != null) {
                    shell.applyToast(form, opts);
                    updatePreview.run();
                }
            } else {
                OverlayOptions.DialogOptions opts =
                        ApkOverlayToolsConversion.toDialogOptions(UiPortsApkTools.apkToolsOverlayProfiles().getDialog(name));
                if (opts != null) {
                    if (advancedSection.getVisibility() == View.VISIBLE) {
                        shell.applyAdvanced(form, advEditor.advWidgets, advEditor.advSelected, opts);
                        advEditor.renderAdv[0].run();
                        advEditor.showAdvProps[0].run();
                    } else {
                        shell.applyDialog(form, opts);
                    }
                    updatePreview.run();
                }
            }
        });
        view.findViewById(R.id.overlayProfileSave).setOnClickListener(v -> {
            boolean isToast = toastSection.getVisibility() == View.VISIBLE;
            boolean isAdvanced = advancedSection.getVisibility() == View.VISIBLE;
            TextInputLayout nameInputBox = MpFields.outlinedText(host.hostContext(), host.rss().getString(R.string.profile_name), null, false);
            EditText nameInput = nameInputBox.getEditText();
            nameInput.setSingleLine(true);
            String current = profileTv.getText() == null ? "" : profileTv.getText().toString();
            nameInput.setText(current);
            DialogUtil.confirm(BaseDialog.pinnedButtonBarBuilder(host.hostContext())
                    .setTitle(R.string.save_profile)
                    .setView(nameInputBox)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        String profileName = nameInput.getText() == null ? ""
                                : nameInput.getText().toString().trim();
                        if (profileName.isEmpty()) {
                            shell.feedback(R.string.enter_a_name);
                            return;
                        }
                        if (isToast) {
                            OverlayOptions.ToastOptions opts = shell.collectToast(form);
                            if (opts == null) return;
                            UiPortsApkTools.apkToolsOverlayProfiles().putToast(profileName, ApkOverlayToolsConversion.toToastSpec(opts));
                        } else if (isAdvanced) {
                            OverlayOptions.DialogOptions opts = shell.collectAdvanced(form, advEditor.advWidgets);
                            if (opts == null) return;
                            UiPortsApkTools.apkToolsOverlayProfiles().putDialog(profileName, ApkOverlayToolsConversion.toDialogSpec(opts));
                        } else {
                            OverlayOptions.DialogOptions opts = shell.collectDialog(form);
                            if (opts == null) return;
                            UiPortsApkTools.apkToolsOverlayProfiles().putDialog(profileName, ApkOverlayToolsConversion.toDialogSpec(opts));
                        }
                        shell.refreshProfiles(form, isToast);
                        profileTv.setText(profileName, false);
                        shell.feedback(R.string.profile_saved);
                    }));
        });
        view.findViewById(R.id.overlayProfileDelete).setOnClickListener(v -> {
            String name = profileTv.getText() == null ? "" : profileTv.getText().toString();
            if (name.isEmpty()) return;
            boolean isToast = toastSection.getVisibility() == View.VISIBLE;
            if (isToast) UiPortsApkTools.apkToolsOverlayProfiles().removeToast(name);
            else UiPortsApkTools.apkToolsOverlayProfiles().removeDialog(name);
            profileTv.setText("", false);
            shell.refreshProfiles(form, isToast);
        });

        shell.overlayImageBase64 = null;
        shell.overlayVideoPath = null;
        shell.overlayAudioPath = null;
        shell.stopAudioPreview(form);
        shell.overlayImagePreviewView = view.findViewById(R.id.overlayDlgImagePreview);
        shell.overlayImagePreviewView.setVisibility(View.GONE);
        shell.overlayImagePreviewView.setImageBitmap(null);
        String alwaysShowLabel = host.rss().getString(R.string.always_show);
        String[] showModes = {
                alwaysShowLabel,
                host.rss().getString(R.string.show_once),
                host.rss().getString(R.string.don_t_show_again_button)
        };
        if (form.showModeTv != null) {
            form.showModeTv.setAdapter(new ArrayAdapter<>(host.hostContext(),
                    android.R.layout.simple_dropdown_item_1line, showModes));
            form.showModeTv.setText(alwaysShowLabel, false);
        }
        String mediaNoneLabel = host.rss().getString(R.string.media_none);
        String mediaPicLabel = host.rss().getString(R.string.media_picture);
        String mediaVidLabel = host.rss().getString(R.string.media_video);
        String mediaAudLabel = host.rss().getString(R.string.media_audio);
        String[] mediaModes = {mediaNoneLabel, mediaPicLabel, mediaVidLabel, mediaAudLabel};
        if (form.mediaTv != null) {
            form.mediaTv.setAdapter(new ArrayAdapter<>(host.hostContext(),
                    android.R.layout.simple_dropdown_item_1line, mediaModes));
            form.mediaTv.setText(mediaNoneLabel, false);
            form.mediaTv.setOnItemClickListener((p, v, pos, id) -> {
                if (pos == 0) {
                    shell.overlayImageBase64 = null;
                    shell.overlayVideoPath = null;
                    shell.overlayAudioPath = null;
                    shell.stopAudioPreview(form);
                } else if (pos == 1) {
                    shell.overlayVideoPath = null;
                    shell.stopAudioPreview(form);
                } else if (pos == 2) {
                    shell.overlayImageBase64 = null;
                    shell.stopAudioPreview(form);
                } else {
                    shell.overlayImageBase64 = null;
                    shell.overlayVideoPath = null;
                }
                shell.syncMediaUi(form);
                updatePreview.run();
            });
        }
        shell.syncMediaUi(form);
        if (form.pickMediaBtn != null) {
            form.pickMediaBtn.setOnClickListener(v -> {
                String sel = OverlayForm.textOf(form.mediaTv);
                if (mediaVidLabel.equals(sel)) {
                    shell.pickVideoFile(path -> {
                        shell.overlayVideoPath = path;
                        shell.overlayImageBase64 = null;
                        shell.syncMediaUi(form);
                        updatePreview.run();
                    });
                } else if (mediaAudLabel.equals(sel)) {
                    shell.pickAudioFile(path -> {
                        shell.stopAudioPreview(form);
                        shell.overlayAudioPath = path;
                        shell.syncMediaUi(form);
                        shell.syncAudioUi(form);
                        updatePreview.run();
                    });
                } else {
                    shell.pickImage((thumb, b64) -> {
                        shell.overlayImageBase64 = b64;
                        shell.overlayVideoPath = null;
                        if (shell.overlayImagePreviewView != null) {
                            shell.overlayImagePreviewView.setImageBitmap(thumb);
                            shell.overlayImagePreviewView.setVisibility(View.VISIBLE);
                        }
                        shell.syncMediaUi(form);
                        updatePreview.run();
                    });
                }
            });
        }
        if (form.previewAudioBtn != null) {
            form.previewAudioBtn.setOnClickListener(v -> shell.toggleAudioPreview(form));
        }
        if (form.clearAudioBtn != null) {
            form.clearAudioBtn.setOnClickListener(v -> {
                shell.stopAudioPreview(form);
                shell.overlayAudioPath = null;
                if (form.audioLoopSwitch != null) form.audioLoopSwitch.setChecked(false);
                shell.syncAudioUi(form);
            });
        }
        if (form.audioLoopSwitch != null) {
            form.audioLoopSwitch.setOnCheckedChangeListener((btn, checked) -> {
                if (form.advAudioLoopSwitch != null) form.advAudioLoopSwitch.setChecked(checked);
                if (shell.mediaOps.audioPreviewPlayer != null) {
                    try {
                        shell.mediaOps.audioPreviewPlayer.setLooping(checked);
                    } catch (Exception ignored) {
                    }
                }
            });
        }
        if (form.advPickAudioBtn != null) {
            form.advPickAudioBtn.setOnClickListener(v -> shell.pickAudioFile(path -> {
                shell.stopAudioPreview(form);
                shell.overlayAudioPath = path;
                shell.syncAudioUi(form);
            }));
        }
        if (form.advPreviewAudioBtn != null) {
            form.advPreviewAudioBtn.setOnClickListener(v -> shell.toggleAudioPreview(form));
        }
        if (form.advClearAudioBtn != null) {
            form.advClearAudioBtn.setOnClickListener(v -> {
                shell.stopAudioPreview(form);
                shell.overlayAudioPath = null;
                if (form.audioLoopSwitch != null) form.audioLoopSwitch.setChecked(false);
                if (form.advAudioLoopSwitch != null) form.advAudioLoopSwitch.setChecked(false);
                shell.syncAudioUi(form);
            });
        }
        if (form.advAudioLoopSwitch != null) {
            form.advAudioLoopSwitch.setOnCheckedChangeListener((btn, checked) -> {
                if (form.audioLoopSwitch != null) form.audioLoopSwitch.setChecked(checked);
            });
        }
        shell.syncAudioUi(form);

        LinearLayout posBox = view.findViewById(R.id.overlayPosBox);
        LinearLayout negBox = view.findViewById(R.id.overlayNegBox);
        LinearLayout neuBox = view.findViewById(R.id.overlayNeuBox);
        view.findViewById(R.id.overlayPosAddBtn).setOnClickListener(v -> {
            posBox.setVisibility(View.VISIBLE);
            v.setVisibility(View.GONE);
        });
        view.findViewById(R.id.overlayNegAddBtn).setOnClickListener(v -> {
            negBox.setVisibility(View.VISIBLE);
            v.setVisibility(View.GONE);
        });
        view.findViewById(R.id.overlayNeuAddBtn).setOnClickListener(v -> {
            neuBox.setVisibility(View.VISIBLE);
            v.setVisibility(View.GONE);
        });
        view.findViewById(R.id.overlayPosRemoveBtn).setOnClickListener(v -> {
            posBox.setVisibility(View.GONE);
            view.findViewById(R.id.overlayPosAddBtn).setVisibility(View.VISIBLE);
        });
        view.findViewById(R.id.overlayNegRemoveBtn).setOnClickListener(v -> {
            negBox.setVisibility(View.GONE);
            view.findViewById(R.id.overlayNegAddBtn).setVisibility(View.VISIBLE);
        });
        view.findViewById(R.id.overlayNeuRemoveBtn).setOnClickListener(v -> {
            neuBox.setVisibility(View.GONE);
            view.findViewById(R.id.overlayNeuAddBtn).setVisibility(View.VISIBLE);
        });

        if (form.hookMethodTv != null) {
            form.hookMethodTv.setAdapter(new ArrayAdapter<>(host.hostContext(),
                    android.R.layout.simple_dropdown_item_1line,
                    new String[]{"onCreate", "onResume"}));
            form.hookMethodTv.setText("onCreate", false);
        }

        MaterialCheckBox autosign = view.findViewById(R.id.overlayAutosign);
        autosign.setChecked(sign[0] = UiPortsApkTools.apkToolsSigning().defaultAutoSign());
        autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
        view.findViewById(R.id.overlaySignSettings).setOnClickListener(shell.uiHelper.showSignSettingsDialog());
        shell.activeOverlayForm = form;

        var overlayDialog = DialogUtil.confirm(BaseDialog.pinnedButtonBarBuilder(host.hostContext())
                .setTitle(R.string.toast_dialog)
                .setView(view)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    OverlayOptions.ToastOptions to = null;
                    OverlayOptions.DialogOptions dlg = null;
                    if (advancedSection.getVisibility() == View.VISIBLE) {
                        dlg = shell.collectAdvanced(form, advEditor.advWidgets);
                        if (dlg == null) return;
                    } else if (toastSection.getVisibility() == View.VISIBLE) {
                        to = shell.collectToast(form);
                        if (to == null) return;
                    } else {
                        dlg = shell.collectDialog(form);
                        if (dlg == null) return;
                    }
                    shell.stopAudioPreview(form);
                    shell.runAddOverlay(file, selectedActivities, to, dlg, sign[0]);
                })
                .setNegativeButton(android.R.string.cancel, null));
        overlayDialog.setOnDismissListener(d -> {
            shell.stopAudioPreview(form);
            host.setImagePickCallback(null);
            shell.imageOps.pendingImagePick = null;
            shell.activeOverlayForm = null;
            shell.activeAdvRender = null;
            shell.overlayImageBase64 = null;
            shell.overlayVideoPath = null;
            shell.overlayAudioPath = null;
        });
        KeyboardUtil.resizeForIme(overlayDialog);
    }
}
