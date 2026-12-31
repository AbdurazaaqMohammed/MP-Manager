package io.github.abdurazaaqmohammed.domain.apk.tools;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;

import java.util.List;

/**
 * Thin package-source queries over PackageManager for the APK info path.
 *
 * <p>Implementations are pass-through adapters: they do not swallow
 * exceptions, so caller catch blocks keep their exact semantics.
 * {@link #getArchivePackageInfo} returns null when the archive cannot be
 * parsed; {@link #getInstalledPackageInfo} throws
 * {@link PackageManager.NameNotFoundException} when the package is absent.
 */
public interface ApkPackageSourcePort {

    PackageInfo getArchivePackageInfo(String archivePath, int flags);

    PackageInfo getInstalledPackageInfo(String packageName, int flags)
            throws PackageManager.NameNotFoundException;

    CharSequence loadApplicationLabel(ApplicationInfo info);

    Drawable loadApplicationIcon(ApplicationInfo info, String sourceDir);

    List<ResolveInfo> queryIntentActivities(Intent intent, int flags);

    List<PackageInfo> getInstalledPackages(int flags);
}