package io.github.abdurazaaqmohammed.domain.apk;

import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions.DialogOptions;

/** Font-walk smali builder split out of OverlayMediaSmali.java (SE.md rows 9-10 split). */
public class OverlayFontWalkSmali {

    /** Moved from OverlayMediaSmali.java (SE.md rows 9-10 split). */
    public static String fontWalkType(String classDescriptor) {
        return classDescriptor.substring(0, classDescriptor.length() - 1) + "$mpFontWalk;";
    }

    /** Moved from OverlayMediaSmali.java (SE.md rows 9-10 split). */
    public static boolean needsFontWalk(DialogOptions opts) {
        if (opts == null || opts.advanced) return false;
        return (opts.dlgFont != null && !opts.dlgFont.isEmpty())
                || (opts.dlgFontPath != null && !opts.dlgFontPath.isEmpty());
    }

    /** Moved from OverlayMediaSmali.java (SE.md rows 9-10 split). */
    public static String fontWalkSmali(String walkType) {
        return ".class public " + walkType + "\n" +
                ".super Ljava/lang/Object;\n" +
                ".source \"mpFontWalk.java\"\n\n" +
                ".method public constructor <init>()V\n" +
                "    .locals 0\n" +
                "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n" +
                "    return-void\n" +
                ".end method\n\n" +
                ".method public static applyAll(Landroid/view/View;Landroid/graphics/Typeface;)V\n" +
                "    .locals 3\n" +
                "    instance-of v0, p0, Landroid/widget/TextView;\n" +
                "    if-eqz v0, :mp_fw_kids\n" +
                "    check-cast p0, Landroid/widget/TextView;\n" +
                "    invoke-virtual {p0, p1}, Landroid/widget/TextView;->setTypeface(Landroid/graphics/Typeface;)V\n" +
                "    return-void\n" +
                "    :mp_fw_kids\n" +
                "    instance-of v0, p0, Landroid/view/ViewGroup;\n" +
                "    if-eqz v0, :mp_fw_end\n" +
                "    check-cast p0, Landroid/view/ViewGroup;\n" +
                "    invoke-virtual {p0}, Landroid/view/ViewGroup;->getChildCount()I\n" +
                "    move-result v0\n" +
                "    const/4 v1, 0x0\n" +
                "    :mp_fw_loop\n" +
                "    if-ge v1, v0, :mp_fw_end\n" +
                "    invoke-virtual {p0, v1}, Landroid/view/ViewGroup;->getChildAt(I)Landroid/view/View;\n" +
                "    move-result-object v2\n" +
                "    if-eqz v2, :mp_fw_next\n" +
                "    invoke-static {v2, p1}, " + walkType + "->applyAll(Landroid/view/View;Landroid/graphics/Typeface;)V\n" +
                "    :mp_fw_next\n" +
                "    add-int/lit8 v1, v1, 0x1\n" +
                "    goto :mp_fw_loop\n" +
                "    :mp_fw_end\n" +
                "    return-void\n" +
                ".end method\n";
    }
}