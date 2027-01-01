package io.github.abdurazaaqmohammed.domain.apk;

import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions.AdvWidget;
import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions.DialogOptions;

import java.util.ArrayList;
import java.util.List;

/** Animation color helpers moved out of OverlayInjectorUtil.java (SE.md card 2 rows 1-10). */
public class OverlayAnimColors {

    /** Moved from OverlayInjectorUtil.java:977-982. */
    public static String orientationName(int orientation) {
        if (orientation == 1) return "LEFT_RIGHT";
        if (orientation == 2) return "TL_BR";
        if (orientation == 3) return "BL_TR";
        return "TOP_BOTTOM";
    }

    /** Moved from OverlayInjectorUtil.java:984-990. */
    public static int[] rainbowColors() {
        int[] out = new int[12];
        for (int i = 0; i < out.length; i++) {
            out[i] = hsvToArgb((i * 30) % 360, 1f, 1f);
        }
        return out;
    }

    /** Moved from OverlayInjectorUtil.java:992-1001. */
    public static int[] dialogAnimColors(DialogOptions opts) {
        if (opts.rainbowAnim) return rainbowColors();
        List<Integer> all = new ArrayList<>();
        all.add(opts.animColorA != -1 ? opts.animColorA : 0xFFFFFFFF);
        all.add(opts.animColorB != -1 ? opts.animColorB : 0xFF000000);
        if (opts.animExtraColors != null) all.addAll(opts.animExtraColors);
        int[] out = new int[all.size()];
        for (int i = 0; i < out.length; i++) out[i] = all.get(i);
        return out;
    }

    /** Moved from OverlayInjectorUtil.java:1003-1012. */
    public static int[] buttonAnimColors(DialogOptions opts, int borderColor) {
        if (opts.rainbowAnim) return rainbowColors();
        List<Integer> all = new ArrayList<>();
        all.add(opts.animColorA != -1 ? opts.animColorA : borderColor);
        all.add(opts.animColorB != -1 ? opts.animColorB : 0xFF000000);
        if (opts.animExtraColors != null) all.addAll(opts.animExtraColors);
        int[] out = new int[all.size()];
        for (int i = 0; i < out.length; i++) out[i] = all.get(i);
        return out;
    }

    /** Moved from OverlayInjectorUtil.java:1014-1021. */
    public static int[] widgetWaveColors(AdvWidget w) {
        if (w.btnAnimColors != null && !w.btnAnimColors.isEmpty()) {
            int[] out = new int[w.btnAnimColors.size()];
            for (int i = 0; i < out.length; i++) out[i] = w.btnAnimColors.get(i);
            return out;
        }
        return new int[]{0xFF0000FF, 0xFFFF0000};
    }

    /** Moved from OverlayInjectorUtil.java:1023-1043. */
    public static int hsvToArgb(float hue, float sat, float val) {
        float h = ((hue % 360) + 360) % 360 / 60f;
        int i = (int) Math.floor(h) % 6;
        float f = h - (float) Math.floor(h);
        float p = val * (1 - sat);
        float q = val * (1 - f * sat);
        float t = val * (1 - (1 - f) * sat);
        float r;
        float g;
        float b;
        switch (i) {
            case 0: r = val; g = t; b = p; break;
            case 1: r = q; g = val; b = p; break;
            case 2: r = p; g = val; b = t; break;
            case 3: r = p; g = q; b = val; break;
            case 4: r = t; g = p; b = val; break;
            default: r = val; g = p; b = q; break;
        }
        return 0xFF000000 | ((int) (r * 255 + 0.5f) << 16)
                | ((int) (g * 255 + 0.5f) << 8) | (int) (b * 255 + 0.5f);
    }

    /** Moved from OverlayInjectorUtil.java:1045-1057. */
    public static void appendConstInt(StringBuilder sb, int reg, int value) {
        if (value >= -8 && value <= 7) {
            sb.append("    const/4 v").append(reg).append(", ");
            if (value < 0) sb.append("-0x").append(Integer.toHexString(-value)).append("\n");
            else sb.append("0x").append(Integer.toHexString(value)).append("\n");
        } else if (value >= -32768 && value <= 32767) {
            sb.append("    const/16 v").append(reg).append(", 0x")
                    .append(Integer.toHexString(value & 0xFFFF)).append("\n");
        } else {
            sb.append("    const v").append(reg).append(", 0x")
                    .append(Integer.toHexString(value)).append("\n");
        }
    }

    /** Moved from OverlayInjectorUtil.java:1059-1067. */
    public static void appendAnimColors(StringBuilder sb, int[] colors, int arrayReg, int tmpReg, int idxReg) {
        appendConstInt(sb, arrayReg, colors.length);
        sb.append("    new-array v").append(tmpReg).append(", v").append(arrayReg).append(", [I\n");
        for (int i = 0; i < colors.length; i++) {
            sb.append("    const v").append(arrayReg).append(", 0x").append(Integer.toHexString(colors[i])).append("\n");
            appendConstInt(sb, idxReg, i);
            sb.append("    aput v").append(arrayReg).append(", v").append(tmpReg).append(", v").append(idxReg).append("\n");
        }
    }

    /** Moved from OverlayInjectorUtil.java:1069-1074. */
    public static String colorHex(int color) {
        if (((color >> 24) & 0xFF) == 0xFF) {
            return String.format("#%06X", color & 0xFFFFFF);
        }
        return String.format("#%08X", color);
    }

    /** Moved from OverlayInjectorUtil.java:1076-1079. */
    public static String fontWrap(String text, int color) {
        if (text == null) text = "";
        return "<font color=\"" + colorHex(color) + "\">" + text + "</font>";
    }
}
