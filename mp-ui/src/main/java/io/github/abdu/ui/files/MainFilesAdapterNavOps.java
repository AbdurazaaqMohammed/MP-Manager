package io.github.abdu.ui.files;

import io.github.abdu.ui.boot.BootInspectManager;
import io.github.abdu.ui.main.LeaveArchiveOps;
import io.github.abdu.ui.system.SystemImageMountManager;
import io.github.abdu.domain.files.ZipEntryInfo;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.util.io.PathGuards;
import io.github.abdu.util.io.SafFile;
import io.github.abdu.ui.common.util.Haptics;

import android.view.View;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.Objects;

// MainFilesArrayAdapter up-navigation and parent-location logic. Bodies move verbatim from MainFilesArrayAdapter.
public final class MainFilesAdapterNavOps {
    private MainFilesAdapterNavOps() {}

    public static File getUpZipFile(MainFilesArrayAdapter host) {
        return host.upZipFile;
    }

    public static boolean isParentDisplayedOnScreen(MainFilesArrayAdapter host) {
        try {
            RecyclerView otherPane = host.context.paneView(!host.pane1);
            if (otherPane == null || otherPane.getVisibility() != View.VISIBLE) return false;
            RecyclerView.Adapter<?> otherAdapter = otherPane.getAdapter();
            if (!(otherAdapter instanceof MainFilesArrayAdapter other)) return false;

            if (host.isInZip) {
                if (host.upZipFile == null) return false;
                if (host.upZipPath == null) {
                    if (!other.isInZip) {
                        File otherFolder = host.context.paneFolder(!host.pane1);
                        return otherFolder != null && otherFolder.equals(host.upZipFile.getParentFile());
                    }
                } else {
                    if (other.isInZip && Objects.equals(other.upZipFile, host.upZipFile)) {
                        String otherPath = other.currentZipPath != null ? other.currentZipPath : "";
                        String targetPath = host.upZipPath != null ? host.upZipPath : "";
                        return Objects.equals(otherPath, targetPath);
                    }
                }
            } else {
                File current = host.context.paneFolder(host.pane1);
                File target = host.upFile;
                if (BootInspectManager.isBootInspectFolder(current)) {
                    File resolved = BootInspectManager.getParentOrImageOrigin(current);
                    if (resolved != null) target = resolved;
                }
                if (target == null) return false;
                if (!other.isInZip) {
                    File otherFolder = host.context.paneFolder(!host.pane1);
                    return otherFolder != null && otherFolder.equals(target);
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    public static boolean goUpOnBack(MainFilesArrayAdapter host) {
        return goUp(host, !isParentDisplayedOnScreen(host));
    }

    /** Parent folder / parent archive location the ".." row navigates to. */
    public static boolean goUp(MainFilesArrayAdapter host, boolean blink) {
        host.context.clearGreen(host.pane1);
        host.context.setSelectedPane(host.pane1 ? 1 : 2);
        if (host.isSearchResultsMode) {
            Haptics.perform(host.context.getWindow().getDecorView(), Haptics.Event.NAVIGATION);
            host.context.clearSearchResults(host.pane1);
            return true;
        }
        if (host.isInZip) {
            if (host.upZipFile == null) return false;
            Haptics.perform(host.context.getWindow().getDecorView(), Haptics.Event.NAVIGATION);
            if (host.upZipPath == null) {
                final String exitedName = host.upZipFile.getName();
                LeaveArchiveOps.leaveArchive(host.context, host.upZipFile, host.pane1, blink ? exitedName : null);
            } else {
                String currentPath = host.currentZipPath != null ? host.currentZipPath : "";
                String clean = currentPath.endsWith("/") ? currentPath.substring(0, currentPath.length() - 1) : currentPath;
                int slash = clean.lastIndexOf('/');
                final String exitedName = slash >= 0 ? clean.substring(slash + 1) : clean;
                host.context.loadZipFolderInPane(host.upZipFile, host.upZipPath, host.pane1, true);
                if (blink && !exitedName.isEmpty()) host.context.focusAndBlinkItem(host.pane1, exitedName);
            }
            return true;
        }
        File current = host.context.paneFolder(host.pane1);
        File target = host.upFile;
        boolean virtualOriginResolved = false;
        if (BootInspectManager.isBootInspectFolder(current)) {
            BootInspectManager.checkAndRepackIfNeeded(host.context, current, host.pane1);
            if (BootInspectManager.navigateExitIfRoot(host.context, current, host.pane1)) return true;
            File resolved = BootInspectManager.getParentOrImageOrigin(current);
            if (resolved != null) { target = resolved; virtualOriginResolved = true; }
        } else if (SystemImageMountManager.isMountedFolder(current)) {
            if (SystemImageMountManager.navigateExitIfRoot(host.context, current, host.pane1)) return true;
            File resolved = SystemImageMountManager.getParentOrImageOrigin(current);
            if (resolved != null && !resolved.equals(current.getParentFile())) {
                target = resolved;
                virtualOriginResolved = true;
                SystemImageMountManager.checkUnmountOnExit(host.context, current);
            }
        }
        if (target == null && current != null) {
            target = current.getParentFile();
        }
        if (target == null || target.equals(current)) {
            return false;
        }
        if (!virtualOriginResolved && !(current instanceof SafFile)) {
            PrivilegeManager.Backend backend = PrivilegeManager.Files.fileBackend(host.context);
            boolean rootBrowse = backend == PrivilegeManager.Backend.ROOT;
            String targetPath = target.getAbsolutePath();
            // Android/data, Android/obb and Android/media are traverse-only
            // under scoped storage: File.canRead() is always false for them,
            // yet the folder loader lists them fine (Shizuku/top-level path).
            // Treating them as unreadable here silently killed Back navigation
            // out of <pkg>/cache and friends. The loader's own eligibility
            // check (isTopLevel) is the source of truth instead of canRead.
            boolean loaderListable = backend != PrivilegeManager.Backend.NONE
                    && PrivilegeManager.Shizuku.isTopLevel(targetPath);
            boolean shizukuAllowed = backend == PrivilegeManager.Backend.SHIZUKU
                    && PathGuards.isShizukuUpTarget(targetPath, PrivilegeManager.Shizuku.isAllowed(targetPath));
            // canRead() is a FUSE stat on privileged backends and its result
            // is ignored by canStepUpTo exactly when rootBrowse, loaderListable,
            // or (shizukuAllowed && target != "/storage") — skip the call there
            // ("/storage" is the one target where the guard does consult it).
            boolean targetCanRead = false;
            if (rootBrowse || loaderListable
                    || (shizukuAllowed && !"/storage".equals(PathGuards.normalizePath(targetPath)))) {
                targetCanRead = true;
            } else {
                try { targetCanRead = target.canRead(); } catch (Exception ignored) {}
            }
            String currentPath = current != null ? current.getAbsolutePath() : null;
            if (!PathGuards.canStepUpTo(currentPath, targetPath,
                    rootBrowse, targetCanRead || loaderListable, shizukuAllowed)) {
                return false;
            }
        }
        Haptics.perform(host.context.getWindow().getDecorView(), Haptics.Event.NAVIGATION);
        final String exitedName = current != null ? current.getName() : null;
        host.context.loadFolderInPaneAsync(target, host.pane1, true, () -> {
            if (blink && exitedName != null) {
                host.context.focusAndBlinkItem(host.pane1, exitedName);
            }
        });
        return true;
    }

    /** True when the row at {@code position} is the synthetic parent entry. */
    public static boolean isUpRow(MainFilesArrayAdapter host, int position) {
        return position == 0;
    }

    public static int findPositionByName(MainFilesArrayAdapter host, String name) {
        if (name == null) return -1;
        for (int i = 0; i < host.values.length; i++) {
            if (isUpRow(host, i)) continue;
            Object o = host.values[i];
            String n = null;
            if (o instanceof File) n = ((File) o).getName();
            else if (o instanceof ZipEntryInfo) n = ((ZipEntryInfo) o).getName();
            if (name.equals(n)) return i;
        }
        return -1;
    }

    public static Object[] getNewValues(Object[] values, File parentFile) {
        Object[] letUpDir = new File[values.length + 1];
        letUpDir[0] = parentFile;
        System.arraycopy(values, 0, letUpDir, 1, values.length);
        return letUpDir;
    }

    public static File[] getOldValues(MainFilesArrayAdapter host) {
        int newLength = host.values.length - 1;
        File[] oldValues = new File[newLength];
        System.arraycopy(host.values, 1, oldValues, 0, newLength);
        return oldValues;
    }
}
