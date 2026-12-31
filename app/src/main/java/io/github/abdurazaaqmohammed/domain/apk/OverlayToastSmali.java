package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Toast smali emission.
 * Moved verbatim from feature/apk/OverlayInjectorUtil.java:581-595 (SE-1b-i row 19),
 * :597-599 (row 20), :601-610 (row 21), :612-622 (row 22),
 * :624-640 (row 23), :642-651 (row 24).
 */
public class OverlayToastSmali {

    public static String buildToastSmali(boolean longDuration, int gravity, int xOffset, int yOffset) {
        StringBuilder sb = new StringBuilder();
        sb.append("    const/4 v2, 0x").append(longDuration ? "1" : "0").append("\n");
        sb.append("    invoke-static {p0, v1, v2}, Landroid/widget/Toast;->makeText(Landroid/content/Context;Ljava/lang/CharSequence;I)Landroid/widget/Toast;\n");
        sb.append("    move-result-object v0\n");
        if (gravity >= 0) {
            sb.append("    const/16 v1, 0x").append(Integer.toHexString(gravity)).append("\n");
            sb.append("    const/16 v2, 0x").append(Integer.toHexString(xOffset & 0xFFFF)).append("\n");
            sb.append("    const/16 v3, 0x").append(Integer.toHexString(yOffset & 0xFFFF)).append("\n");
            sb.append("    invoke-virtual {v0, v1, v2, v3}, Landroid/widget/Toast;->setGravity(III)V\n");
        }
        sb.append("    invoke-virtual {v0}, Landroid/widget/Toast;->show()V\n");
        sb.append("    return-void\n");
        return sb.toString();
    }

    public static String toastHelperSmali(OverlayOptions.ToastOptions opts) {
        return toastHelperSmali(opts, null, OverlayOptions.TOAST_HELPER);
    }

    public static String toastHelperSmali(OverlayOptions.ToastOptions opts, OverlayProtect.ProtectSpec ps, String methodName) {
        String header = ps != null
                ? ".method public static " + methodName + "(Landroid/content/Context;)V\n"
                : ".method private " + methodName + "()V\n";
        return header +
                "    .locals 5\n" +
                OverlaySmaliText.loadTextSmali(opts.message == null ? "" : opts.message, opts.base64, opts.html, 1, 2, ps) +
                buildToastSmali(opts.longDuration, opts.gravity, opts.xOffset, opts.yOffset) +
                ".end method\n";
    }

    public static void appendDpToPx(StringBuilder sb, int dpFloatBits, int valueReg, int metricsReg, int unitReg) {
        sb.append("    invoke-virtual {p0}, Landroid/content/Context;->getResources()Landroid/content/res/Resources;\n");
        sb.append("    move-result-object v").append(unitReg).append("\n");
        sb.append("    invoke-virtual {v").append(unitReg).append("}, Landroid/content/res/Resources;->getDisplayMetrics()Landroid/util/DisplayMetrics;\n");
        sb.append("    move-result-object v").append(metricsReg).append("\n");
        sb.append("    const/4 v").append(unitReg).append(", 0x1\n");
        sb.append("    const v").append(valueReg).append(", 0x").append(Integer.toHexString(dpFloatBits)).append("\n");
        sb.append("    invoke-static {v").append(unitReg).append(", v").append(valueReg).append(", v").append(metricsReg)
                .append("}, Landroid/util/TypedValue;->applyDimension(IFLandroid/util/DisplayMetrics;)F\n");
        sb.append("    move-result v").append(valueReg).append("\n");
    }

    public static String waveCreateSmali(OverlayOptions.DialogOptions opts, String waveRgb, int tmpReg) {
        int bg = opts.bgEnabled ? opts.bgColor1 : 0;
        float borderDp = opts.borderWidthDp > 0 ? opts.borderWidthDp : 2f;
        StringBuilder sb = new StringBuilder();
        appendDpToPx(sb, Float.floatToRawIntBits(opts.cornerRadiusDp), 2, 3, 1);
        sb.append("    move v").append(tmpReg).append(", v2\n");
        appendDpToPx(sb, Float.floatToRawIntBits(borderDp), 2, 3, 1);
        sb.append("    move v3, v2\n");
        sb.append("    move v2, v").append(tmpReg).append("\n");
        sb.append("    const v1, 0x").append(Integer.toHexString(bg)).append("\n");
        sb.append("    new-instance v4, ").append(waveRgb).append("\n");
        sb.append("    invoke-direct {v4, v1, v2, v3}, ").append(waveRgb).append("-><init>(IFF)V\n");
        sb.append("    const-wide v1, 0x").append(Long.toHexString(Math.max(100, opts.animSpeedMs))).append("L\n");
        sb.append("    iput-wide v1, v4, ").append(waveRgb).append("->durationMs:J\n");
        sb.append(waveColorsSmali(waveRgb, OverlayAnimColors.dialogAnimColors(opts), opts.rainbowAnim));
        return sb.toString();
    }

    public static String waveColorsSmali(String waveRgb, int[] colors, boolean rainbow) {
        StringBuilder sb = new StringBuilder();
        if (!rainbow) {
            OverlayAnimColors.appendAnimColors(sb, colors, 1, 3, 2);
            sb.append("    iput-object v3, v4, ").append(waveRgb).append("->colors:[I\n");
        }
        sb.append("    const/4 v1, 0x").append(rainbow ? "1" : "0").append("\n");
        sb.append("    iput-boolean v1, v4, ").append(waveRgb).append("->rainbow:Z\n");
        return sb.toString();
    }
}
