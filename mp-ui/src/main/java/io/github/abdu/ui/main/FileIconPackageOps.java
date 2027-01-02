package io.github.abdu.ui.main;
// FileIconLoader package name resolution and row badge loading. Bodies move verbatim from FileIconLoader.
import io.github.abdu.domain.main.IconCacheKeyRules;
import io.github.abdu.feature.apk.ApkIconHelper;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.privilege.api.ShellSession;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.text.PackageGuards;
import io.github.abdu.util.text.ShellQuote;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import java.io.File;

public final class FileIconPackageOps {
    static boolean isDataAppRoot(String path) {
        if (path == null || path.isEmpty()) return false;
        String p = IconCacheKeyRules.defaultInstance.trimTrailingSlash(path);
        return p.equals("/data/app");
    }

    static boolean isInsideDataApp(String path) {
        if (path == null || path.isEmpty()) return false;
        String p = IconCacheKeyRules.defaultInstance.trimTrailingSlash(path);
        return p.startsWith("/data/app/");
    }

    static String resolvePackageName(FileIconLoader host, File file, String listedDir) {
        String name = file.getName();
        if (name == null || name.isEmpty()) return null;
        if (FileIconResolveOps.isDataRoot(listedDir)) {
            return PackageGuards.isPackageNameValid(name) ? name : null;
        }
        if (isDataAppRoot(listedDir)) {
            // Android 8+: /data/app/~~.../com.pkg-... or legacy /data/app/com.pkg-...
            int dash = name.indexOf('-');
            String possiblePkg = dash > 0 ? name.substring(0, dash) : name;
            if (PackageGuards.isPackageNameValid(possiblePkg)) {
                return possiblePkg;
            }
            if (file.isDirectory()) {
                File[] children = null;
                try {
                    children = file.listFiles();
                } catch (Exception ignored) {}
                if (children != null && children.length > 0) {
                    for (File c : children) {
                        String cn = c.getName();
                        int cDash = cn.indexOf('-');
                        String cPkg = cDash > 0 ? cn.substring(0, cDash) : cn;
                        if (PackageGuards.isPackageNameValid(cPkg)) {
                            return cPkg;
                        }
                    }
                } else if (PrivilegeManager.Files.fileOpsOn(host.context)) {
                    // Try fast shell lookup if unreadable by normal user
                    try {
                        ShellSession.ShellResult r =
                                PrivilegeManager.Root.executeFs(host.context,
                                        "ls -1 -- " + ShellQuote.escapeShellArg(file.getAbsolutePath()) + " 2>/dev/null | head -n 5", 5);
                        if (r != null && r.isSuccess() && r.output() != null) {
                            for (String line : r.output().split("\\r?\\n")) {
                                String cn = line.trim();
                                int cDash = cn.indexOf('-');
                                String cPkg = cDash > 0 ? cn.substring(0, cDash) : cn;
                                if (PackageGuards.isPackageNameValid(cPkg)) {
                                    return cPkg;
                                }
                            }
                        }
                    } catch (Exception ignored) {}
                }
            }
        } else if (isInsideDataApp(listedDir)) {
            // Inside ~~...: folders like com.example.app-hash
            int dash = name.indexOf('-');
            String possiblePkg = dash > 0 ? name.substring(0, dash) : name;
            if (PackageGuards.isPackageNameValid(possiblePkg)) {
                return possiblePkg;
            }
        }
        return null;
    }

    static void requestRowBadge(FileIconLoader host, File file, ImageView badgeView, String listedDir) {
        if (file == null || badgeView == null || host.isInZip) return;
        String name = file.getName();
        if (name == null || name.isEmpty()) return;
        String tag = file.getAbsolutePath();

        // 1. Check split APK candidates (.apks, .xapk, etc.) first
boolean splitCandidate = IconCacheKeyRules.defaultInstance.isSplitArchiveName(name);
        if (splitCandidate) {
            String key = IconCacheKeyRules.defaultInstance.splitBadgeCacheKey(tag);
            Drawable cached = host.badgeCache.get(key);
            if (cached != null) {
                badgeView.setImageDrawable(cached);
                badgeView.setVisibility(View.VISIBLE);
                return;
            }
        }

        // 2. Fast in-memory check for cached package
        String cachedPkg = host.pkgNameCache.get(tag);
        if (cachedPkg != null) {
            if (!cachedPkg.isEmpty()) {
                String key = IconCacheKeyRules.defaultInstance.pkgBadgeCacheKey(cachedPkg);
                Drawable cached = host.badgeCache.get(key);
                if (cached != null) {
                    badgeView.setImageDrawable(cached);
                    badgeView.setVisibility(View.VISIBLE);
                    return;
                }
            } else if (!splitCandidate) {
                return;
            }
        }

        boolean maybeApp = FileIconResolveOps.isDataRoot(listedDir) || isDataAppRoot(listedDir) || isInsideDataApp(listedDir);
        if (!maybeApp && !splitCandidate) return;

        badgeView.setTag(tag);
        AppExecutors.mainHandler().postDelayed(() -> {
            if (!tag.equals(badgeView.getTag())) return;
            host.iconLoaderService.execute(() -> {
                if (!tag.equals(badgeView.getTag())) return;
                try {
                    String targetPkg = host.pkgNameCache.get(tag);
                    if (targetPkg == null) {
                        targetPkg = resolvePackageName(host, file, listedDir);
                        host.pkgNameCache.put(tag, targetPkg != null ? targetPkg : "");
                    }
                    if (targetPkg == null || targetPkg.isEmpty()) {
                        if (splitCandidate && file.isFile()) {
                            String key = IconCacheKeyRules.defaultInstance.splitBadgeCacheKey(tag);
                            Drawable icon = host.badgeCache.get(key);
                            if (icon == null) {
                                Drawable raw = ApkIconHelper.getApkIcon(host.context, tag);
                                if (raw != null) {
                                    icon = FileIconResolveOps.circleDrawable(host.context.getResources(), raw);
                                    if (icon != null) host.badgeCache.put(key, icon);
                                }
                            }
                            if (icon != null) {
                                final Drawable finalIcon = icon;
                                AppExecutors.runOnUiIfAlive(host.context, () -> {
                                    if (tag.equals(badgeView.getTag())) {
                                        badgeView.setImageDrawable(finalIcon);
                                        badgeView.setVisibility(View.VISIBLE);
                                    }
                                });
                            }
                        }
                        return;
                    }

                    String key = "pkg:" + targetPkg;
                    Drawable icon = host.badgeCache.get(key);
                    if (icon == null) {
                        Drawable appIcon = FileIconResolveOps.loadInstalledAppIcon(host, targetPkg);
                        if (appIcon != null) {
                            icon = FileIconResolveOps.circleDrawable(host.context.getResources(), appIcon);
                            if (icon != null) host.badgeCache.put(key, icon);
                        }
                    }
                    if (icon != null) {
                        final Drawable finalIcon = icon;
                        AppExecutors.runOnUiIfAlive(host.context, () -> {
                            if (tag.equals(badgeView.getTag())) {
                                badgeView.setImageDrawable(finalIcon);
                                badgeView.setVisibility(View.VISIBLE);
                            }
                        });
                    }
                } catch (Exception ignored) {}
            });
        }, 50);
    }
}