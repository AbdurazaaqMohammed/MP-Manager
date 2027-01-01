package io.github.abdurazaaqmohammed.domain.apk;

import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions.AdvWidget;
import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions.DialogOptions;
import io.github.abdurazaaqmohammed.domain.apk.OverlayProtect.ProtectSpec;

import java.util.Map;

/** Advanced widget smali builder moved out of OverlayInjectorUtil.java (SE.md card 2 rows 16-21). */
public class OverlayAdvancedSmali {

    /** Moved from OverlayInjectorUtil.java:1225-1330. */
    public static String advancedViewSmali(DialogOptions opts, String urlViewListener, String dismissListener,
                                      String blinkListener, Map<String, String> fontAssets,
                                      String waveRgb) {
        return advancedViewSmali(opts, urlViewListener, dismissListener, blinkListener, fontAssets, waveRgb, null);
    }

    /** Moved from OverlayInjectorUtil.java:1225-1330. */
    public static String advancedViewSmali(DialogOptions opts, String urlViewListener, String dismissListener,
                                      String blinkListener, Map<String, String> fontAssets,
                                      String waveRgb, String videoHelper) {
        return advancedViewSmali(opts, urlViewListener, dismissListener, blinkListener, fontAssets, waveRgb, videoHelper, null);
    }

