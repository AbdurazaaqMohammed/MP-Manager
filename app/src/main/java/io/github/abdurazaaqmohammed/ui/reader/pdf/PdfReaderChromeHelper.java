package io.github.abdurazaaqmohammed.ui.reader.pdf;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.slider.Slider;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/** Settings dialog, eye-comfort controls, and fullscreen chrome for {@link PdfViewerActivity}. */
class PdfReaderChromeHelper {

    private static final long EYE_COMFORT_AUTO_DISMISS_MS = 2500L;
    private static final long PILL_AUTO_DISMISS_MS = 1800L;

    private final PdfViewerActivity host;
    private final Runnable hideEyeComfortBarRunnable = this::hideEyeComfortBar;
    private final Runnable hidePillRunnable = this::hideEyePill;

    PdfReaderChromeHelper(PdfViewerActivity host) {
        this.host = host;
    }

    void cancelPendingCallbacks() {
        host.handler.removeCallbacks(hideEyeComfortBarRunnable);
        host.handler.removeCallbacks(hidePillRunnable);
    }

    void applyReaderBrightness(int percent) {
        host.readerBrightness = Math.max(20, Math.min(100, percent));
        int alpha = Math.round((100 - host.readerBrightness) * 2.55f);
        host.brightnessOverlay.setBackgroundColor(Color.argb(alpha, 0, 0, 0));
    }

    float contrastFactor() {
        return host.readerContrast / 100f;
    }

    private void applyReaderContrastToVisiblePages() {
        RecyclerView rv = (RecyclerView) host.viewPager.getChildAt(0);
        if (rv == null) return;
        for (int i = 0; i < rv.getChildCount(); i++) {
            PdfZoomImageView img = rv.getChildAt(i).findViewById(R.id.pageImageView);
            if (img != null) {
                img.setContrast(contrastFactor());
            }
        }
    }

    private void applyReaderFitToVisiblePages() {
        RecyclerView rv = (RecyclerView) host.viewPager.getChildAt(0);
        if (rv == null) return;
        for (int i = 0; i < rv.getChildCount(); i++) {
            PdfZoomImageView img = rv.getChildAt(i).findViewById(R.id.pageImageView);
            if (img != null) img.setFitPage(host.fitPage);
        }
    }

