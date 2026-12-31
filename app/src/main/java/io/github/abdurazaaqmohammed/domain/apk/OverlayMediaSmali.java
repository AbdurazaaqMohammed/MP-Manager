package io.github.abdurazaaqmohammed.domain.apk;

import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions.DialogOptions;
import io.github.abdurazaaqmohammed.domain.apk.OverlayProtect.ProtectSpec;

/** Media and font-walk smali builders moved out of OverlayInjectorUtil.java (SE.md card 3 rows 3-10). */
public class OverlayMediaSmali {

    /** Moved from OverlayInjectorUtil.java:1913-1991. */
    public static String buildCountdownContainerSmali(DialogOptions opts, String videoHelper, boolean useImage) {
        return buildCountdownContainerSmali(opts, videoHelper, useImage, null);
    }

    /** Moved from OverlayInjectorUtil.java:1913-1991. */
    public static String buildCountdownContainerSmali(DialogOptions opts, String videoHelper, boolean useImage, ProtectSpec ps) {
        StringBuilder sb = new StringBuilder();
        sb.append("    new-instance v6, Landroid/widget/LinearLayout;\n");
        sb.append("    invoke-direct {v6, p0}, Landroid/widget/LinearLayout;-><init>(Landroid/content/Context;)V\n");
        sb.append("    const/4 v1, 0x1\n");
        sb.append("    invoke-virtual {v6, v1}, Landroid/widget/LinearLayout;->setOrientation(I)V\n");
        OverlayToastSmali.appendDpToPx(sb, Float.floatToRawIntBits(16f), 2, 3, 1);
        sb.append("    float-to-int v7, v2\n");
        OverlayToastSmali.appendDpToPx(sb, Float.floatToRawIntBits(10f), 2, 3, 1);
        sb.append("    float-to-int v2, v2\n");
        sb.append("    invoke-virtual {v6, v7, v2, v7, v2}, Landroid/widget/LinearLayout;->setPadding(IIII)V\n");
        if (videoHelper != null) {
            sb.append(OverlaySmaliText.loadStringSmali(ps, ps != null ? ps.videoAssetName : OverlayOptions.VIDEO_ASSET_NAME, 1, 2));
            sb.append("    invoke-static {p0, v1}, ").append(videoHelper).append("->create(Landroid/content/Context;Ljava/lang/String;)Landroid/view/View;\n");
            sb.append("    move-result-object v2\n");
            sb.append("    invoke-virtual {v6, v2}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V\n");
        } else if (useImage) {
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
            sb.append("    invoke-virtual {v6, v2}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V\n");
        }
        sb.append("    new-instance v1, Landroid/widget/LinearLayout;\n");
        sb.append("    invoke-direct {v1, p0}, Landroid/widget/LinearLayout;-><init>(Landroid/content/Context;)V\n");
        sb.append("    const/4 v2, 0x0\n");
        sb.append("    invoke-virtual {v1, v2}, Landroid/widget/LinearLayout;->setOrientation(I)V\n");
        sb.append("    const/16 v2, 0x11\n");
        sb.append("    invoke-virtual {v1, v2}, Landroid/widget/LinearLayout;->setGravity(I)V\n");
        float topPad = (videoHelper != null || useImage) ? 12f : 4f;
        OverlayToastSmali.appendDpToPx(sb, Float.floatToRawIntBits(topPad), 2, 3, 5);
        sb.append("    float-to-int v2, v2\n");
        sb.append("    const/4 v3, 0x0\n");
        sb.append("    invoke-virtual {v1, v3, v2, v3, v3}, Landroid/widget/LinearLayout;->setPadding(IIII)V\n");
        sb.append("    new-instance v2, Landroid/widget/ProgressBar;\n");
        sb.append("    invoke-direct {v2, p0}, Landroid/widget/ProgressBar;-><init>(Landroid/content/Context;)V\n");
        OverlayToastSmali.appendDpToPx(sb, Float.floatToRawIntBits(28f), 3, 5, 7);
        sb.append("    float-to-int v3, v3\n");
        sb.append("    new-instance v5, Landroid/widget/LinearLayout$LayoutParams;\n");
        sb.append("    invoke-direct {v5, v3, v3}, Landroid/widget/LinearLayout$LayoutParams;-><init>(II)V\n");
        sb.append("    invoke-virtual {v1, v2, v5}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V\n");
        OverlayToastSmali.appendDpToPx(sb, Float.floatToRawIntBits(12f), 3, 5, 2);
        sb.append("    float-to-int v3, v3\n");
        sb.append("    new-instance v2, Landroid/widget/LinearLayout$LayoutParams;\n");
        sb.append("    const/4 v5, -0x2\n");
        sb.append("    invoke-direct {v2, v5, v5}, Landroid/widget/LinearLayout$LayoutParams;-><init>(II)V\n");
        sb.append("    iput v3, v2, Landroid/view/ViewGroup$MarginLayoutParams;->leftMargin:I\n");
        sb.append("    new-instance v7, Landroid/widget/TextView;\n");
        sb.append("    invoke-direct {v7, p0}, Landroid/widget/TextView;-><init>(Landroid/content/Context;)V\n");
        sb.append(OverlaySmaliText.loadStringSmali(ps, String.valueOf(Math.max(1, opts.countdownSeconds)), 3, 5));
        sb.append("    invoke-virtual {v7, v3}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V\n");
        sb.append("    const/4 v3, 0x2\n");
        sb.append("    const v5, 0x").append(Integer.toHexString(Float.floatToRawIntBits(16f))).append("\n");
        sb.append("    invoke-virtual {v7, v3, v5}, Landroid/widget/TextView;->setTextSize(IF)V\n");
        sb.append("    sget-object v3, Landroid/graphics/Typeface;->DEFAULT_BOLD:Landroid/graphics/Typeface;\n");
        sb.append("    invoke-virtual {v7, v3}, Landroid/widget/TextView;->setTypeface(Landroid/graphics/Typeface;)V\n");
        if (opts.msgColor != 0) {
            sb.append("    const v3, 0x").append(Integer.toHexString(opts.msgColor)).append("\n");
            sb.append("    invoke-virtual {v7, v3}, Landroid/widget/TextView;->setTextColor(I)V\n");
        }
        sb.append("    invoke-virtual {v1, v7, v2}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V\n");
        sb.append("    invoke-virtual {v6, v1}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V\n");
        sb.append("    invoke-virtual {v0, v6}, Landroid/app/AlertDialog$Builder;->setView(Landroid/view/View;)Landroid/app/AlertDialog$Builder;\n");
        sb.append("    move-result-object v0\n");
        return sb.toString();
    }