    /** Moved from OverlayInjectorUtil.java:1225-1330. */
    public static String advancedViewSmali(DialogOptions opts, String urlViewListener, String dismissListener,
                                      String blinkListener, Map<String, String> fontAssets,
                                      String waveRgb, String videoHelper, ProtectSpec ps) {
        StringBuilder sb = new StringBuilder();
        sb.append("    new-instance v6, Landroid/widget/FrameLayout;\n");
        sb.append("    invoke-direct {v6, p0}, Landroid/widget/FrameLayout;-><init>(Landroid/content/Context;)V\n");
        sb.append("    invoke-virtual {p0}, Landroid/content/Context;->getResources()Landroid/content/res/Resources;\n");
        sb.append("    move-result-object v5\n");
        sb.append("    invoke-virtual {v5}, Landroid/content/res/Resources;->getDisplayMetrics()Landroid/util/DisplayMetrics;\n");
        sb.append("    move-result-object v5\n");
        if (OverlayPatchModel.hasVideo(opts) && videoHelper != null) {
            sb.append(OverlaySmaliText.loadStringSmali(ps, ps != null ? ps.videoAssetName : OverlayOptions.VIDEO_ASSET_NAME, 1, 2));
            sb.append("    invoke-static {p0, v1}, ").append(videoHelper).append("->create(Landroid/content/Context;Ljava/lang/String;)Landroid/view/View;\n");
            sb.append("    move-result-object v2\n");
            sb.append("    new-instance v3, Landroid/widget/FrameLayout$LayoutParams;\n");
            sb.append("    const/4 v1, -0x1\n");
            sb.append("    const/4 v7, -0x2\n");
            sb.append("    invoke-direct {v3, v1, v7}, Landroid/widget/FrameLayout$LayoutParams;-><init>(II)V\n");
            sb.append("    invoke-virtual {v6, v2, v3}, Landroid/widget/FrameLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V\n");
        }
        int label = 0;
        if (opts.widgets != null) {
            for (AdvWidget w : opts.widgets) {
                if (w == null || w.kind == null) continue;
                if (w.kind.equals("image")) {
                    if (w.imageB64 == null || w.imageB64.isEmpty()) continue;
                    sb.append("    const-string v1, \"").append(w.imageB64).append("\"\n");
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
                    appendChildSmali(sb, w, 2);
                } else if (w.kind.equals("button")) {
                    String text = w.text == null ? "" : w.text;
                    sb.append(OverlaySmaliText.loadTextSmali(text, opts.base64, opts.html, 1, 2, ps));
                    sb.append("    move-object v3, v1\n");
                    sb.append("    new-instance v2, Landroid/widget/Button;\n");
                    sb.append("    invoke-direct {v2, p0}, Landroid/widget/Button;-><init>(Landroid/content/Context;)V\n");
                    sb.append("    invoke-virtual {v2, v3}, Landroid/widget/Button;->setText(Ljava/lang/CharSequence;)V\n");
                    if (w.textColor != 0) {
                        sb.append("    const v3, 0x").append(Integer.toHexString(w.textColor)).append("\n");
                        sb.append("    invoke-virtual {v2, v3}, Landroid/widget/Button;->setTextColor(I)V\n");
                    }
                    if (w.textSizeSp > 0) {
                        sb.append("    const/4 v1, 0x2\n");
                        sb.append("    const v3, 0x").append(Integer.toHexString(Float.floatToRawIntBits(w.textSizeSp))).append("\n");
                        sb.append("    invoke-virtual {v2, v1, v3}, Landroid/widget/Button;->setTextSize(IF)V\n");
                    }
                    sb.append(widgetTypefaceSmali(w, opts, label++, fontAssets, ps));
                    sb.append(buttonDecorSmali(w, opts, blinkListener, waveRgb, label++));
                    if (w.url != null && !w.url.trim().isEmpty() && urlViewListener != null) {
                        sb.append(OverlaySmaliText.loadStringSmali(ps, w.url.trim(), 1, 3));
                        sb.append("    new-instance v3, ").append(urlViewListener).append("\n");
                        sb.append("    invoke-direct {v3, p0, v1}, ").append(urlViewListener).append("-><init>(Landroid/content/Context;Ljava/lang/String;)V\n");
                    } else if (dismissListener != null) {
                        sb.append("    new-instance v3, ").append(dismissListener).append("\n");
                        sb.append("    invoke-direct {v3}, ").append(dismissListener).append("-><init>()V\n");
                    } else {
                        sb.append("    const/4 v3, 0x0\n");
                    }
                    sb.append("    invoke-virtual {v2, v3}, Landroid/widget/Button;->setOnClickListener(Landroid/view/View$OnClickListener;)V\n");
                    appendChildSmali(sb, w, 2);
                } else {
                    String text = w.text == null ? "" : w.text;
                    sb.append(OverlaySmaliText.loadTextSmali(text, opts.base64, opts.html, 3, 1, ps));
                    sb.append("    new-instance v2, Landroid/widget/TextView;\n");
                    sb.append("    invoke-direct {v2, p0}, Landroid/widget/TextView;-><init>(Landroid/content/Context;)V\n");
                    sb.append("    invoke-virtual {v2, v3}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V\n");
                    if (w.textColor != 0) {
                        sb.append("    const v3, 0x").append(Integer.toHexString(w.textColor)).append("\n");
                        sb.append("    invoke-virtual {v2, v3}, Landroid/widget/TextView;->setTextColor(I)V\n");
                    }
                    if (w.textSizeSp > 0) {
                        sb.append("    const/4 v1, 0x2\n");
                        sb.append("    const v3, 0x").append(Integer.toHexString(Float.floatToRawIntBits(w.textSizeSp))).append("\n");
                        sb.append("    invoke-virtual {v2, v1, v3}, Landroid/widget/TextView;->setTextSize(IF)V\n");
                    }
                    sb.append(widgetTypefaceSmali(w, opts, label++, fontAssets, ps));
                    appendChildSmali(sb, w, 2);
                }
            }
        }
        sb.append("    invoke-virtual {v0, v6}, Landroid/app/AlertDialog$Builder;->setView(Landroid/view/View;)Landroid/app/AlertDialog$Builder;\n");
        sb.append("    move-result-object v0\n");
        return sb.toString();
    }