    void setupActions() {
        host.btnNightMode.setOnClickListener(v -> {
            host.isNightMode = !host.isNightMode;
            if (host.isNightMode && host.isEyeProtection) {
                host.isEyeProtection = false;
                host.prefs.putBoolean(PdfViewerActivity.PREF_EYE_PROTECTION, false);
                applyEyeProtection(false);
            }
            host.prefs.putBoolean(PdfViewerActivity.PREF_NIGHT_MODE, host.isNightMode);
            host.applyNightMode(host.isNightMode);
        });

        host.btnShare.setOnClickListener(v -> host.sharePdfFile());
        host.btnFullscreen.setOnClickListener(v -> toggleFullscreen());
        host.btnOpenWith.setOnClickListener(v -> host.openWithExternalApp());
        host.btnSettings.setOnClickListener(v -> showReaderSettings());

        host.fabEyeComfort.setOnClickListener(v -> {
            host.isEyeProtection = !host.isEyeProtection;
            if (host.isEyeProtection && host.isNightMode) {
                host.isNightMode = false;
                host.prefs.putBoolean(PdfViewerActivity.PREF_NIGHT_MODE, false);
                host.applyNightMode(false);
            }
            host.prefs.putBoolean(PdfViewerActivity.PREF_EYE_PROTECTION, host.isEyeProtection);
            applyEyeProtection(host.isEyeProtection);
            showEyePill(host.getString(host.isEyeProtection ? R.string.eye_protection_on : R.string.eye_protection_off));
        });

        host.fabEyeComfort.setOnLongClickListener(v -> {
            if (host.eyeComfortBar.getVisibility() == View.VISIBLE) {
                hideEyeComfortBar();
            } else {
                showEyeComfortBar();
            }
            return true;
        });

        host.eyeComfortSeekBar.setProgress(host.eyeComfortIntensity);
        host.eyeComfortPercent.setText(host.eyeComfortIntensity + "%");

        host.eyeComfortSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                host.eyeComfortIntensity = progress;
                host.eyeComfortPercent.setText(progress + "%");
                if (host.isEyeProtection) {
                    updateEyeOverlayAlpha(progress);
                }
                if (fromUser) {
                    host.prefs.putInt(PdfViewerActivity.PREF_EYE_COMFORT_INTENSITY, progress);
                    resetEyeComfortDismissTimer();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                host.handler.removeCallbacks(hideEyeComfortBarRunnable);
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                resetEyeComfortDismissTimer();
            }
        });
    }

    void showReaderSettings() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dialogContext = builder.getContext();
        int pad = UiButtons.dp(dialogContext, 20);
        LinearLayout box = new LinearLayout(dialogContext);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, UiButtons.dp(dialogContext, 8), pad, UiButtons.dp(dialogContext, 8));

        TextView brightnessLabel = readerSettingsLabel(dialogContext);
        box.addView(brightnessLabel);

        Slider brightnessBar = MpFields.integerSlider(dialogContext, 20, 100, host.readerBrightness, value -> {
            applyReaderBrightness(value);
            host.prefs.putInt(PdfViewerActivity.PREF_READER_BRIGHTNESS, host.readerBrightness);
            brightnessLabel.setText(host.getString(R.string.pdf_settings_brightness) + "  " + host.readerBrightness + "%");
        });
        labelReaderSlider(brightnessLabel, brightnessBar, R.string.pdf_settings_brightness);
        box.addView(brightnessBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView contrastLabel = readerSettingsLabel(dialogContext);
        contrastLabel.setPadding(0, UiButtons.dp(dialogContext, 14), 0, 0);
        box.addView(contrastLabel);

        Slider contrastBar = MpFields.integerSlider(dialogContext, 50, 150, host.readerContrast, value -> {
            host.readerContrast = value;
            host.prefs.putInt(PdfViewerActivity.PREF_READER_CONTRAST, host.readerContrast);
            applyReaderContrastToVisiblePages();
            contrastLabel.setText(host.getString(R.string.pdf_settings_contrast) + "  " + host.readerContrast + "%");
        });
        labelReaderSlider(contrastLabel, contrastBar, R.string.pdf_settings_contrast);
        box.addView(contrastBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView fitLabel = readerSettingsLabel(dialogContext);
        fitLabel.setText(R.string.pdf_settings_fit);
        fitLabel.setPadding(0, UiButtons.dp(dialogContext, 14), 0, UiButtons.dp(dialogContext, 4));
        box.addView(fitLabel);

        RadioGroup fitGroup = new RadioGroup(dialogContext);
        fitGroup.setId(View.generateViewId());
        fitGroup.setOrientation(RadioGroup.HORIZONTAL);
        fitLabel.setLabelFor(fitGroup.getId());
        MaterialRadioButton fitWidth = new MaterialRadioButton(dialogContext);
        fitWidth.setText(R.string.pdf_settings_fit_width);
        fitWidth.setId(View.generateViewId());
        MaterialRadioButton fitWhole = new MaterialRadioButton(dialogContext);
        fitWhole.setText(R.string.pdf_settings_fit_page);
        fitWhole.setId(View.generateViewId());
        for (MaterialRadioButton option : new MaterialRadioButton[]{fitWidth, fitWhole}) {
            option.setMinimumHeight(UiButtons.dp(dialogContext, 48));
            option.setSingleLine(false);
            AppFont.applyTo(option);
            fitGroup.addView(option, new RadioGroup.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        fitGroup.check(host.fitPage ? fitWhole.getId() : fitWidth.getId());
        box.addView(fitGroup, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        brightnessLabel.setText(host.getString(R.string.pdf_settings_brightness) + "  " + host.readerBrightness + "%");
        contrastLabel.setText(host.getString(R.string.pdf_settings_contrast) + "  " + host.readerContrast + "%");

        fitGroup.setOnCheckedChangeListener((group, checkedId) -> {
            boolean nextFitPage = checkedId == fitWhole.getId();
            if (host.fitPage == nextFitPage) return;
            host.fitPage = nextFitPage;
            host.prefs.putBoolean(PdfViewerActivity.PREF_READER_FIT_PAGE, host.fitPage);
            applyReaderFitToVisiblePages();
        });

        ScrollView scroll = new ScrollView(dialogContext);
        scroll.addView(box);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.pdf_reader_settings)
                .setView(scroll)
                .setPositiveButton(R.string.done, null)
                .setNeutralButton(R.string.pdf_settings_reset, (d, which) -> resetReaderSettings()));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private TextView readerSettingsLabel(Context context) {
        TextView label = new TextView(context);
        label.setTextSize(14f);
        label.setTextColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
        AppFont.applyTo(label);
        return label;
    }

    private void labelReaderSlider(TextView label, Slider slider, int labelRes) {
        slider.setId(View.generateViewId());
        label.setLabelFor(slider.getId());
        slider.setContentDescription(host.getString(labelRes));
        slider.setLabelFormatter(value -> Math.round(value) + "%");
        slider.setMinimumHeight(UiButtons.dp(slider.getContext(), 48));
    }

    private void resetReaderSettings() {
        boolean fitChanged = host.fitPage;
        host.readerBrightness = 100;
        host.readerContrast = 100;
        host.fitPage = false;
        host.prefs.putInt(PdfViewerActivity.PREF_READER_BRIGHTNESS, host.readerBrightness);
        host.prefs.putInt(PdfViewerActivity.PREF_READER_CONTRAST, host.readerContrast);
        host.prefs.putBoolean(PdfViewerActivity.PREF_READER_FIT_PAGE, host.fitPage);
        applyReaderBrightness(host.readerBrightness);
        applyReaderContrastToVisiblePages();
        if (fitChanged) applyReaderFitToVisiblePages();
    }

    void applyEyeProtection(boolean enabled) {
        if (enabled) {
            host.fabEyeComfort.setCardBackgroundColor(MaterialColors.getColor(
                    host, com.google.android.material.R.attr.colorError, 0xFFD32F2F));
            if (host.fabEyeComfortIcon != null) {
                host.fabEyeComfortIcon.setColorFilter(MaterialColors.getColor(
                        host, com.google.android.material.R.attr.colorOnError, Color.WHITE));
            }
            host.eyeComfortOverlay.setVisibility(View.VISIBLE);
            updateEyeOverlayAlpha(host.eyeComfortIntensity);
        } else {
            host.fabEyeComfort.setCardBackgroundColor(MaterialColors.getColor(
                    host, com.google.android.material.R.attr.colorSurfaceContainerHighest, 0xFF212121));
            if (host.fabEyeComfortIcon != null) {
                host.fabEyeComfortIcon.setColorFilter(MaterialColors.getColor(
                        host, com.google.android.material.R.attr.colorOnSurface, Color.WHITE));
            }
            host.eyeComfortOverlay.setVisibility(View.GONE);
        }
    }

    private void updateEyeOverlayAlpha(int intensity) {
        int alpha = (int) (intensity * 2.55f);
        if (alpha < 35) alpha = 35;
        if (alpha > 190) alpha = 190;
        host.eyeComfortOverlay.setBackgroundColor(Color.argb(alpha, 255, 185, 90));
    }

    private void showEyePill(String message) {
        host.handler.removeCallbacks(hidePillRunnable);
        host.eyeComfortPillText.setText(message);
        host.eyeComfortPill.setAlpha(0f);
        host.eyeComfortPill.setVisibility(View.VISIBLE);
        host.eyeComfortPill.animate().alpha(1f).setDuration(180).setListener(null).start();
        host.handler.postDelayed(hidePillRunnable, PILL_AUTO_DISMISS_MS);
    }

    private void hideEyePill() {
        if (host.eyeComfortPill != null && host.eyeComfortPill.getVisibility() == View.VISIBLE) {
            host.eyeComfortPill.animate().alpha(0f).setDuration(200).setListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    host.eyeComfortPill.setVisibility(View.GONE);
                }
            }).start();
        }
    }

    private void showEyeComfortBar() {
        host.eyeComfortBar.setVisibility(View.VISIBLE);
        host.eyeComfortSeekBar.setProgress(host.eyeComfortIntensity);
        host.eyeComfortPercent.setText(host.eyeComfortIntensity + "%");
        resetEyeComfortDismissTimer();
    }

    void hideEyeComfortBar() {
        host.handler.removeCallbacks(hideEyeComfortBarRunnable);
        if (host.eyeComfortBar != null) {
            host.eyeComfortBar.setVisibility(View.GONE);
        }
    }

    private void resetEyeComfortDismissTimer() {
        host.handler.removeCallbacks(hideEyeComfortBarRunnable);
        host.handler.postDelayed(hideEyeComfortBarRunnable, EYE_COMFORT_AUTO_DISMISS_MS);
    }

    void toggleFullscreen() {
        host.isFullscreen = !host.isFullscreen;
        if (host.isFullscreen) {
            host.toolbar.setVisibility(View.GONE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowInsetsController controller = host.getWindow().getInsetsController();
                if (controller != null) {
                    controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } else {
                host.getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }
        } else {
            host.toolbar.setVisibility(View.VISIBLE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowInsetsController controller = host.getWindow().getInsetsController();
                if (controller != null) {
                    controller.show(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                }
            } else {
                host.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
            }
        }
    }
}
