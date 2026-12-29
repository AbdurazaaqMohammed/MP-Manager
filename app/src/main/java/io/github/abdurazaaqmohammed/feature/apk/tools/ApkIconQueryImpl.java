package io.github.abdurazaaqmohammed.feature.apk.tools;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import io.github.abdurazaaqmohammed.feature.apk.ApkIconHelper;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkIconQuery;

import java.io.ByteArrayOutputStream;

/** Icon and archive-name adapter delegating icon loading to the shared helper. */
public final class ApkIconQueryImpl implements ApkIconQuery {

    private final Context appContext;

    public ApkIconQueryImpl() {
        this(null);
    }

    public ApkIconQueryImpl(Context context) {
        this.appContext = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public boolean isApkLikeExt(String extWithDot) {
        return ApkIconHelper.isApkLikeExt(extWithDot);
    }

    @Override
    public boolean isApkLikeFile(String name) {
        return ApkIconHelper.isApkLikeFile(name);
    }

    @Override
    public boolean isApkArchiveName(String name) {
        return ApkIconHelper.isApkArchiveName(name);
    }

    @Override
    public byte[] apkIconPng(String path) {
        if (appContext == null || path == null) return null;
        try {
            Drawable icon = ApkIconHelper.getApkIcon(appContext, path);
            Bitmap bmp = toBitmap(icon);
            if (bmp == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, out)) return null;
            return out.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    private static Bitmap toBitmap(Drawable d) {
        if (d == null) return null;
        if (d instanceof BitmapDrawable) {
            Bitmap b = ((BitmapDrawable) d).getBitmap();
            if (b != null && !b.isRecycled() && b.getWidth() > 0 && b.getHeight() > 0) return b;
        }
        int w = d.getIntrinsicWidth() > 0 ? d.getIntrinsicWidth() : 192;
        int h = d.getIntrinsicHeight() > 0 ? d.getIntrinsicHeight() : 192;
        int maxDim = Math.max(w, h);
        if (maxDim > 512) {
            float scale = 512f / maxDim;
            w = Math.max(1, Math.round(w * scale));
            h = Math.max(1, Math.round(h * scale));
        }
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        d.setBounds(0, 0, c.getWidth(), c.getHeight());
        d.draw(c);
        return bmp;
    }
}
