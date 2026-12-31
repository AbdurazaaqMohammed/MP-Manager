package io.github.abdurazaaqmohammed.domain.apk;

import io.github.abdurazaaqmohammed.domain.apk.OverlayMediaSmali;
import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions.DialogOptions;
import io.github.abdurazaaqmohammed.domain.apk.OverlayProtect.ProtectSpec;

import java.util.Map;

/** Dialog smali builder moved out of OverlayInjectorUtil.java (SE.md card 1 rows 25-27). */
public class OverlayDialogSmali {

    /** Moved from OverlayInjectorUtil.java:653-664. */
    public static String dialogHelperSmali(String classDescriptor, DialogOptions opts,
                                    String urlListener, String urlViewListener,
                                    String noshowListener, String blinkListener,
                                    String dismissListener, Map<String, String> fontAssets,
                                    String waveRgb) {
        String base = classDescriptor.substring(0, classDescriptor.length() - 1);
        String dragListener = opts != null && opts.draggable ? base + "$mpDrag;" : null;
        String videoHelper = OverlayPatchModel.hasVideo(opts) ? base + "$mpVideo;" : null;
        return dialogHelperSmali(classDescriptor, opts, urlListener, urlViewListener,
                noshowListener, blinkListener, dismissListener, fontAssets, waveRgb,
                dragListener, videoHelper);
    }

    /** Moved from OverlayInjectorUtil.java:666-702. */
    public static String dialogHelperSmali(String classDescriptor, DialogOptions opts,
                                    String urlListener, String urlViewListener,
                                    String noshowListener, String blinkListener,
                                    String dismissListener, Map<String, String> fontAssets,
                                    String waveRgb, String dragListener, String videoHelper) {
        String base = classDescriptor.substring(0, classDescriptor.length() - 1);
        String countdownHelper = opts != null && opts.countdown ? base + "$mpCountdown;" : null;
        return dialogHelperSmali(classDescriptor, opts, urlListener, urlViewListener,
                noshowListener, blinkListener, dismissListener, fontAssets, waveRgb,
                dragListener, videoHelper, countdownHelper);
    }

    /** Moved from OverlayInjectorUtil.java:666-702. */
    public static String dialogHelperSmali(String classDescriptor, DialogOptions opts,
                                    String urlListener, String urlViewListener,
                                    String noshowListener, String blinkListener,
                                    String dismissListener, Map<String, String> fontAssets,
                                    String waveRgb, String dragListener, String videoHelper,
                                    String countdownHelper) {
        String base = classDescriptor.substring(0, classDescriptor.length() - 1);
        String audioHelper = OverlayPatchModel.hasAudio(opts) && !OverlayPatchModel.hasVideo(opts) ? base + "$mpAudio;" : null;
        return dialogHelperSmali(classDescriptor, opts, urlListener, urlViewListener,
                noshowListener, blinkListener, dismissListener, fontAssets, waveRgb,
                dragListener, videoHelper, countdownHelper, audioHelper, null, OverlayOptions.DIALOG_HELPER);
    }

    /** Moved from OverlayInjectorUtil.java:666-702. */
    public static String dialogHelperSmali(String classDescriptor, DialogOptions opts,
                                    String urlListener, String urlViewListener,
                                    String noshowListener, String blinkListener,
                                    String dismissListener, Map<String, String> fontAssets,
                                    String waveRgb, String dragListener, String videoHelper,
                                    String countdownHelper, ProtectSpec ps, String helperMethodName) {
        String base = classDescriptor.substring(0, classDescriptor.length() - 1);
        String audioHelper = (OverlayPatchModel.hasAudio(opts) && !OverlayPatchModel.hasVideo(opts) && ps == null) ? base + "$mpAudio;" : null;
        return dialogHelperSmali(classDescriptor, opts, urlListener, urlViewListener,
                noshowListener, blinkListener, dismissListener, fontAssets, waveRgb,
                dragListener, videoHelper, countdownHelper, audioHelper, ps, helperMethodName);
    }