    /** Moved from OverlayInjectorUtil.java:1332-1347. */
    public static String effectiveFont(AdvWidget w, DialogOptions opts) {
        if (w.font != null && !w.font.isEmpty()) return w.font;
        if (opts != null && opts.dlgFont != null && !opts.dlgFont.isEmpty()) return opts.dlgFont;
        return "";
    }

    /** Moved from OverlayInjectorUtil.java:1332-1347. */
    public static String effectiveFontPath(AdvWidget w, DialogOptions opts) {
        if (w.fontPath != null && !w.fontPath.isEmpty()) return w.fontPath;
        if (opts != null && opts.dlgFontPath != null && !opts.dlgFontPath.isEmpty()) return opts.dlgFontPath;
        return "";
    }

    /** Moved from OverlayInjectorUtil.java:1332-1347. */
    public static String fontAssetName(String path, Map<String, String> fontAssets) {
        if (path == null || path.isEmpty() || fontAssets == null) return null;
        return fontAssets.get(path);
    }

    /** Moved from OverlayInjectorUtil.java:1349-1379. */
    public static String widgetTypefaceSmali(AdvWidget w, DialogOptions opts, int labelIdx,
                                              Map<String, String> fontAssets, ProtectSpec ps) {
        String font = effectiveFont(w, opts);
        String asset = fontAssetName(effectiveFontPath(w, opts), fontAssets);
        if (asset == null && font.isEmpty() && w.fontStyle == 0) return "";
        StringBuilder sb = new StringBuilder();
        if (asset != null) {
            sb.append(OverlaySmaliText.loadStringSmali(ps, asset, 3, 1));
            sb.append("    invoke-virtual {p0}, Landroid/content/Context;->getAssets()Landroid/content/res/AssetManager;\n");
            sb.append("    move-result-object v1\n");
            sb.append("    invoke-static {v1, v3}, Landroid/graphics/Typeface;->createFromAsset(Landroid/content/res/AssetManager;Ljava/lang/String;)Landroid/graphics/Typeface;\n");
            sb.append("    move-result-object v1\n");
            sb.append("    if-nez v1, :mptf_ok_").append(labelIdx).append("\n");
            sb.append("    sget-object v1, Landroid/graphics/Typeface;->DEFAULT:Landroid/graphics/Typeface;\n");
            sb.append("    :mptf_ok_").append(labelIdx).append("\n");
        } else if (!font.isEmpty()) {
            sb.append(OverlaySmaliText.loadStringSmali(ps, font, 1, 3));
            sb.append("    const/4 v3, 0x0\n");
            sb.append("    invoke-static {v1, v3}, Landroid/graphics/Typeface;->create(Ljava/lang/String;I)Landroid/graphics/Typeface;\n");
            sb.append("    move-result-object v1\n");
        } else {
            sb.append("    sget-object v1, Landroid/graphics/Typeface;->DEFAULT:Landroid/graphics/Typeface;\n");
        }
        if (w.fontStyle != 0) {
            sb.append("    const/4 v3, ").append(w.fontStyle).append("\n");
            sb.append("    invoke-virtual {v2, v1, v3}, Landroid/widget/TextView;->setTypeface(Landroid/graphics/Typeface;I)V\n");
        } else {
            sb.append("    invoke-virtual {v2, v1}, Landroid/widget/TextView;->setTypeface(Landroid/graphics/Typeface;)V\n");
        }
        return sb.toString();
    }

