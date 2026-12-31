package io.github.abdurazaaqmohammed.domain.apk;

/** Wave smali builders moved out of OverlayInjectorUtil.java (SE.md card 3 rows 1-2). */
public class OverlayWaveSmali {

    /** Moved from OverlayInjectorUtil.java:1666-1878. */
    public static String waveRgbSmali(String rgbType, String tickType) {
        StringBuilder s = new StringBuilder();
        s.append(".class public ").append(rgbType).append("\n");
        s.append(".super Landroid/graphics/drawable/Drawable;\n");
        s.append(".source \"mpRgb.java\"\n\n");
        s.append(".field private backgroundPaint:Landroid/graphics/Paint;\n");
        s.append(".field private borderPaint:Landroid/graphics/Paint;\n");
        s.append(".field private rect:Landroid/graphics/RectF;\n");
        s.append(".field private shaderMatrix:Landroid/graphics/Matrix;\n");
        s.append(".field private cornerRadius:F\n");
        s.append(".field private borderWidth:F\n");
        s.append(".field private gradient:Landroid/graphics/LinearGradient;\n");
        s.append(".field private animator:Landroid/animation/ValueAnimator;\n");
        s.append(".field public offset:F\n");
        s.append(".field private period:F\n");
        s.append(".field private bgColor:I\n");
        s.append(".field public colors:[I\n");
        s.append(".field public rainbow:Z\n");
        s.append(".field public durationMs:J\n\n");
        s.append(".method public constructor <init>(IFF)V\n");
        s.append("    .locals 2\n");
        s.append("    invoke-direct {p0}, Landroid/graphics/drawable/Drawable;-><init>()V\n");
        s.append("    iput p1, p0, ").append(rgbType).append("->bgColor:I\n");
        s.append("    iput p2, p0, ").append(rgbType).append("->cornerRadius:F\n");
        s.append("    iput p3, p0, ").append(rgbType).append("->borderWidth:F\n");
        s.append("    new-instance v0, Landroid/graphics/Paint;\n");
        s.append("    const/4 v1, 0x1\n");
        s.append("    invoke-direct {v0, v1}, Landroid/graphics/Paint;-><init>(I)V\n");
        s.append("    iput-object v0, p0, ").append(rgbType).append("->backgroundPaint:Landroid/graphics/Paint;\n");
        s.append("    new-instance v0, Landroid/graphics/Paint;\n");
        s.append("    const/4 v1, 0x1\n");
        s.append("    invoke-direct {v0, v1}, Landroid/graphics/Paint;-><init>(I)V\n");
        s.append("    iput-object v0, p0, ").append(rgbType).append("->borderPaint:Landroid/graphics/Paint;\n");
        s.append("    iget-object v0, p0, ").append(rgbType).append("->backgroundPaint:Landroid/graphics/Paint;\n");
        s.append("    sget-object v1, Landroid/graphics/Paint$Style;->FILL:Landroid/graphics/Paint$Style;\n");
        s.append("    invoke-virtual {v0, v1}, Landroid/graphics/Paint;->setStyle(Landroid/graphics/Paint$Style;)V\n");
        s.append("    iget v1, p0, ").append(rgbType).append("->bgColor:I\n");
        s.append("    invoke-virtual {v0, v1}, Landroid/graphics/Paint;->setColor(I)V\n");
        s.append("    iget-object v0, p0, ").append(rgbType).append("->borderPaint:Landroid/graphics/Paint;\n");
        s.append("    sget-object v1, Landroid/graphics/Paint$Style;->STROKE:Landroid/graphics/Paint$Style;\n");
        s.append("    invoke-virtual {v0, v1}, Landroid/graphics/Paint;->setStyle(Landroid/graphics/Paint$Style;)V\n");
        s.append("    iget v1, p0, ").append(rgbType).append("->borderWidth:F\n");
        s.append("    invoke-virtual {v0, v1}, Landroid/graphics/Paint;->setStrokeWidth(F)V\n");
        s.append("    new-instance v0, Landroid/graphics/RectF;\n");
        s.append("    invoke-direct {v0}, Landroid/graphics/RectF;-><init>()V\n");
        s.append("    iput-object v0, p0, ").append(rgbType).append("->rect:Landroid/graphics/RectF;\n");
        s.append("    new-instance v0, Landroid/graphics/Matrix;\n");
        s.append("    invoke-direct {v0}, Landroid/graphics/Matrix;-><init>()V\n");
        s.append("    iput-object v0, p0, ").append(rgbType).append("->shaderMatrix:Landroid/graphics/Matrix;\n");
        s.append("    return-void\n");
        s.append(".end method\n\n");
        s.append(".method protected onBoundsChange(Landroid/graphics/Rect;)V\n");
        s.append("    .locals 9\n");
        s.append("    iget-object v0, p0, ").append(rgbType).append("->animator:Landroid/animation/ValueAnimator;\n");
        s.append("    if-eqz v0, :mp_rgb_new\n");
        s.append("    invoke-virtual {v0}, Landroid/animation/ValueAnimator;->cancel()V\n");
        s.append("    :mp_rgb_new\n");
        s.append("    invoke-virtual {p1}, Landroid/graphics/Rect;->width()I\n");
        s.append("    move-result v0\n");
        s.append("    int-to-float v0, v0\n");
        s.append("    const v1, 0x40000000\n");
        s.append("    mul-float v0, v0, v1\n");
        s.append("    iput v0, p0, ").append(rgbType).append("->period:F\n");
        s.append("    iget-boolean v1, p0, ").append(rgbType).append("->rainbow:Z\n");
        s.append("    if-eqz v1, :mp_rgb_custom\n");
        s.append("    :mp_rgb_seven\n");
        s.append("    const/4 v1, 0x7\n");
        s.append("    new-array v3, v1, [I\n");
        int[] waveColors = {0xFFFF0000, 0xFFFF00FF, 0xFF0000FF, 0xFF00FFFF, 0xFF00FF00, 0xFFFFFF00, 0xFFFF0000};
        for (int i = 0; i < waveColors.length; i++) {
            s.append("    const v1, 0x").append(Integer.toHexString(waveColors[i])).append("\n");
            OverlayAnimColors.appendConstInt(s, 2, i);
            s.append("    aput v1, v3, v2\n");
        }
        float[] wavePos = {0f, 0.16f, 0.33f, 0.5f, 0.66f, 0.83f, 1f};
        s.append("    const/4 v1, 0x7\n");
        s.append("    new-array v4, v1, [F\n");
        for (int i = 0; i < wavePos.length; i++) {
            s.append("    const v1, 0x").append(Integer.toHexString(Float.floatToRawIntBits(wavePos[i]))).append("\n");
            OverlayAnimColors.appendConstInt(s, 2, i);
            s.append("    aput v1, v4, v2\n");
        }
        s.append("    goto :mp_rgb_grad\n");
        s.append("    :mp_rgb_custom\n");
        s.append("    iget-object v3, p0, ").append(rgbType).append("->colors:[I\n");
        s.append("    if-eqz v3, :mp_rgb_seven\n");
        s.append("    array-length v5, v3\n");
        s.append("    const/4 v1, 0x2\n");
        s.append("    if-lt v5, v1, :mp_rgb_seven\n");
        s.append("    new-array v4, v5, [F\n");
        s.append("    add-int/lit8 v1, v5, -0x1\n");
        s.append("    int-to-float v1, v1\n");
        s.append("    const/4 v2, 0x0\n");
        s.append("    :mp_rgb_posloop\n");
        s.append("    if-ge v2, v5, :mp_rgb_posdone\n");
        s.append("    int-to-float v6, v2\n");
        s.append("    div-float v6, v6, v1\n");
        s.append("    aput v6, v4, v2\n");
        s.append("    add-int/lit8 v2, v2, 0x1\n");
        s.append("    goto :mp_rgb_posloop\n");
        s.append("    :mp_rgb_posdone\n");
        s.append("    goto :mp_rgb_grad\n");
        s.append("    :mp_rgb_grad\n");
        s.append("    move-object v6, v3\n");
        s.append("    move-object v7, v4\n");
        s.append("    new-instance v1, Landroid/graphics/LinearGradient;\n");
        s.append("    const/4 v2, 0x0\n");
        s.append("    const/4 v3, 0x0\n");
        s.append("    move v4, v0\n");
        s.append("    const/4 v5, 0x0\n");
        s.append("    sget-object v8, Landroid/graphics/Shader$TileMode;->REPEAT:Landroid/graphics/Shader$TileMode;\n");
        s.append("    invoke-direct/range {v1 .. v8}, Landroid/graphics/LinearGradient;-><init>(FFFF[I[FLandroid/graphics/Shader$TileMode;)V\n");
        s.append("    iput-object v1, p0, ").append(rgbType).append("->gradient:Landroid/graphics/LinearGradient;\n");
        s.append("    iget-object v2, p0, ").append(rgbType).append("->borderPaint:Landroid/graphics/Paint;\n");
        s.append("    invoke-virtual {v2, v1}, Landroid/graphics/Paint;->setShader(Landroid/graphics/Shader;)Landroid/graphics/Shader;\n");
        s.append("    const/4 v1, 0x2\n");
        s.append("    new-array v2, v1, [F\n");

        s.append("    const v1, 0x00000000\n");
        s.append("    const/4 v3, 0x0\n");
        s.append("    aput v1, v2, v3\n");

        s.append("    move v1, v0\n");
        s.append("    const/4 v3, 0x1\n");
        s.append("    aput v1, v2, v3\n");

        s.append("    invoke-static {v2}, Landroid/animation/ValueAnimator;->ofFloat([F)Landroid/animation/ValueAnimator;\n");
        s.append("    move-result-object v1\n");

        s.append("    iput-object v1, p0, ").append(rgbType).append("->animator:Landroid/animation/ValueAnimator;\n");
        s.append("    iget-wide v2, p0, ").append(rgbType).append("->durationMs:J\n");
        s.append("    invoke-virtual {v1, v2, v3}, Landroid/animation/ValueAnimator;->setDuration(J)Landroid/animation/ValueAnimator;\n");
        s.append("    const/4 v2, -0x1\n");
        s.append("    invoke-virtual {v1, v2}, Landroid/animation/ValueAnimator;->setRepeatCount(I)V\n");
        s.append("    new-instance v2, Landroid/view/animation/LinearInterpolator;\n");
        s.append("    invoke-direct {v2}, Landroid/view/animation/LinearInterpolator;-><init>()V\n");
        s.append("    invoke-virtual {v1, v2}, Landroid/animation/ValueAnimator;->setInterpolator(Landroid/animation/TimeInterpolator;)V\n");
        s.append("    new-instance v2, Ljava/lang/ref/WeakReference;\n");
        s.append("    invoke-direct {v2, p0}, Ljava/lang/ref/WeakReference;-><init>(Ljava/lang/Object;)V\n");
        s.append("    new-instance v3, ").append(tickType).append("\n");
        s.append("    invoke-direct {v3, v2}, ").append(tickType).append("-><init>(Ljava/lang/ref/WeakReference;)V\n");
        s.append("    invoke-virtual {v1, v3}, Landroid/animation/ValueAnimator;->addUpdateListener(Landroid/animation/ValueAnimator$AnimatorUpdateListener;)V\n");
        s.append("    invoke-virtual {v1}, Landroid/animation/ValueAnimator;->start()V\n");
        s.append("    return-void\n");
        s.append(".end method\n\n");
        s.append(".method public draw(Landroid/graphics/Canvas;)V\n");
        s.append("    .locals 5\n");
        s.append("    iget-object v0, p0, ").append(rgbType).append("->gradient:Landroid/graphics/LinearGradient;\n");
        s.append("    if-nez v0, :mp_rgb_draw\n");
        s.append("    return-void\n");
        s.append("    :mp_rgb_draw\n");
        s.append("    iget v1, p0, ").append(rgbType).append("->borderWidth:F\n");
        s.append("    const v2, 0x3f000000\n");
        s.append("    mul-float v1, v1, v2\n");
        s.append("    invoke-virtual {p0}, Landroid/graphics/drawable/Drawable;->getBounds()Landroid/graphics/Rect;\n");
        s.append("    move-result-object v2\n");
        s.append("    invoke-virtual {v2}, Landroid/graphics/Rect;->width()I\n");
        s.append("    move-result v3\n");
        s.append("    int-to-float v3, v3\n");
        s.append("    sub-float v3, v3, v1\n");
        s.append("    invoke-virtual {v2}, Landroid/graphics/Rect;->height()I\n");
        s.append("    move-result v4\n");
        s.append("    int-to-float v4, v4\n");
        s.append("    sub-float v4, v4, v1\n");
        s.append("    iget-object v2, p0, ").append(rgbType).append("->rect:Landroid/graphics/RectF;\n");
        s.append("    invoke-virtual {v2, v1, v1, v3, v4}, Landroid/graphics/RectF;->set(FFFF)V\n");
        s.append("    iget v3, p0, ").append(rgbType).append("->cornerRadius:F\n");
        s.append("    iget-object v4, p0, ").append(rgbType).append("->backgroundPaint:Landroid/graphics/Paint;\n");
        s.append("    invoke-virtual {p1, v2, v3, v3, v4}, Landroid/graphics/Canvas;->drawRoundRect(Landroid/graphics/RectF;FFLandroid/graphics/Paint;)V\n");
        s.append("    iget-object v4, p0, ").append(rgbType).append("->shaderMatrix:Landroid/graphics/Matrix;\n");
        s.append("    iget v3, p0, ").append(rgbType).append("->offset:F\n");
        s.append("    neg-float v3, v3\n");
        s.append("    const/4 v2, 0x0\n");
        s.append("    invoke-virtual {v4, v3, v2}, Landroid/graphics/Matrix;->setTranslate(FF)V\n");
        s.append("    invoke-virtual {v0, v4}, Landroid/graphics/LinearGradient;->setLocalMatrix(Landroid/graphics/Matrix;)V\n");
        s.append("    iget-object v2, p0, ").append(rgbType).append("->borderPaint:Landroid/graphics/Paint;\n");
        s.append("    invoke-virtual {v2, v0}, Landroid/graphics/Paint;->setShader(Landroid/graphics/Shader;)Landroid/graphics/Shader;\n");
        s.append("    iget v3, p0, ").append(rgbType).append("->cornerRadius:F\n");
        s.append("    iget-object v4, p0, ").append(rgbType).append("->rect:Landroid/graphics/RectF;\n");
        s.append("    invoke-virtual {p1, v4, v3, v3, v2}, Landroid/graphics/Canvas;->drawRoundRect(Landroid/graphics/RectF;FFLandroid/graphics/Paint;)V\n");
        s.append("    return-void\n");
        s.append(".end method\n\n");
        s.append(".method public stopAnimation()V\n");
        s.append("    .locals 1\n");
        s.append("    iget-object v0, p0, ").append(rgbType).append("->animator:Landroid/animation/ValueAnimator;\n");
        s.append("    if-eqz v0, :mp_rgb_stop\n");
        s.append("    invoke-virtual {v0}, Landroid/animation/ValueAnimator;->cancel()V\n");
        s.append("    :mp_rgb_stop\n");
        s.append("    return-void\n");
        s.append(".end method\n\n");
        s.append(".method public setAlpha(I)V\n");
        s.append("    .locals 1\n");
        s.append("    iget-object v0, p0, ").append(rgbType).append("->backgroundPaint:Landroid/graphics/Paint;\n");
        s.append("    invoke-virtual {v0, p1}, Landroid/graphics/Paint;->setAlpha(I)V\n");
        s.append("    iget-object v0, p0, ").append(rgbType).append("->borderPaint:Landroid/graphics/Paint;\n");
        s.append("    invoke-virtual {v0, p1}, Landroid/graphics/Paint;->setAlpha(I)V\n");
        s.append("    return-void\n");
        s.append(".end method\n\n");
        s.append(".method public setColorFilter(Landroid/graphics/ColorFilter;)V\n");
        s.append("    .locals 1\n");
        s.append("    iget-object v0, p0, ").append(rgbType).append("->backgroundPaint:Landroid/graphics/Paint;\n");
        s.append("    invoke-virtual {v0, p1}, Landroid/graphics/Paint;->setColorFilter(Landroid/graphics/ColorFilter;)V\n");
        s.append("    iget-object v0, p0, ").append(rgbType).append("->borderPaint:Landroid/graphics/Paint;\n");
        s.append("    invoke-virtual {v0, p1}, Landroid/graphics/Paint;->setColorFilter(Landroid/graphics/ColorFilter;)V\n");
        s.append("    return-void\n");
        s.append(".end method\n\n");
        s.append(".method public getOpacity()I\n");
        s.append("    .locals 1\n");
        s.append("    const/4 v0, -0x3\n");
        s.append("    return v0\n");
        s.append(".end method\n");
        return s.toString();
    }