    /** Moved from OverlayInjectorUtil.java:704-975. */
    public static String dialogHelperSmali(String classDescriptor, DialogOptions opts,
                                    String urlListener, String urlViewListener,
                                    String noshowListener, String blinkListener,
                                    String dismissListener, Map<String, String> fontAssets,
                                    String waveRgb, String dragListener, String videoHelper,
                                    String countdownHelper, String audioHelper,
                                    ProtectSpec ps, String helperMethodName) {
        boolean titleColored = opts.titleColor != 0;
        boolean msgColored = opts.msgColor != 0;
        boolean btnColored = opts.btnColor != 0;
        String title = titleColored ? OverlayAnimColors.fontWrap(opts.title, opts.titleColor) : opts.title;
        String message = msgColored ? OverlayAnimColors.fontWrap(opts.message, opts.msgColor) : opts.message;
        boolean titleHtml = opts.html || titleColored;
        boolean msgHtml = opts.html || msgColored;
        boolean useBg = opts.bgEnabled || opts.borderWidthDp > 0 || opts.animBorder;
        float borderDp = opts.borderWidthDp;
        if (opts.animBorder && borderDp <= 0) borderDp = 2f;
        boolean useWave = opts.animBorder && borderDp > 0 && waveRgb != null;
        boolean useAnim = !useWave && opts.animBorder && blinkListener != null && borderDp > 0;
        boolean useVideo = OverlayPatchModel.hasVideo(opts) && videoHelper != null;
        boolean useAudio = OverlayPatchModel.hasAudio(opts) && !useVideo && audioHelper != null;
        boolean useImage = !useVideo && opts.imageBase64 != null && !opts.imageBase64.isEmpty();
        boolean useAdvanced = opts.advanced && opts.widgets != null && !opts.widgets.isEmpty();
        boolean useCountdown = !useAdvanced && opts.countdown && opts.countdownSeconds > 0 && countdownHelper != null;
        boolean useDlgFont = OverlayFontWalkSmali.needsFontWalk(opts);
        boolean useDrag = opts.draggable && dragListener != null;
        StringBuilder sb = new StringBuilder();
        if (ps != null) {
            sb.append(".method public static ").append(helperMethodName).append("(Landroid/content/Context;)V\n");
        } else {
            sb.append(".method private ").append(helperMethodName).append("()V\n");
        }
        sb.append("    .locals ").append((useAdvanced || useCountdown) ? 8 : (useAnim || useDlgFont || useWave) ? 6 : 5).append("\n");
        if (opts.dontShowAgain) {
            sb.append("    invoke-static {p0}, Landroid/preference/PreferenceManager;->getDefaultSharedPreferences(Landroid/content/Context;)Landroid/content/SharedPreferences;\n");
            sb.append("    move-result-object v0\n");
            sb.append(OverlaySmaliText.loadStringSmali(ps, ps != null ? ps.dontShowKey : OverlayOptions.DONTSHOW_KEY, 1, 2));
            sb.append("    const/4 v2, 0x0\n");
            sb.append("    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences;->getBoolean(Ljava/lang/String;Z)Z\n");
            sb.append("    move-result v2\n");
            sb.append("    if-eqz v2, :show_dlg\n");
            sb.append("    return-void\n");
            sb.append("    :show_dlg\n");
        }
        if (opts.showOnce) {
            sb.append("    invoke-static {p0}, Landroid/preference/PreferenceManager;->getDefaultSharedPreferences(Landroid/content/Context;)Landroid/content/SharedPreferences;\n");
            sb.append("    move-result-object v0\n");
            sb.append(OverlaySmaliText.loadStringSmali(ps, ps != null ? ps.showOnceKey : OverlayOptions.SHOWONCE_KEY, 1, 2));
            sb.append("    const/4 v2, 0x0\n");
            sb.append("    invoke-interface {v0, v1, v2}, Landroid/content/SharedPreferences;->getBoolean(Ljava/lang/String;Z)Z\n");
            sb.append("    move-result v2\n");
            sb.append("    if-eqz v2, :mp_show_once\n");
            sb.append("    return-void\n");
            sb.append("    :mp_show_once\n");
            sb.append("    invoke-interface {v0}, Landroid/content/SharedPreferences;->edit()Landroid/content/SharedPreferences$Editor;\n");
            sb.append("    move-result-object v2\n");
            sb.append("    const/4 v3, 0x1\n");
            sb.append("    invoke-interface {v2, v1, v3}, Landroid/content/SharedPreferences$Editor;->putBoolean(Ljava/lang/String;Z)Landroid/content/SharedPreferences$Editor;\n");
            sb.append("    move-result-object v2\n");
            sb.append("    invoke-interface {v2}, Landroid/content/SharedPreferences$Editor;->apply()V\n");
        }
        sb.append("    new-instance v0, Landroid/app/AlertDialog$Builder;\n");
        sb.append("    invoke-direct {v0, p0}, Landroid/app/AlertDialog$Builder;-><init>(Landroid/content/Context;)V\n");
        if (useAdvanced) {
            sb.append(OverlayAdvancedSmali.advancedViewSmali(opts, urlViewListener, dismissListener, blinkListener, fontAssets, waveRgb, videoHelper, ps));
        } else {
            if (title != null && !title.isEmpty()) {
                sb.append(OverlaySmaliText.loadTextSmali(title, opts.base64, titleHtml, 1, 2, ps));
                sb.append("    invoke-virtual {v0, v1}, Landroid/app/AlertDialog$Builder;->setTitle(Ljava/lang/CharSequence;)Landroid/app/AlertDialog$Builder;\n");
                sb.append("    move-result-object v0\n");
            }
            if (message != null && !message.isEmpty()) {
                sb.append(OverlaySmaliText.loadTextSmali(message, opts.base64, msgHtml, 1, 2, ps));
                sb.append("    invoke-virtual {v0, v1}, Landroid/app/AlertDialog$Builder;->setMessage(Ljava/lang/CharSequence;)Landroid/app/AlertDialog$Builder;\n");
                sb.append("    move-result-object v0\n");
            }
            OverlayListenerSmali.appendButtonSmali(sb, btnColored ? OverlayAnimColors.fontWrap(opts.positive, opts.btnColor) : opts.positive,
                    opts.positiveUrl, "setPositiveButton", opts, urlListener, btnColored, ps);
            OverlayListenerSmali.appendButtonSmali(sb, btnColored ? OverlayAnimColors.fontWrap(opts.negative, opts.btnColor) : opts.negative,
                    opts.negativeUrl, "setNegativeButton", opts, urlListener, btnColored, ps);
            if (!(opts.dontShowAgain && noshowListener != null)) {
                OverlayListenerSmali.appendButtonSmali(sb, btnColored ? OverlayAnimColors.fontWrap(opts.neutral, opts.btnColor) : opts.neutral,
                        opts.neutralUrl, "setNeutralButton", opts, urlListener, btnColored, ps);
            }
        }
        if (opts.dontShowAgain && noshowListener != null) {
            sb.append(OverlaySmaliText.loadStringSmali(ps, "Don't show again", 1, 2));
            sb.append("    new-instance v2, ").append(noshowListener).append("\n");
            sb.append("    invoke-direct {v2, p0}, ").append(noshowListener).append("-><init>(Landroid/content/Context;)V\n");
            sb.append("    invoke-virtual {v0, v1, v2}, Landroid/app/AlertDialog$Builder;->setNeutralButton(Ljava/lang/CharSequence;Landroid/content/DialogInterface$OnClickListener;)Landroid/app/AlertDialog$Builder;\n");
            sb.append("    move-result-object v0\n");
        }
        if (!opts.cancelable) {
            sb.append("    const/4 v1, 0x0\n");
            sb.append("    invoke-virtual {v0, v1}, Landroid/app/AlertDialog$Builder;->setCancelable(Z)Landroid/app/AlertDialog$Builder;\n");
            sb.append("    move-result-object v0\n");
        }
        if (useBg) {
            if (useWave) {
                sb.append(OverlayToastSmali.waveCreateSmali(opts, waveRgb, useAdvanced ? 7 : 5));
            } else {
            sb.append("    new-instance v4, Landroid/graphics/drawable/GradientDrawable;\n");
            sb.append("    invoke-direct {v4}, Landroid/graphics/drawable/GradientDrawable;-><init>()V\n");
            if (opts.cornerRadiusDp > 0) {
                OverlayToastSmali.appendDpToPx(sb, Float.floatToRawIntBits(opts.cornerRadiusDp), 2, 3, 1);
                sb.append("    invoke-virtual {v4, v2}, Landroid/graphics/drawable/GradientDrawable;->setCornerRadius(F)V\n");
            }
            if (opts.bgEnabled) {
                if (opts.bgGradient) {
                    sb.append("    const/4 v2, 0x2\n");
                    sb.append("    new-array v1, v2, [I\n");
                    sb.append("    const v2, 0x").append(Integer.toHexString(opts.bgColor1)).append("\n");
                    sb.append("    const/4 v3, 0x0\n");
                    sb.append("    aput v2, v1, v3\n");
                    sb.append("    const v2, 0x").append(Integer.toHexString(opts.bgColor2)).append("\n");
                    sb.append("    const/4 v3, 0x1\n");
                    sb.append("    aput v2, v1, v3\n");
                    sb.append("    sget-object v2, Landroid/graphics/drawable/GradientDrawable$Orientation;->")
                            .append(OverlayAnimColors.orientationName(opts.bgOrientation)).append(":Landroid/graphics/drawable/GradientDrawable$Orientation;\n");
                    sb.append("    invoke-virtual {v4, v2}, Landroid/graphics/drawable/GradientDrawable;->setOrientation(Landroid/graphics/drawable/GradientDrawable$Orientation;)V\n");
                    sb.append("    invoke-virtual {v4, v1}, Landroid/graphics/drawable/GradientDrawable;->setColors([I)V\n");
                } else {
                    sb.append("    const v1, 0x").append(Integer.toHexString(opts.bgColor1)).append("\n");
                    sb.append("    invoke-virtual {v4, v1}, Landroid/graphics/drawable/GradientDrawable;->setColor(I)V\n");
                }
            } else {
                sb.append("    const v1, 0x0\n");
                sb.append("    invoke-virtual {v4, v1}, Landroid/graphics/drawable/GradientDrawable;->setColor(I)V\n");
            }
            if (borderDp > 0) {
                OverlayToastSmali.appendDpToPx(sb, Float.floatToRawIntBits(borderDp), 2, 3, 1);
                sb.append("    float-to-int v2, v2\n");
                sb.append("    const v1, 0x").append(Integer.toHexString(opts.borderColor)).append("\n");
                sb.append("    invoke-virtual {v4, v2, v1}, Landroid/graphics/drawable/GradientDrawable;->setStroke(II)V\n");
            }
            }
        }
        if (useCountdown) {
            sb.append(OverlayMediaSmali.buildCountdownContainerSmali(opts, useVideo ? videoHelper : null, useImage, ps));
        } else if (useVideo && !useAdvanced) {
            sb.append(OverlaySmaliText.loadStringSmali(ps, ps != null ? ps.videoAssetName : OverlayOptions.VIDEO_ASSET_NAME, 1, 2));
            sb.append("    invoke-static {p0, v1}, ").append(videoHelper).append("->create(Landroid/content/Context;Ljava/lang/String;)Landroid/view/View;\n");
            sb.append("    move-result-object v2\n");
            sb.append("    invoke-virtual {v0, v2}, Landroid/app/AlertDialog$Builder;->setView(Landroid/view/View;)Landroid/app/AlertDialog$Builder;\n");
            sb.append("    move-result-object v0\n");
        } else if (useImage && !useAdvanced) {
            sb.append("    const-string v1, \"").append(opts.imageBase64).append("\"\n");
            sb.append("    const/4 v2, 0x0\n");
            sb.append("    invoke-static {v1, v2}, Landroid/util/Base64;->decode(Ljava/lang/String;I)[B\n");
            sb.append("    move-result-object v1\n");
            sb.append("    const/4 v2, 0x0\n");
            sb.append("    array-length v3, v1\n");
            sb.append("    invoke-static {v1, v2, v3}, Landroid/graphics/BitmapFactory;->decodeByteArray([BII)Landroid/graphics/Bitmap;\n");
            sb.append("    move-result-object v1\n");
            sb.append("    new-instance v2, Landroid/widget/ImageView;\n");
            sb.append("    invoke-direct {v2, p0}, Landroid/widget/ImageView;-><init>(Landroid/content/Context;)V\n");
            sb.append("    const/4 v3, 0x1\n");
            sb.append("    invoke-virtual {v2, v3}, Landroid/widget/ImageView;->setAdjustViewBounds(Z)V\n");
            sb.append("    invoke-virtual {v2, v1}, Landroid/widget/ImageView;->setImageBitmap(Landroid/graphics/Bitmap;)V\n");
            sb.append("    invoke-virtual {v0, v2}, Landroid/app/AlertDialog$Builder;->setView(Landroid/view/View;)Landroid/app/AlertDialog$Builder;\n");
            sb.append("    move-result-object v0\n");
        }
        sb.append("    invoke-virtual {v0}, Landroid/app/AlertDialog$Builder;->show()Landroid/app/AlertDialog;\n");
        boolean resultTaken = false;
        if (useAdvanced && dismissListener != null) {
            sb.append("    move-result-object v0\n");
            sb.append("    move-object v5, v0\n");
            sb.append("    sput-object v5, ").append(dismissListener).append("->dlg:Landroid/content/DialogInterface;\n");
            resultTaken = true;
        }
        if ((useDlgFont || useBg || useDrag || useCountdown || useAudio) && !resultTaken) {
            sb.append("    move-result-object v0\n");
        }
        if (useAudio) {
            sb.append(OverlaySmaliText.loadStringSmali(ps, OverlayPatchModel.resolveAudioAssetName(opts, ps), 1, 2));
            sb.append("    const/4 v2, 0x").append(opts.audioLoop ? "1" : "0").append("\n");
            sb.append("    invoke-static {p0, v1, v0, v2}, ").append(audioHelper)
                    .append("->start(Landroid/content/Context;Ljava/lang/String;Landroid/app/AlertDialog;Z)V\n");
        }
        if (useCountdown) {
            sb.append("    invoke-static {}, Landroid/os/Looper;->getMainLooper()Landroid/os/Looper;\n");
            sb.append("    move-result-object v1\n");
            sb.append("    new-instance v2, Landroid/os/Handler;\n");
            sb.append("    invoke-direct {v2, v1}, Landroid/os/Handler;-><init>(Landroid/os/Looper;)V\n");
            sb.append("    new-instance v3, ").append(countdownHelper).append("\n");
            OverlayAnimColors.appendConstInt(sb, 1, Math.max(1, opts.countdownSeconds));
            sb.append("    invoke-direct {v3, v0, v7, v2, v1}, ").append(countdownHelper)
                    .append("-><init>(Landroid/app/AlertDialog;Landroid/widget/TextView;Landroid/os/Handler;I)V\n");
            sb.append("    const-wide v5, 0x3e8L\n");
            sb.append("    invoke-virtual {v2, v3, v5, v6}, Landroid/os/Handler;->postDelayed(Ljava/lang/Runnable;J)Z\n");
            sb.append("    move-result v1\n");
        }
        if (useDlgFont) {
            String dlgAsset = OverlayAdvancedSmali.fontAssetName(opts.dlgFontPath, fontAssets);
            if (dlgAsset != null) {
                sb.append(OverlaySmaliText.loadStringSmali(ps, dlgAsset, 3, 1));
                sb.append("    invoke-virtual {p0}, Landroid/content/Context;->getAssets()Landroid/content/res/AssetManager;\n");
                sb.append("    move-result-object v2\n");
                sb.append("    invoke-static {v2, v3}, Landroid/graphics/Typeface;->createFromAsset(Landroid/content/res/AssetManager;Ljava/lang/String;)Landroid/graphics/Typeface;\n");
                sb.append("    move-result-object v1\n");
                sb.append("    if-nez v1, :dlg_tf_ok\n");
                sb.append("    sget-object v1, Landroid/graphics/Typeface;->DEFAULT:Landroid/graphics/Typeface;\n");
                sb.append("    :dlg_tf_ok\n");
            } else if (opts.dlgFont != null && !opts.dlgFont.isEmpty()) {
                sb.append(OverlaySmaliText.loadStringSmali(ps, opts.dlgFont, 2, 3));
                sb.append("    const/4 v3, 0x0\n");
                sb.append("    invoke-static {v2, v3}, Landroid/graphics/Typeface;->create(Ljava/lang/String;I)Landroid/graphics/Typeface;\n");
                sb.append("    move-result-object v1\n");
            } else {
                sb.append("    sget-object v1, Landroid/graphics/Typeface;->DEFAULT:Landroid/graphics/Typeface;\n");
            }
            sb.append("    invoke-virtual {v0}, Landroid/app/AlertDialog;->getWindow()Landroid/view/Window;\n");
            sb.append("    move-result-object v2\n");
            sb.append("    invoke-virtual {v2}, Landroid/view/Window;->getDecorView()Landroid/view/View;\n");
            sb.append("    move-result-object v2\n");
            String fwType = ps != null ? ps.fontWalkDesc : OverlayFontWalkSmali.fontWalkType(classDescriptor);
            sb.append("    invoke-static {v2, v1}, ").append(fwType).append("->applyAll(Landroid/view/View;Landroid/graphics/Typeface;)V\n");
        }
        if (useDrag) {
            sb.append("    invoke-virtual {v0}, Landroid/app/AlertDialog;->getWindow()Landroid/view/Window;\n");
            sb.append("    move-result-object v1\n");
            sb.append("    if-eqz v1, :mp_drag_skip\n");
            sb.append("    invoke-virtual {v1}, Landroid/view/Window;->getDecorView()Landroid/view/View;\n");
            sb.append("    move-result-object v2\n");
            sb.append("    if-eqz v2, :mp_drag_skip\n");
            sb.append("    new-instance v3, ").append(dragListener).append("\n");
            sb.append("    invoke-direct {v3, v1}, ").append(dragListener).append("-><init>(Landroid/view/Window;)V\n");
            sb.append("    invoke-virtual {v2, v3}, Landroid/view/View;->setOnTouchListener(Landroid/view/View$OnTouchListener;)V\n");
            sb.append("    :mp_drag_skip\n");
        }
        if (useBg) {
            sb.append("    invoke-virtual {v0}, Landroid/app/AlertDialog;->getWindow()Landroid/view/Window;\n");
            sb.append("    move-result-object v0\n");
            sb.append("    invoke-virtual {v0, v4}, Landroid/view/Window;->setBackgroundDrawable(Landroid/graphics/drawable/Drawable;)V\n");
            sb.append("    invoke-virtual {v0}, Landroid/view/Window;->getAttributes()Landroid/view/WindowManager$LayoutParams;\n");
            sb.append("    move-result-object v1\n");
            sb.append("    const/4 v2, -0x2\n");
            sb.append("    iput v2, v1, Landroid/view/WindowManager$LayoutParams;->width:I\n");
            sb.append("    iput v2, v1, Landroid/view/WindowManager$LayoutParams;->height:I\n");
            sb.append("    invoke-virtual {v0, v1}, Landroid/view/Window;->setAttributes(Landroid/view/WindowManager$LayoutParams;)V\n");
        }
        if (useAnim) {
            sb.append("    invoke-static {}, Landroid/os/Looper;->getMainLooper()Landroid/os/Looper;\n");
            sb.append("    move-result-object v1\n");
            sb.append("    new-instance v5, Landroid/os/Handler;\n");
            sb.append("    invoke-direct {v5, v1}, Landroid/os/Handler;-><init>(Landroid/os/Looper;)V\n");
            int[] animColors = OverlayAnimColors.dialogAnimColors(opts);
            OverlayAnimColors.appendAnimColors(sb, animColors, 2, 1, 3);
            sb.append("    const v0, 0x").append(Integer.toHexString(Math.max(100, opts.animSpeedMs))).append("\n");
            sb.append("    const v3, 0x").append(Integer.toHexString(Float.floatToRawIntBits(borderDp))).append("\n");
            sb.append("    invoke-virtual {p0}, Landroid/content/Context;->getResources()Landroid/content/res/Resources;\n");
            sb.append("    move-result-object v2\n");
            sb.append("    invoke-virtual {v2}, Landroid/content/res/Resources;->getDisplayMetrics()Landroid/util/DisplayMetrics;\n");
            sb.append("    move-result-object v2\n");
            sb.append("    const/4 v0, 0x1\n");
            sb.append("    invoke-static {v0, v3, v2}, Landroid/util/TypedValue;->applyDimension(IFLandroid/util/DisplayMetrics;)F\n");
            sb.append("    move-result v3\n");
            sb.append("    float-to-int v3, v3\n");
            sb.append("    const v0, 0x").append(Integer.toHexString(Math.max(100, opts.animSpeedMs))).append("\n");
            sb.append("    new-instance v2, ").append(blinkListener).append("\n");
            sb.append("    invoke-direct {v2, v4, v5, v1}, ").append(blinkListener).append("-><init>(Landroid/graphics/drawable/GradientDrawable;Landroid/os/Handler;[I)V\n");
            sb.append("    const v0, 0x").append(Integer.toHexString(Math.max(100, opts.animSpeedMs))).append("\n");
            sb.append("    iput v0, v2, ").append(blinkListener).append("->ms:I\n");
            sb.append("    iput v3, v2, ").append(blinkListener).append("->w:I\n");
            sb.append("    const-wide v0, 0x").append(Long.toHexString(Math.max(100, opts.animSpeedMs))).append("L\n");
            sb.append("    invoke-virtual {v5, v2, v0, v1}, Landroid/os/Handler;->postDelayed(Ljava/lang/Runnable;J)Z\n");
            sb.append("    move-result v0\n");
        }
        sb.append("    return-void\n");
        sb.append(".end method\n");
        return sb.toString();
    }
}