    /** Moved from OverlayInjectorUtil.java:1993-2047. */
    public static String countdownSmali(String countdownType) {
        return ".class public " + countdownType + "\n"
                + ".super Ljava/lang/Object;\n"
                + ".source \"mpCountdown.java\"\n"
                + ".implements Ljava/lang/Runnable;\n\n"
                + ".field private d:Landroid/app/AlertDialog;\n"
                + ".field private t:Landroid/widget/TextView;\n"
                + ".field private h:Landroid/os/Handler;\n"
                + ".field private n:I\n\n"
                + ".method public constructor <init>(Landroid/app/AlertDialog;Landroid/widget/TextView;Landroid/os/Handler;I)V\n"
                + "    .locals 0\n"
                + "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n"
                + "    iput-object p1, p0, " + countdownType + "->d:Landroid/app/AlertDialog;\n"
                + "    iput-object p2, p0, " + countdownType + "->t:Landroid/widget/TextView;\n"
                + "    iput-object p3, p0, " + countdownType + "->h:Landroid/os/Handler;\n"
                + "    iput p4, p0, " + countdownType + "->n:I\n"
                + "    return-void\n"
                + ".end method\n\n"
                + ".method public run()V\n"
                + "    .locals 4\n"
                + "    iget-object v0, p0, " + countdownType + "->d:Landroid/app/AlertDialog;\n"
                + "    if-eqz v0, :mp_cd_end\n"
                + "    invoke-virtual {v0}, Landroid/app/AlertDialog;->isShowing()Z\n"
                + "    move-result v1\n"
                + "    if-eqz v1, :mp_cd_end\n"
                + "    iget v1, p0, " + countdownType + "->n:I\n"
                + "    if-gtz v1, :mp_cd_step\n"
                + "    :mp_cd_try_s\n"
                + "    invoke-virtual {v0}, Landroid/app/AlertDialog;->dismiss()V\n"
                + "    :mp_cd_try_e\n"
                + "    return-void\n"
                + "    :mp_cd_try_c\n"
                + "    move-exception v0\n"
                + "    return-void\n"
                + "    .catch Ljava/lang/Throwable; {:mp_cd_try_s .. :mp_cd_try_e} :mp_cd_try_c\n"
                + "    :mp_cd_step\n"
                + "    add-int/lit8 v1, v1, -0x1\n"
                + "    iput v1, p0, " + countdownType + "->n:I\n"
                + "    iget-object v2, p0, " + countdownType + "->t:Landroid/widget/TextView;\n"
                + "    invoke-static {v1}, Ljava/lang/String;->valueOf(I)Ljava/lang/String;\n"
                + "    move-result-object v3\n"
                + "    invoke-virtual {v2, v3}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V\n"
                + "    iget-object v0, p0, " + countdownType + "->h:Landroid/os/Handler;\n"
                + "    if-gtz v1, :mp_cd_sec\n"
                + "    const-wide v1, 0x12cL\n"
                + "    goto :mp_cd_post\n"
                + "    :mp_cd_sec\n"
                + "    const-wide v1, 0x3e8L\n"
                + "    :mp_cd_post\n"
                + "    invoke-virtual {v0, p0, v1, v2}, Landroid/os/Handler;->postDelayed(Ljava/lang/Runnable;J)Z\n"
                + "    move-result v0\n"
                + "    :mp_cd_end\n"
                + "    return-void\n"
                + ".end method\n";
    }

