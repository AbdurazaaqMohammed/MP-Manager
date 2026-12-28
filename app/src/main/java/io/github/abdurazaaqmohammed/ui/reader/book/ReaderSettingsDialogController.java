package io.github.abdurazaaqmohammed.ui.reader.book;

import android.content.Context;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.slider.Slider;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Reader settings dialog and its switch/slider/radio row builders. */
public final class ReaderSettingsDialogController {
    private final UnifiedReaderActivity host;
    private final ReaderSessionCoordinator session;
    private final Handler handler = AppExecutors.mainHandler();

    ReaderSettingsDialogController(UnifiedReaderActivity host, ReaderSessionCoordinator session) {
        this.host = host;
        this.session = session;
    }

    void showSettingsDialog() {
        if (session.engine == null) return;
        boolean fixed = session.engine.isFixedPage();
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        LinearLayout box = host.dialogBox(builder.getContext());
        Context ctx = ReaderShareHandler.botoContext(box);

        addRadioRow(box, ctx, R.string.reader_theme, new String[]{
                        host.getString(R.string.reader_theme_system), host.getString(R.string.reader_theme_day),
                        host.getString(R.string.reader_theme_night), host.getString(R.string.reader_theme_sepia),
                        host.getString(R.string.reader_theme_console)},
                session.settings.themeMode().ordinal(), index -> {
                    session.settings.setThemeMode(io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.ThemeMode.values()[index]);
                    host.theme.applyTheme(true);
                });

        if (!fixed) {
            addRadioRow(box, ctx, R.string.reader_font_family, new String[]{
                            host.getString(R.string.reader_font_serif), host.getString(R.string.reader_font_sans),
                            host.getString(R.string.reader_font_mono), host.getString(R.string.reader_font_system)},
                    session.settings.fontFamily().ordinal(), index -> {
                        session.settings.setFontFamily(io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.FontFamily.values()[index]);
                        reloadChapterKeepingPosition();
                    });
            addSliderRow(box, ctx, R.string.reader_font_size, io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository.FONT_SIZE_MIN,
                    io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository.FONT_SIZE_MAX, session.settings.fontSize(), v -> "" + v, value -> {
                        session.settings.setFontSize(value);
                        reloadChapterKeepingPosition();
                    });
            addSliderRow(box, ctx, R.string.reader_line_spacing, io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository.LINE_SPACING_MIN_X10,
                    io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository.LINE_SPACING_MAX_X10, session.settings.lineSpacingX10(), v -> (v * 10) + "%", value -> {
                        session.settings.setLineSpacingX10(value);
                        reloadChapterKeepingPosition();
                    });
            addSliderRow(box, ctx, R.string.reader_margins, io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository.MARGIN_MIN,
                    io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository.MARGIN_MAX, session.settings.marginDp(), v -> "" + v, value -> {
                        session.settings.setMarginDp(value);
                        reloadChapterKeepingPosition();
                    });
            addRadioRow(box, ctx, R.string.reader_alignment, new String[]{
                            host.getString(R.string.reader_align_start), host.getString(R.string.reader_align_justify),
                            host.getString(R.string.reader_align_center)},
                    session.settings.alignment().ordinal(), index -> {
                        session.settings.setAlignment(io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.Alignment.values()[index]);
                        reloadChapterKeepingPosition();
                    });
            box.addView(switchRow(ctx, R.string.reader_bold_text, session.settings.boldText(), value -> {
                session.settings.setBoldText(value);
                reloadChapterKeepingPosition();
            }));
        }

        if (fixed) {
            addSliderRow(box, ctx, R.string.pdf_settings_contrast, io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository.CONTRAST_MIN,
                    io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository.CONTRAST_MAX, session.settings.contrast(), v -> v + "%", value -> {
                        session.settings.setContrast(value);
                        host.theme.applyContrastToVisible();
                    });
            addRadioRow(box, ctx, R.string.pdf_settings_fit, new String[]{
                            host.getString(R.string.pdf_settings_fit_width), host.getString(R.string.pdf_settings_fit_page)},
                    session.settings.fitMode().ordinal(), index -> {
                        session.settings.setFitMode(io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.FitMode.values()[index]);
                        host.theme.applyFitToVisible();
                    });
            addRadioRow(box, ctx, R.string.reader_page_mode, new String[]{
                            host.getString(R.string.reader_mode_scroll), host.getString(R.string.reader_mode_paged)},
                    session.settings.pageMode().ordinal(), index -> {
                        session.settings.setPageMode(io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.PageMode.values()[index]);
                        host.chrome.applyPageModeVisibility();
                        session.goToUnit(session.currentUnit, 0f, null);
                    });
        }
        addRadioRow(box, ctx, R.string.reader_orientation, new String[]{
                        host.getString(R.string.reader_orient_auto), host.getString(R.string.reader_orient_portrait),
                        host.getString(R.string.reader_orient_landscape)},
                session.settings.orientation().ordinal(), index -> {
                    session.settings.setOrientation(io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.Orientation.values()[index]);
                    host.theme.applyWindowSettings();
                });
        box.addView(switchRow(ctx, R.string.reader_keep_screen_on, session.settings.keepScreenOn(), value -> {
            session.settings.setKeepScreenOn(value);
            host.theme.applyWindowSettings();
        }));
        box.addView(switchRow(ctx, R.string.reader_tap_zones, session.settings.tapZones(),
                value -> session.settings.setTapZones(value)));
        box.addView(switchRow(ctx, R.string.reader_volume_keys, session.settings.volumeKeys(),
                value -> session.settings.setVolumeKeys(value)));
        box.addView(switchRow(ctx, R.string.reader_eye_protection, session.settings.eyeProtection(), value -> {
            session.settings.setEyeProtection(value);
            host.theme.applyEyeOverlay();
        }));
        addSliderRow(box, ctx, R.string.reader_eye_intensity, 0, 100, session.settings.eyeIntensity(), v -> v + "%", value -> {
            session.settings.setEyeIntensity(value);
            host.theme.applyEyeOverlay();
        });
        addSliderRow(box, ctx, R.string.reader_tts_rate, 5, 20,
                Math.round(session.settings.ttsRate() * 10), v -> (v * 10) + "%", value -> {
                    session.settings.setTtsRateX10(value);
                    host.tts.applyTtsPace();
                });
        addSliderRow(box, ctx, R.string.reader_tts_pitch, 5, 20,
                Math.round(session.settings.ttsPitch() * 10), v -> (v * 10) + "%", value -> {
                    session.settings.setTtsPitchX10(value);
                    host.tts.applyTtsPace();
                });

        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(box);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.pdf_reader_settings)
                .setView(scroll)
                .setPositiveButton(R.string.done, null)
                .setNeutralButton(R.string.pdf_settings_reset, (d, which) -> {
                    session.settings.resetAll();
                    host.theme.applyWindowSettings();
                    host.theme.applyEyeOverlay();
                    host.theme.applyTheme(true);
                    if (fixed) host.pages.refreshFixedPages();
                    host.feedback(host.getString(R.string.pdf_settings_reset));
                    handler.postDelayed(this::showSettingsDialog, 150);
                }));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    /**
     * One-line settings row: label (weighted, ellipsized) + switch. Using the
     * switch's own text label wraps to two lines in narrow dialogs; this
     * row layout keeps every switch row on a single 48dp line.
     */
    private LinearLayout switchRow(Context ctx, int labelRes, boolean checked,
                                   MpFields.ValueListener<Boolean> onChanged) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(host.dp(48));
        TextView label = new TextView(ctx);
        label.setText(labelRes);
        label.setTextSize(14f);
        label.setSingleLine(true);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        AppFont.applyTo(label);
        row.addView(label, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(MpFields.switchControl(ctx, null, checked, onChanged));
        return row;
    }

    private void addSliderRow(LinearLayout box, Context ctx, int labelRes, int min, int max,
                              int value, java.util.function.IntFunction<String> format,
                              java.util.function.IntConsumer onChange) {
        TextView label = new TextView(ctx);
        label.setTextSize(14f);
        label.setPadding(0, host.dp(10), 0, 0);
        label.setText(host.getString(labelRes) + "  " + format.apply(value));
        AppFont.applyTo(label);
        box.addView(label);
        Slider slider = MpFields.integerSlider(ctx, min, max, value, v -> {
            label.setText(host.getString(labelRes) + "  " + format.apply(v));
            onChange.accept(v);
        });
        slider.setId(View.generateViewId());
        label.setLabelFor(slider.getId());
        slider.setContentDescription(host.getString(labelRes));
        slider.setMinimumHeight(host.dp(48));
        box.addView(slider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void addRadioRow(LinearLayout box, Context ctx, int labelRes, String[] options,
                             int current, java.util.function.IntConsumer onChange) {
        TextView label = new TextView(ctx);
        label.setText(labelRes);
        label.setTextSize(14f);
        label.setPadding(0, host.dp(12), 0, host.dp(2));
        AppFont.applyTo(label);
        box.addView(label);
        boolean vertical = options.length > 3;
        RadioGroup group = new RadioGroup(ctx);
        group.setId(View.generateViewId());
        group.setOrientation(vertical ? LinearLayout.VERTICAL : RadioGroup.HORIZONTAL);
        label.setLabelFor(group.getId());
        int checkedId = View.NO_ID;
        for (int i = 0; i < options.length; i++) {
            MaterialRadioButton option = new MaterialRadioButton(ctx);
            option.setId(View.generateViewId());
            option.setText(options[i]);
            option.setMinimumHeight(host.dp(48));
            option.setSingleLine(true);
            option.setEllipsize(android.text.TextUtils.TruncateAt.END);
            AppFont.applyTo(option);
            RadioGroup.LayoutParams lp;
            if (vertical) {
                lp = new RadioGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            } else if (options.length == 2) {
                lp = new RadioGroup.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            } else {
                option.setPaddingRelative(option.getPaddingStart(), 0, host.dp(4), 0);
                lp = new RadioGroup.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i < options.length - 1) lp.setMarginEnd(host.dp(4));
            }
            group.addView(option, lp);
            if (i == current) checkedId = option.getId();
        }
        if (checkedId != View.NO_ID) group.check(checkedId);
        group.setOnCheckedChangeListener((g, checkedId1) -> {
            for (int i = 0; i < g.getChildCount(); i++) {
                if (g.getChildAt(i).getId() == checkedId1) {
                    onChange.accept(i);
                    break;
                }
            }
        });
        box.addView(group, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    void reloadChapterKeepingPosition() {
        host.web.reloadChapterKeepingPosition();
    }
}
