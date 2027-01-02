package io.github.abdu.ui.apk;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Environment;
import android.text.TextUtils;

import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

// ApkInfoDialogs launcher icon zip export. Bodies move verbatim from ApkInfoDialogs.
public final class ApkInfoIconZipOps {

    public static void exportApkIconZip(ApkInfoDialogs host, File apkFile, String appName, String versionName) {
        AppExecutors.io().execute(() -> {
            try {
                File parentDir = apkFile.getParentFile();
                if (parentDir == null) parentDir = new File(Environment.getExternalStorageDirectory(), "Download");
                String safeName = (TextUtils.isEmpty(appName) ? "App" : appName).replaceAll("[\\\\/:*?\"<>|]", "_");
                String cleanVer = (TextUtils.isEmpty(versionName) ? "1.0" : versionName).replaceAll("[\\\\/:*?\"<>|]", "_");
                int paren = cleanVer.indexOf('(');
                if (paren > 0) cleanVer = cleanVer.substring(0, paren).trim();
                String zipName = safeName + "_" + cleanVer + "_icon.zip";
                File targetZip = new File(parentDir, zipName);

                PackageManager pm = host.context.getPackageManager();
                PackageInfo pi = pm.getPackageArchiveInfo(apkFile.getAbsolutePath(), PackageManager.GET_ACTIVITIES);
                Drawable defaultIcon = null;
                if (pi != null && pi.applicationInfo != null) {
                    pi.applicationInfo.sourceDir = apkFile.getAbsolutePath();
                    pi.applicationInfo.publicSourceDir = apkFile.getAbsolutePath();
                    defaultIcon = pi.applicationInfo.loadIcon(pm);
                }

                try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(targetZip))) {
                    // 1. Write root icon.png
                    if (defaultIcon != null) {
                        Bitmap bmp;
                        if (defaultIcon instanceof BitmapDrawable bd && bd.getBitmap() != null) {
                            bmp = bd.getBitmap();
                        } else {
                            int w = Math.max(1, defaultIcon.getIntrinsicWidth());
                            int h = Math.max(1, defaultIcon.getIntrinsicHeight());
                            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                            Canvas canvas = new Canvas(bmp);
                            defaultIcon.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
                            defaultIcon.draw(canvas);
                        }
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, baos);
                        byte[] rootBytes = baos.toByteArray();
                        ZipEntry ze = new ZipEntry("icon.png");
                        zos.putNextEntry(ze);
                        zos.write(rootBytes);
                        zos.closeEntry();
                    }

                    // 2. Extract launcher icons from inside the APK archive
                    try (ZipFile zf = new ZipFile(apkFile)) {
                        Enumeration<? extends ZipEntry> entries = zf.entries();
                        while (entries.hasMoreElements()) {
                            ZipEntry entry = entries.nextElement();
                            String name = entry.getName();
                            if ((name.startsWith("res/mipmap-") || name.startsWith("res/drawable-"))
                                    && (name.contains("ic_launcher") || name.endsWith("icon.png"))
                                    && name.endsWith(".png")) {
                                ZipEntry outEntry = new ZipEntry(name);
                                zos.putNextEntry(outEntry);
                                try (InputStream is = zf.getInputStream(entry)) {
                                    byte[] buf = new byte[8192];
                                    int len;
                                    while ((len = is.read(buf)) > 0) zos.write(buf, 0, len);
                                }
                                zos.closeEntry();
                            }
                        }
                    } catch (Exception ignored) {}
                }

                final String finalZipPath = targetZip.getAbsolutePath();
                AppExecutors.runOnUiIfAlive(host.context, () -> {
                    host.feedback(host.context.getString(R.string.icon_saved, targetZip.getName()));
                    host.context.refreshPaneAfterChange(host.pane1, null);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(host.context, () -> new ErrorUtil(host.context).showError(e));
            }
        });
    }
}
