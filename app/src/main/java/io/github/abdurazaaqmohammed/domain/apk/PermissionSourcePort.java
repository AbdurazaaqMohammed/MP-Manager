package io.github.abdurazaaqmohammed.domain.apk;

import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;

/**
 * Thin permission-source queries over PackageManager.
 *
 * <p>Implementations are pass-through adapters: they do not swallow
 * exceptions, so caller catch blocks keep their exact semantics.
 * {@link #getPermissionInfo} throws {@link PackageManager.NameNotFoundException}
 * when the permission is absent.
 */
public interface PermissionSourcePort {

    PermissionInfo getPermissionInfo(String permissionName, int flags)
            throws PackageManager.NameNotFoundException;

    CharSequence loadPermissionLabel(PermissionInfo info);

    CharSequence loadPermissionDescription(PermissionInfo info);
}