    /** Moved from OverlayInjectorUtil.java:2049-2114. */
    public static String dragListenerSmali(String dragType) {
        return ".class public " + dragType + "\n" +
                ".super Ljava/lang/Object;\n" +
                ".source \"mpDrag.java\"\n" +
                ".implements Landroid/view/View$OnTouchListener;\n\n" +
                ".field private w:Landroid/view/Window;\n" +
                ".field private lx:F\n" +
                ".field private ly:F\n" +
                ".field private sx:I\n" +
                ".field private sy:I\n\n" +
                ".method public constructor <init>(Landroid/view/Window;)V\n" +
                "    .locals 0\n" +
                "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n" +
                "    iput-object p1, p0, " + dragType + "->w:Landroid/view/Window;\n" +
                "    return-void\n" +
                ".end method\n\n" +
                ".method public onTouch(Landroid/view/View;Landroid/view/MotionEvent;)Z\n" +
                "    .locals 4\n" +
                "    invoke-virtual {p2}, Landroid/view/MotionEvent;->getActionMasked()I\n" +
                "    move-result v0\n" +
                "    if-nez v0, :mp_drag_chk\n" +
                "    invoke-virtual {p2}, Landroid/view/MotionEvent;->getRawX()F\n" +
                "    move-result v1\n" +
                "    iput v1, p0, " + dragType + "->lx:F\n" +
                "    invoke-virtual {p2}, Landroid/view/MotionEvent;->getRawY()F\n" +
                "    move-result v1\n" +
                "    iput v1, p0, " + dragType + "->ly:F\n" +
                "    iget-object v1, p0, " + dragType + "->w:Landroid/view/Window;\n" +
                "    invoke-virtual {v1}, Landroid/view/Window;->getAttributes()Landroid/view/WindowManager$LayoutParams;\n" +
                "    move-result-object v1\n" +
                "    iget v2, v1, Landroid/view/WindowManager$LayoutParams;->x:I\n" +
                "    iput v2, p0, " + dragType + "->sx:I\n" +
                "    iget v2, v1, Landroid/view/WindowManager$LayoutParams;->y:I\n" +
                "    iput v2, p0, " + dragType + "->sy:I\n" +
                "    const/4 v0, 0x1\n" +
                "    return v0\n" +
                "    :mp_drag_chk\n" +
                "    const/4 v1, 0x2\n" +
                "    if-ne v0, v1, :mp_drag_ret0\n" +
                "    iget-object v1, p0, " + dragType + "->w:Landroid/view/Window;\n" +
                "    invoke-virtual {v1}, Landroid/view/Window;->getAttributes()Landroid/view/WindowManager$LayoutParams;\n" +
                "    move-result-object v2\n" +
                "    invoke-virtual {p2}, Landroid/view/MotionEvent;->getRawX()F\n" +
                "    move-result v0\n" +
                "    iget v3, p0, " + dragType + "->lx:F\n" +
                "    sub-float v0, v0, v3\n" +
                "    float-to-int v0, v0\n" +
                "    iget v3, p0, " + dragType + "->sx:I\n" +
                "    add-int v0, v0, v3\n" +
                "    iput v0, v2, Landroid/view/WindowManager$LayoutParams;->x:I\n" +
                "    invoke-virtual {p2}, Landroid/view/MotionEvent;->getRawY()F\n" +
                "    move-result v0\n" +
                "    iget v3, p0, " + dragType + "->ly:F\n" +
                "    sub-float v0, v0, v3\n" +
                "    float-to-int v0, v0\n" +
                "    iget v3, p0, " + dragType + "->sy:I\n" +
                "    add-int v0, v0, v3\n" +
                "    iput v0, v2, Landroid/view/WindowManager$LayoutParams;->y:I\n" +
                "    invoke-virtual {v1, v2}, Landroid/view/Window;->setAttributes(Landroid/view/WindowManager$LayoutParams;)V\n" +
                "    const/4 v0, 0x1\n" +
                "    return v0\n" +
                "    :mp_drag_ret0\n" +
                "    const/4 v0, 0x0\n" +
                "    return v0\n" +
                ".end method\n";
    }