    /** Moved from OverlayInjectorUtil.java:1381-1471. */
    public static String buttonDecorSmali(AdvWidget w, DialogOptions opts, String blinkListener,
                                           String waveRgb, int labelIdx) {
        boolean hasBg = w.btnBg != 0;
        boolean hasGrad = hasBg && w.btnBg2 != 0;
        boolean hasRadius = w.btnCornerRadiusDp > 0;
        boolean hasBorder = w.btnBorderWidthDp > 0;
        boolean hasPadding = w.btnPaddingDp > 0;
        boolean wave = w.btnAnim && waveRgb != null;
        boolean anim = w.btnAnim && blinkListener != null && !wave;
        if (!hasBg && !hasGrad && !hasRadius && !hasBorder && !hasPadding && !anim && !wave) return "";
        float borderDp = w.btnBorderWidthDp > 0 ? w.btnBorderWidthDp : 2f;
        int borderColor = w.btnBorderColor != -1 ? w.btnBorderColor
                : (hasBg ? w.btnBg : 0xFFFFFFFF);
        StringBuilder sb = new StringBuilder();
        if (wave) {
            sb.append("    move-object v7, v2\n");
            OverlayToastSmali.appendDpToPx(sb, Float.floatToRawIntBits(w.btnCornerRadiusDp), 2, 3, 1);
            OverlayToastSmali.appendDpToPx(sb, Float.floatToRawIntBits(borderDp), 3, 5, 1);
            sb.append("    const v1, 0x").append(Integer.toHexString(w.btnBg)).append("\n");
            sb.append("    new-instance v4, ").append(waveRgb).append("\n");
            sb.append("    invoke-direct {v4, v1, v2, v3}, ").append(waveRgb).append("-><init>(IFF)V\n");
            sb.append("    const-wide v1, 0x").append(Long.toHexString(w.btnAnimSpeedMs > 0 ? w.btnAnimSpeedMs : 2500)).append("L\n");
            sb.append("    iput-wide v1, v4, ").append(waveRgb).append("->durationMs:J\n");
            sb.append(OverlayToastSmali.waveColorsSmali(waveRgb, OverlayAnimColors.widgetWaveColors(w), w.btnAnimRainbow));
            sb.append("    invoke-virtual {v7, v4}, Landroid/widget/Button;->setBackground(Landroid/graphics/drawable/Drawable;)V\n");
            if (hasPadding) {
                OverlayToastSmali.appendDpToPx(sb, Float.floatToRawIntBits((float) w.btnPaddingDp), 3, 5, 1);
                sb.append("    float-to-int v3, v3\n");
                sb.append("    invoke-virtual {v7, v3, v3, v3, v3}, Landroid/widget/Button;->setPadding(IIII)V\n");
            }
            sb.append("    move-object v2, v7\n");
            return sb.toString();
        }
        sb.append("    new-instance v4, Landroid/graphics/drawable/GradientDrawable;\n");
        sb.append("    invoke-direct {v4}, Landroid/graphics/drawable/GradientDrawable;-><init>()V\n");
        if (hasGrad) {
            sb.append("    const/4 v3, 0x2\n");
            sb.append("    new-array v1, v3, [I\n");
            sb.append("    const v3, 0x").append(Integer.toHexString(w.btnBg)).append("\n");
            sb.append("    const/4 v7, 0x0\n");
            sb.append("    aput v3, v1, v7\n");
            sb.append("    const v3, 0x").append(Integer.toHexString(w.btnBg2)).append("\n");
            sb.append("    const/4 v7, 0x1\n");
            sb.append("    aput v3, v1, v7\n");
            sb.append("    sget-object v3, Landroid/graphics/drawable/GradientDrawable$Orientation;->TOP_BOTTOM:Landroid/graphics/drawable/GradientDrawable$Orientation;\n");
            sb.append("    invoke-virtual {v4, v3}, Landroid/graphics/drawable/GradientDrawable;->setOrientation(Landroid/graphics/drawable/GradientDrawable$Orientation;)V\n");
            sb.append("    invoke-virtual {v4, v1}, Landroid/graphics/drawable/GradientDrawable;->setColors([I)V\n");
        } else if (hasBg) {
            sb.append("    const v1, 0x").append(Integer.toHexString(w.btnBg)).append("\n");
            sb.append("    invoke-virtual {v4, v1}, Landroid/graphics/drawable/GradientDrawable;->setColor(I)V\n");
        } else {
            sb.append("    const v1, 0x0\n");
            sb.append("    invoke-virtual {v4, v1}, Landroid/graphics/drawable/GradientDrawable;->setColor(I)V\n");
        }
        if (hasRadius) {
            OverlayToastSmali.appendDpToPx(sb, Float.floatToRawIntBits(w.btnCornerRadiusDp), 3, 5, 1);
            sb.append("    invoke-virtual {v4, v3}, Landroid/graphics/drawable/GradientDrawable;->setCornerRadius(F)V\n");
        }
        if (hasBorder || anim) {
            OverlayToastSmali.appendDpToPx(sb, Float.floatToRawIntBits(borderDp), 3, 5, 1);
            sb.append("    float-to-int v3, v3\n");
            sb.append("    const v1, 0x").append(Integer.toHexString(borderColor)).append("\n");
            sb.append("    invoke-virtual {v4, v3, v1}, Landroid/graphics/drawable/GradientDrawable;->setStroke(II)V\n");
        }
        sb.append("    invoke-virtual {v2, v4}, Landroid/widget/Button;->setBackground(Landroid/graphics/drawable/Drawable;)V\n");
        if (hasPadding) {
            OverlayToastSmali.appendDpToPx(sb, Float.floatToRawIntBits((float) w.btnPaddingDp), 3, 5, 1);
            sb.append("    float-to-int v3, v3\n");
            sb.append("    invoke-virtual {v2, v3, v3, v3, v3}, Landroid/widget/Button;->setPadding(IIII)V\n");
        }
        if (anim) {
            int ms = Math.max(100, opts.animSpeedMs);
            int[] btnAnimColors = OverlayAnimColors.buttonAnimColors(opts, borderColor);
            OverlayAnimColors.appendAnimColors(sb, btnAnimColors, 1, 3, 7);
            sb.append("    invoke-static {}, Landroid/os/Looper;->getMainLooper()Landroid/os/Looper;\n");
            sb.append("    move-result-object v1\n");
            sb.append("    new-instance v7, Landroid/os/Handler;\n");
            sb.append("    invoke-direct {v7, v1}, Landroid/os/Handler;-><init>(Landroid/os/Looper;)V\n");
            sb.append("    new-instance v1, ").append(blinkListener).append("\n");
            sb.append("    invoke-direct {v1, v4, v7, v3}, ").append(blinkListener)
                    .append("-><init>(Landroid/graphics/drawable/GradientDrawable;Landroid/os/Handler;[I)V\n");
            sb.append("    const v3, 0x").append(Integer.toHexString(ms)).append("\n");
            sb.append("    iput v3, v1, ").append(blinkListener).append("->ms:I\n");
            OverlayToastSmali.appendDpToPx(sb, Float.floatToRawIntBits(borderDp), 4, 5, 3);
            sb.append("    float-to-int v4, v4\n");
            sb.append("    iput v4, v1, ").append(blinkListener).append("->w:I\n");
            sb.append("    const-wide v3, 0x").append(Long.toHexString(ms)).append("L\n");
            sb.append("    invoke-virtual {v7, v1, v3, v4}, Landroid/os/Handler;->postDelayed(Ljava/lang/Runnable;J)Z\n");
        }
        return sb.toString();
    }