    /** Moved from OverlayInjectorUtil.java:1880-1911. */
    public static String waveTickSmali(String tickType, String rgbType) {
        return ".class public " + tickType + "\n" +
                ".super Ljava/lang/Object;\n" +
                ".source \"mpRgbTick.java\"\n" +
                ".implements Landroid/animation/ValueAnimator$AnimatorUpdateListener;\n\n" +
                ".field private ref:Ljava/lang/ref/WeakReference;\n\n" +
                ".method public constructor <init>(Ljava/lang/ref/WeakReference;)V\n" +
                "    .locals 0\n" +
                "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n" +
                "    iput-object p1, p0, " + tickType + "->ref:Ljava/lang/ref/WeakReference;\n" +
                "    return-void\n" +
                ".end method\n\n" +
                ".method public onAnimationUpdate(Landroid/animation/ValueAnimator;)V\n" +
                "    .locals 2\n" +
                "    iget-object v0, p0, " + tickType + "->ref:Ljava/lang/ref/WeakReference;\n" +
                "    invoke-virtual {v0}, Ljava/lang/ref/WeakReference;->get()Ljava/lang/Object;\n" +
                "    move-result-object v0\n" +
                "    if-nez v0, :mp_tick_go\n" +
                "    invoke-virtual {p1}, Landroid/animation/ValueAnimator;->cancel()V\n" +
                "    return-void\n" +
                "    :mp_tick_go\n" +
                "    check-cast v0, " + rgbType + "\n" +
                "    invoke-virtual {p1}, Landroid/animation/ValueAnimator;->getAnimatedValue()Ljava/lang/Object;\n" +
                "    move-result-object v1\n" +
                "    check-cast v1, Ljava/lang/Float;\n" +
                "    invoke-virtual {v1}, Ljava/lang/Float;->floatValue()F\n" +
                "    move-result v1\n" +
                "    iput v1, v0, " + rgbType + "->offset:F\n" +
                "    invoke-virtual {v0}, " + rgbType + "->invalidateSelf()V\n" +
                "    return-void\n" +
                ".end method\n";
    }
}