    /** Moved from OverlayInjectorUtil.java:2116-2199. */
    public static String videoViewSmali(String videoType) {
        String heightHex = Integer.toHexString(Float.floatToRawIntBits(220f));
        return ".class public " + videoType + "\n" +
                ".super Ljava/lang/Object;\n" +
                ".source \"mpVideo.java\"\n" +
                ".implements Landroid/media/MediaPlayer$OnPreparedListener;\n" +
                ".implements Landroid/media/MediaPlayer$OnErrorListener;\n\n" +
                ".method public constructor <init>()V\n" +
                "    .locals 0\n" +
                "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n" +
                "    return-void\n" +
                ".end method\n\n" +
                ".method public onPrepared(Landroid/media/MediaPlayer;)V\n" +
                "    .locals 1\n" +
                "    const/4 v0, 0x1\n" +
                "    invoke-virtual {p1, v0}, Landroid/media/MediaPlayer;->setLooping(Z)V\n" +
                "    return-void\n" +
                ".end method\n\n" +
                ".method public onError(Landroid/media/MediaPlayer;II)Z\n" +
                "    .locals 1\n" +
                "    const/4 v0, 0x1\n" +
                "    return v0\n" +
                ".end method\n\n" +
                ".method public static create(Landroid/content/Context;Ljava/lang/String;)Landroid/view/View;\n" +
                "    .locals 9\n" +
                "    new-instance v8, Landroid/widget/FrameLayout;\n" +
                "    invoke-direct {v8, p0}, Landroid/widget/FrameLayout;-><init>(Landroid/content/Context;)V\n" +
                "    :mp_vid_try\n" +
                "    new-instance v0, Ljava/io/File;\n" +
                "    invoke-virtual {p0}, Landroid/content/Context;->getCacheDir()Ljava/io/File;\n" +
                "    move-result-object v1\n" +
                "    invoke-direct {v0, v1, p1}, Ljava/io/File;-><init>(Ljava/io/File;Ljava/lang/String;)V\n" +
                "    invoke-virtual {p0}, Landroid/content/Context;->getAssets()Landroid/content/res/AssetManager;\n" +
                "    move-result-object v1\n" +
                "    invoke-virtual {v1, p1}, Landroid/content/res/AssetManager;->open(Ljava/lang/String;)Ljava/io/InputStream;\n" +
                "    move-result-object v1\n" +
                "    new-instance v2, Ljava/io/FileOutputStream;\n" +
                "    invoke-direct {v2, v0}, Ljava/io/FileOutputStream;-><init>(Ljava/io/File;)V\n" +
                "    const/16 v3, 0x4000\n" +
                "    new-array v3, v3, [B\n" +
                "    :mp_vid_loop\n" +
                "    invoke-virtual {v1, v3}, Ljava/io/InputStream;->read([B)I\n" +
                "    move-result v4\n" +
                "    if-ltz v4, :mp_vid_done\n" +
                "    const/4 v5, 0x0\n" +
                "    invoke-virtual {v2, v3, v5, v4}, Ljava/io/FileOutputStream;->write([BII)V\n" +
                "    goto :mp_vid_loop\n" +
                "    :mp_vid_done\n" +
                "    invoke-virtual {v2}, Ljava/io/FileOutputStream;->close()V\n" +
                "    invoke-virtual {v1}, Ljava/io/InputStream;->close()V\n" +
                "    new-instance v2, Landroid/widget/VideoView;\n" +
                "    invoke-direct {v2, p0}, Landroid/widget/VideoView;-><init>(Landroid/content/Context;)V\n" +
                "    new-instance v3, " + videoType + "\n" +
                "    invoke-direct {v3}, " + videoType + "-><init>()V\n" +
                "    invoke-virtual {v2, v3}, Landroid/widget/VideoView;->setOnPreparedListener(Landroid/media/MediaPlayer$OnPreparedListener;)V\n" +
                "    invoke-virtual {v2, v3}, Landroid/widget/VideoView;->setOnErrorListener(Landroid/media/MediaPlayer$OnErrorListener;)V\n" +
                "    invoke-virtual {v0}, Ljava/io/File;->getAbsolutePath()Ljava/lang/String;\n" +
                "    move-result-object v0\n" +
                "    invoke-virtual {v2, v0}, Landroid/widget/VideoView;->setVideoPath(Ljava/lang/String;)V\n" +
                "    invoke-virtual {p0}, Landroid/content/Context;->getResources()Landroid/content/res/Resources;\n" +
                "    move-result-object v3\n" +
                "    invoke-virtual {v3}, Landroid/content/res/Resources;->getDisplayMetrics()Landroid/util/DisplayMetrics;\n" +
                "    move-result-object v3\n" +
                "    const/4 v4, 0x1\n" +
                "    const v5, 0x" + heightHex + "\n" +
                "    invoke-static {v4, v5, v3}, Landroid/util/TypedValue;->applyDimension(IFLandroid/util/DisplayMetrics;)F\n" +
                "    move-result v5\n" +
                "    float-to-int v5, v5\n" +
                "    const/4 v4, -0x1\n" +
                "    new-instance v6, Landroid/widget/FrameLayout$LayoutParams;\n" +
                "    const/16 v7, 0x11\n" +
                "    invoke-direct {v6, v4, v5, v7}, Landroid/widget/FrameLayout$LayoutParams;-><init>(III)V\n" +
                "    invoke-virtual {v8, v2, v6}, Landroid/widget/FrameLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V\n" +
                "    invoke-virtual {v2}, Landroid/widget/VideoView;->requestFocus()Z\n" +
                "    invoke-virtual {v2}, Landroid/widget/VideoView;->start()V\n" +
                "    :mp_vid_end\n" +
                "    goto :mp_vid_ret\n" +
                "    :mp_vid_catch\n" +
                "    move-exception v0\n" +
                "    :mp_vid_ret\n" +
                "    return-object v8\n" +
                "    .catch Ljava/lang/Throwable; {:mp_vid_try .. :mp_vid_end} :mp_vid_catch\n" +
                ".end method\n";
    }