    /** Moved from OverlayInjectorUtil.java:1473-1494. */
    public static void appendChildSmali(StringBuilder sb, AdvWidget w, int viewReg) {
        sb.append("    new-instance v3, Landroid/widget/FrameLayout$LayoutParams;\n");
        sb.append("    const/4 v1, -0x2\n");
        sb.append("    invoke-direct {v3, v1, v1}, Landroid/widget/FrameLayout$LayoutParams;-><init>(II)V\n");
        if (w.leftDp != 0) {
            sb.append("    const/4 v1, 0x1\n");
            sb.append("    const v7, 0x").append(Integer.toHexString(Float.floatToRawIntBits((float) w.leftDp))).append("\n");
            sb.append("    invoke-static {v1, v7, v5}, Landroid/util/TypedValue;->applyDimension(IFLandroid/util/DisplayMetrics;)F\n");
            sb.append("    move-result v7\n");
            sb.append("    float-to-int v7, v7\n");
            sb.append("    iput v7, v3, Landroid/view/ViewGroup$MarginLayoutParams;->leftMargin:I\n");
        }
        if (w.topDp != 0) {
            sb.append("    const/4 v1, 0x1\n");
            sb.append("    const v7, 0x").append(Integer.toHexString(Float.floatToRawIntBits((float) w.topDp))).append("\n");
            sb.append("    invoke-static {v1, v7, v5}, Landroid/util/TypedValue;->applyDimension(IFLandroid/util/DisplayMetrics;)F\n");
            sb.append("    move-result v7\n");
            sb.append("    float-to-int v7, v7\n");
            sb.append("    iput v7, v3, Landroid/view/ViewGroup$MarginLayoutParams;->topMargin:I\n");
        }
        sb.append("    invoke-virtual {v6, v").append(viewReg).append(", v3}, Landroid/widget/FrameLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V\n");
    }

