package io.github.abdurazaaqmohammed.data.apk.tools;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;

import java.util.List;

import io.github.abdurazaaqmohammed.domain.apk.tools.ApkPackageSourcePort;

/** Data adapter for package archive and install queries. */
public final class ApkPackageSourceImpl implements ApkPackageSourcePort {

    private final Context appContext;

    public ApkPackageSourceImpl(Context context) {
        Context app = context != null ? context.getApplicationContext() : null;
        this.appContext = app != null ? app : context;
    }

    @Override
    public PackageInfo getArchivePackageInfo(String archivePath, int flags) {
        return appContext.getPackageManager().getPackageArchiveInfo(archivePath, flags);
    }

    @Override
    public PackageInfo getInstalledPackageInfo(String packageName, int flags)
            throws PackageManager.NameNotFoundException {
        return appContext.getPackageManager().getPackageInfo(packageName, flags);
    }

    @Override
    public CharSequence loadApplicationLabel(ApplicationInfo info) {
        return info.loadLabel(appContext.getPackageManager());
    }

    @Override
    public Drawable loadApplicationIcon(ApplicationInfo info, String sourceDir) {
        if (sourceDir != null) {
            if (TextUtils.isEmpty(info.sourceDir)) info.sourceDir = sourceDir;
            if (TextUtils.isEmpty(info.publicSourceDir)) info.publicSourceDir = sourceDir;
        }
        return info.loadIcon(appContext.getPackageManager());
    }

    @Override
    public List<ResolveInfo> queryIntentActivities(Intent intent, int flags) {
        return appContext.getPackageManager().queryIntentActivities(intent, flags);
    }

    @Override
    public List<PackageInfo> getInstalledPackages(int flags) {
        return appContext.getPackageManager().getInstalledPackages(flags);
    }
}