    /** Moved from OverlayInjectorUtil.java:2201-2473. */
    public static String audioPlayerSmali(String audioType) {
        return ".class public " + audioType + "\n" +
                ".super Ljava/lang/Object;\n" +
                ".source \"mpAudio.java\"\n" +
                ".implements Landroid/content/DialogInterface$OnDismissListener;\n" +
                ".implements Landroid/media/MediaPlayer$OnPreparedListener;\n" +
                ".implements Landroid/media/MediaPlayer$OnCompletionListener;\n" +
                ".implements Landroid/media/MediaPlayer$OnErrorListener;\n\n" +
                ".field private static active:Landroid/media/MediaPlayer;\n" +
                ".field private mp:Landroid/media/MediaPlayer;\n" +
                ".field private loop:Z\n\n" +
                ".method public constructor <init>(Landroid/media/MediaPlayer;Z)V\n" +
                "    .locals 0\n" +
                "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n" +
                "    iput-object p1, p0, " + audioType + "->mp:Landroid/media/MediaPlayer;\n" +
                "    iput-boolean p2, p0, " + audioType + "->loop:Z\n" +
                "    return-void\n" +
                ".end method\n\n" +
                ".method private static stopQuietly(Landroid/media/MediaPlayer;)V\n" +
                "    .locals 1\n" +
                "    if-nez p0, :mp_aud_sq_go\n" +
                "    return-void\n" +
                "    :mp_aud_sq_go\n" +
                "    :mp_aud_sq_try1\n" +
                "    invoke-virtual {p0}, Landroid/media/MediaPlayer;->stop()V\n" +
                "    :mp_aud_sq_end1\n" +
                "    goto :mp_aud_sq_rel\n" +
                "    :mp_aud_sq_catch1\n" +
                "    move-exception v0\n" +
                "    :mp_aud_sq_rel\n" +
                "    :mp_aud_sq_try2\n" +
                "    invoke-virtual {p0}, Landroid/media/MediaPlayer;->release()V\n" +
                "    :mp_aud_sq_end2\n" +
                "    goto :mp_aud_sq_done\n" +
                "    :mp_aud_sq_catch2\n" +
                "    move-exception v0\n" +
                "    :mp_aud_sq_done\n" +
                "    return-void\n" +
                "    .catch Ljava/lang/Throwable; {:mp_aud_sq_try1 .. :mp_aud_sq_end1} :mp_aud_sq_catch1\n" +
                "    .catch Ljava/lang/Throwable; {:mp_aud_sq_try2 .. :mp_aud_sq_end2} :mp_aud_sq_catch2\n" +
                ".end method\n\n" +
                ".method private cleanup()V\n" +
                "    .locals 2\n" +
                "    iget-object v0, p0, " + audioType + "->mp:Landroid/media/MediaPlayer;\n" +
                "    if-nez v0, :mp_aud_cl_go\n" +
                "    return-void\n" +
                "    :mp_aud_cl_go\n" +
                "    const/4 v1, 0x0\n" +
                "    iput-object v1, p0, " + audioType + "->mp:Landroid/media/MediaPlayer;\n" +
                "    sget-object v1, " + audioType + "->active:Landroid/media/MediaPlayer;\n" +
                "    if-ne v1, v0, :mp_aud_cl_rel\n" +
                "    const/4 v1, 0x0\n" +
                "    sput-object v1, " + audioType + "->active:Landroid/media/MediaPlayer;\n" +
                "    :mp_aud_cl_rel\n" +
                "    invoke-static {v0}, " + audioType + "->stopQuietly(Landroid/media/MediaPlayer;)V\n" +
                "    return-void\n" +
                ".end method\n\n" +
                ".method public onPrepared(Landroid/media/MediaPlayer;)V\n" +
                "    .locals 2\n" +
                "    iget-object v0, p0, " + audioType + "->mp:Landroid/media/MediaPlayer;\n" +
                "    if-eq v0, p1, :mp_aud_prep_go\n" +
                "    invoke-static {p1}, " + audioType + "->stopQuietly(Landroid/media/MediaPlayer;)V\n" +
                "    return-void\n" +
                "    :mp_aud_prep_go\n" +
                "    :mp_aud_prep_try\n" +
                "    const/high16 v0, 0x3f800000\n" +
                "    invoke-virtual {p1, v0, v0}, Landroid/media/MediaPlayer;->setVolume(FF)V\n" +
                "    iget-boolean v1, p0, " + audioType + "->loop:Z\n" +
                "    invoke-virtual {p1, v1}, Landroid/media/MediaPlayer;->setLooping(Z)V\n" +
                "    invoke-virtual {p1}, Landroid/media/MediaPlayer;->start()V\n" +
                "    :mp_aud_prep_end\n" +
                "    goto :mp_aud_prep_done\n" +
                "    :mp_aud_prep_catch\n" +
                "    move-exception v0\n" +
                "    invoke-direct {p0}, " + audioType + "->cleanup()V\n" +
                "    :mp_aud_prep_done\n" +
                "    return-void\n" +
                "    .catch Ljava/lang/Throwable; {:mp_aud_prep_try .. :mp_aud_prep_end} :mp_aud_prep_catch\n" +
                ".end method\n\n" +
                ".method public onDismiss(Landroid/content/DialogInterface;)V\n" +
                "    .locals 0\n" +
                "    invoke-direct {p0}, " + audioType + "->cleanup()V\n" +
                "    return-void\n" +
                ".end method\n\n" +
                ".method public onCompletion(Landroid/media/MediaPlayer;)V\n" +
                "    .locals 1\n" +
                "    iget-boolean v0, p0, " + audioType + "->loop:Z\n" +
                "    if-nez v0, :mp_aud_comp_keep\n" +
                "    invoke-direct {p0}, " + audioType + "->cleanup()V\n" +
                "    :mp_aud_comp_keep\n" +
                "    return-void\n" +
                ".end method\n\n" +
                ".method public onError(Landroid/media/MediaPlayer;II)Z\n" +
                "    .locals 1\n" +
                "    invoke-direct {p0}, " + audioType + "->cleanup()V\n" +
                "    const/4 v0, 0x1\n" +
                "    return v0\n" +
                ".end method\n\n" +
                ".method private static setSource(Landroid/content/Context;Ljava/lang/String;Landroid/media/MediaPlayer;)V\n" +
                "    .locals 7\n" +
                "    const/4 v0, 0x0\n" +
                "    :mp_aud_fd_try\n" +
                "    invoke-virtual {p0}, Landroid/content/Context;->getAssets()Landroid/content/res/AssetManager;\n" +
                "    move-result-object v1\n" +
                "    invoke-virtual {v1, p1}, Landroid/content/res/AssetManager;->openFd(Ljava/lang/String;)Landroid/content/res/AssetFileDescriptor;\n" +
                "    move-result-object v0\n" +
                "    move-object v1, p2\n" +
                "    invoke-virtual {v0}, Landroid/content/res/AssetFileDescriptor;->getFileDescriptor()Ljava/io/FileDescriptor;\n" +
                "    move-result-object v2\n" +
                "    invoke-virtual {v0}, Landroid/content/res/AssetFileDescriptor;->getStartOffset()J\n" +
                "    move-result-wide v3\n" +
                "    invoke-virtual {v0}, Landroid/content/res/AssetFileDescriptor;->getLength()J\n" +
                "    move-result-wide v5\n" +
                "    invoke-virtual/range {v1 .. v6}, Landroid/media/MediaPlayer;->setDataSource(Ljava/io/FileDescriptor;JJ)V\n" +
                "    :mp_aud_fd_end\n" +
                "    :mp_aud_fd_c1_try\n" +
                "    invoke-virtual {v0}, Landroid/content/res/AssetFileDescriptor;->close()V\n" +
                "    :mp_aud_fd_c1_end\n" +
                "    goto :mp_aud_fd_c1_done\n" +
                "    :mp_aud_fd_c1_catch\n" +
                "    move-exception v1\n" +
                "    :mp_aud_fd_c1_done\n" +
                "    return-void\n" +
                "    :mp_aud_fd_catch\n" +
                "    move-exception v1\n" +
                "    if-eqz v0, :mp_aud_fb\n" +
                "    :mp_aud_fd_c2_try\n" +
                "    invoke-virtual {v0}, Landroid/content/res/AssetFileDescriptor;->close()V\n" +
                "    :mp_aud_fd_c2_end\n" +
                "    goto :mp_aud_fb\n" +
                "    :mp_aud_fd_c2_catch\n" +
                "    move-exception v1\n" +
                "    :mp_aud_fb\n" +
                "    invoke-virtual {p0}, Landroid/content/Context;->getCacheDir()Ljava/io/File;\n" +
                "    move-result-object v1\n" +
                "    invoke-virtual {v1}, Ljava/io/File;->mkdirs()Z\n" +
                "    new-instance v0, Ljava/io/File;\n" +
                "    invoke-direct {v0, v1, p1}, Ljava/io/File;-><init>(Ljava/io/File;Ljava/lang/String;)V\n" +
                "    invoke-virtual {v0}, Ljava/io/File;->getParentFile()Ljava/io/File;\n" +
                "    move-result-object v1\n" +
                "    if-eqz v1, :mp_aud_no_pdir\n" +
                "    invoke-virtual {v1}, Ljava/io/File;->mkdirs()Z\n" +
                "    :mp_aud_no_pdir\n" +
                "    invoke-virtual {p0}, Landroid/content/Context;->getAssets()Landroid/content/res/AssetManager;\n" +
                "    move-result-object v1\n" +
                "    invoke-virtual {v1, p1}, Landroid/content/res/AssetManager;->open(Ljava/lang/String;)Ljava/io/InputStream;\n" +
                "    move-result-object v1\n" +
                "    const/4 v2, 0x0\n" +
                "    :mp_aud_cp_try\n" +
                "    new-instance v3, Ljava/io/FileOutputStream;\n" +
                "    invoke-direct {v3, v0}, Ljava/io/FileOutputStream;-><init>(Ljava/io/File;)V\n" +
                "    move-object v2, v3\n" +
                "    const/16 v3, 0x4000\n" +
                "    new-array v3, v3, [B\n" +
                "    :mp_aud_loop\n" +
                "    invoke-virtual {v1, v3}, Ljava/io/InputStream;->read([B)I\n" +
                "    move-result v4\n" +
                "    if-ltz v4, :mp_aud_copied\n" +
                "    const/4 v5, 0x0\n" +
                "    invoke-virtual {v2, v3, v5, v4}, Ljava/io/FileOutputStream;->write([BII)V\n" +
                "    goto :mp_aud_loop\n" +
                "    :mp_aud_copied\n" +
                "    :mp_aud_cp_end\n" +
                "    :mp_aud_cl_fos1_try\n" +
                "    invoke-virtual {v2}, Ljava/io/FileOutputStream;->close()V\n" +
                "    :mp_aud_cl_fos1_end\n" +
                "    goto :mp_aud_cl_is1_try\n" +
                "    :mp_aud_cl_fos1_catch\n" +
                "    move-exception v2\n" +
                "    :mp_aud_cl_is1_try\n" +
                "    invoke-virtual {v1}, Ljava/io/InputStream;->close()V\n" +
                "    :mp_aud_cl_is1_end\n" +
                "    goto :mp_aud_open_fis\n" +
                "    :mp_aud_cl_is1_catch\n" +
                "    move-exception v1\n" +
                "    :mp_aud_open_fis\n" +
                "    new-instance v1, Ljava/io/FileInputStream;\n" +
                "    invoke-direct {v1, v0}, Ljava/io/FileInputStream;-><init>(Ljava/io/File;)V\n" +
                "    :mp_aud_fis_try\n" +
                "    invoke-virtual {v1}, Ljava/io/FileInputStream;->getFD()Ljava/io/FileDescriptor;\n" +
                "    move-result-object v2\n" +
                "    invoke-virtual {p2, v2}, Landroid/media/MediaPlayer;->setDataSource(Ljava/io/FileDescriptor;)V\n" +
                "    :mp_aud_fis_end\n" +
                "    :mp_aud_fis_cl1_try\n" +
                "    invoke-virtual {v1}, Ljava/io/FileInputStream;->close()V\n" +
                "    :mp_aud_fis_cl1_end\n" +
                "    goto :mp_aud_fis_done\n" +
                "    :mp_aud_fis_cl1_catch\n" +
                "    move-exception v1\n" +
                "    :mp_aud_fis_done\n" +
                "    return-void\n" +
                "    :mp_aud_cp_catch\n" +
                "    move-exception v0\n" +
                "    if-eqz v2, :mp_aud_cp_cl_is2\n" +
                "    :mp_aud_cl_fos2_try\n" +
                "    invoke-virtual {v2}, Ljava/io/FileOutputStream;->close()V\n" +
                "    :mp_aud_cl_fos2_end\n" +
                "    goto :mp_aud_cp_cl_is2\n" +
                "    :mp_aud_cl_fos2_catch\n" +
                "    move-exception v2\n" +
                "    :mp_aud_cp_cl_is2\n" +
                "    :mp_aud_cl_is2_try\n" +
                "    invoke-virtual {v1}, Ljava/io/InputStream;->close()V\n" +
                "    :mp_aud_cl_is2_end\n" +
                "    goto :mp_aud_cp_rethrow\n" +
                "    :mp_aud_cl_is2_catch\n" +
                "    move-exception v1\n" +
                "    :mp_aud_cp_rethrow\n" +
                "    throw v0\n" +
                "    :mp_aud_fis_catch\n" +
                "    move-exception v0\n" +
                "    :mp_aud_fis_cl2_try\n" +
                "    invoke-virtual {v1}, Ljava/io/FileInputStream;->close()V\n" +
                "    :mp_aud_fis_cl2_end\n" +
                "    goto :mp_aud_fis_rethrow\n" +
                "    :mp_aud_fis_cl2_catch\n" +
                "    move-exception v1\n" +
                "    :mp_aud_fis_rethrow\n" +
                "    throw v0\n" +
                "    .catch Ljava/lang/Throwable; {:mp_aud_fd_try .. :mp_aud_fd_end} :mp_aud_fd_catch\n" +
                "    .catch Ljava/lang/Throwable; {:mp_aud_fd_c1_try .. :mp_aud_fd_c1_end} :mp_aud_fd_c1_catch\n" +
                "    .catch Ljava/lang/Throwable; {:mp_aud_fd_c2_try .. :mp_aud_fd_c2_end} :mp_aud_fd_c2_catch\n" +
                "    .catch Ljava/lang/Throwable; {:mp_aud_cp_try .. :mp_aud_cp_end} :mp_aud_cp_catch\n" +
                "    .catch Ljava/lang/Throwable; {:mp_aud_cl_fos1_try .. :mp_aud_cl_fos1_end} :mp_aud_cl_fos1_catch\n" +
                "    .catch Ljava/lang/Throwable; {:mp_aud_cl_is1_try .. :mp_aud_cl_is1_end} :mp_aud_cl_is1_catch\n" +
                "    .catch Ljava/lang/Throwable; {:mp_aud_fis_try .. :mp_aud_fis_end} :mp_aud_fis_catch\n" +
                "    .catch Ljava/lang/Throwable; {:mp_aud_fis_cl1_try .. :mp_aud_fis_cl1_end} :mp_aud_fis_cl1_catch\n" +
                "    .catch Ljava/lang/Throwable; {:mp_aud_cl_fos2_try .. :mp_aud_cl_fos2_end} :mp_aud_cl_fos2_catch\n" +
                "    .catch Ljava/lang/Throwable; {:mp_aud_cl_is2_try .. :mp_aud_cl_is2_end} :mp_aud_cl_is2_catch\n" +
                "    .catch Ljava/lang/Throwable; {:mp_aud_fis_cl2_try .. :mp_aud_fis_cl2_end} :mp_aud_fis_cl2_catch\n" +
                ".end method\n\n" +
                ".method public static start(Landroid/content/Context;Ljava/lang/String;Landroid/app/AlertDialog;Z)V\n" +
                "    .locals 3\n" +
                "    const/4 v2, 0x0\n" +
                "    :mp_aud_try\n" +
                "    sget-object v0, " + audioType + "->active:Landroid/media/MediaPlayer;\n" +
                "    if-eqz v0, :mp_aud_no_prev\n" +
                "    const/4 v1, 0x0\n" +
                "    sput-object v1, " + audioType + "->active:Landroid/media/MediaPlayer;\n" +
                "    invoke-static {v0}, " + audioType + "->stopQuietly(Landroid/media/MediaPlayer;)V\n" +
                "    :mp_aud_no_prev\n" +
                "    new-instance v0, Landroid/media/MediaPlayer;\n" +
                "    invoke-direct {v0}, Landroid/media/MediaPlayer;-><init>()V\n" +
                "    move-object v2, v0\n" +
                "    const/4 v1, 0x3\n" +
                "    invoke-virtual {v2, v1}, Landroid/media/MediaPlayer;->setAudioStreamType(I)V\n" +
                "    new-instance v1, " + audioType + "\n" +
                "    invoke-direct {v1, v2, p3}, " + audioType + "-><init>(Landroid/media/MediaPlayer;Z)V\n" +
                "    invoke-virtual {v2, v1}, Landroid/media/MediaPlayer;->setOnPreparedListener(Landroid/media/MediaPlayer$OnPreparedListener;)V\n" +
                "    invoke-virtual {v2, v1}, Landroid/media/MediaPlayer;->setOnCompletionListener(Landroid/media/MediaPlayer$OnCompletionListener;)V\n" +
                "    invoke-virtual {v2, v1}, Landroid/media/MediaPlayer;->setOnErrorListener(Landroid/media/MediaPlayer$OnErrorListener;)V\n" +
                "    if-eqz p2, :mp_aud_no_dlg\n" +
                "    invoke-virtual {p2, v1}, Landroid/app/AlertDialog;->setOnDismissListener(Landroid/content/DialogInterface$OnDismissListener;)V\n" +
                "    :mp_aud_no_dlg\n" +
                "    sput-object v2, " + audioType + "->active:Landroid/media/MediaPlayer;\n" +
                "    invoke-static {p0, p1, v2}, " + audioType + "->setSource(Landroid/content/Context;Ljava/lang/String;Landroid/media/MediaPlayer;)V\n" +
                "    invoke-virtual {v2}, Landroid/media/MediaPlayer;->prepareAsync()V\n" +
                "    :mp_aud_end\n" +
                "    goto :mp_aud_done\n" +
                "    :mp_aud_catch\n" +
                "    move-exception v0\n" +
                "    if-eqz v2, :mp_aud_done\n" +
                "    sget-object v1, " + audioType + "->active:Landroid/media/MediaPlayer;\n" +
                "    if-ne v1, v2, :mp_aud_catch_rel\n" +
                "    const/4 v1, 0x0\n" +
                "    sput-object v1, " + audioType + "->active:Landroid/media/MediaPlayer;\n" +
                "    :mp_aud_catch_rel\n" +
                "    invoke-static {v2}, " + audioType + "->stopQuietly(Landroid/media/MediaPlayer;)V\n" +
                "    :mp_aud_done\n" +
                "    return-void\n" +
                "    .catch Ljava/lang/Throwable; {:mp_aud_try .. :mp_aud_end} :mp_aud_catch\n" +
                ".end method\n";
    }
}