    /** Moved from OverlayInjectorUtil.java:1496-1538. */
    public static String blinkSmali(String listenerType) {        return ".class public " + listenerType + "\n"
                + ".super Ljava/lang/Object;\n"
                + ".source \"mpBlink.java\"\n"
                + ".implements Ljava/lang/Runnable;\n"
                + "\n"
                + ".field private bg:Landroid/graphics/drawable/GradientDrawable;\n"
                + ".field private h:Landroid/os/Handler;\n"
                + ".field private colors:[I\n"
                + ".field private idx:I\n"
                + ".field public ms:I\n"
                + ".field public w:I\n"
                + "\n"
                + ".method public constructor <init>(Landroid/graphics/drawable/GradientDrawable;Landroid/os/Handler;[I)V\n"
                + "    .locals 1\n"
                + "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n"
                + "    iput-object p1, p0, " + listenerType + "->bg:Landroid/graphics/drawable/GradientDrawable;\n"
                + "    iput-object p2, p0, " + listenerType + "->h:Landroid/os/Handler;\n"
                + "    iput-object p3, p0, " + listenerType + "->colors:[I\n"
                + "    const/4 v0, 0x0\n"
                + "    iput v0, p0, " + listenerType + "->idx:I\n"
                + "    return-void\n"
                + ".end method\n"
                + "\n"
                + ".method public run()V\n"
                + "    .locals 4\n"
                + "    iget v0, p0, " + listenerType + "->idx:I\n"
                + "    iget-object v1, p0, " + listenerType + "->colors:[I\n"
                + "    array-length v2, v1\n"
                + "    rem-int v0, v0, v2\n"
                + "    aget v1, v1, v0\n"
                + "    add-int/lit8 v0, v0, 0x1\n"
                + "    iput v0, p0, " + listenerType + "->idx:I\n"
                + "    iget v0, p0, " + listenerType + "->w:I\n"
                + "    iget-object v2, p0, " + listenerType + "->bg:Landroid/graphics/drawable/GradientDrawable;\n"
                + "    invoke-virtual {v2, v0, v1}, Landroid/graphics/drawable/GradientDrawable;->setStroke(II)V\n"
                + "    iget-object v0, p0, " + listenerType + "->h:Landroid/os/Handler;\n"
                + "    iget v1, p0, " + listenerType + "->ms:I\n"
                + "    int-to-long v1, v1\n"
                + "    invoke-virtual {v0, p0, v1, v2}, Landroid/os/Handler;->postDelayed(Ljava/lang/Runnable;J)Z\n"
                + "    move-result v0\n"
                + "    return-void\n"
                + ".end method\n";
    }
}
