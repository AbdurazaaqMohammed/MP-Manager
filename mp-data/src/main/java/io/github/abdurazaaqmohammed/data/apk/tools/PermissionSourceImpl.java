package io.github.abdurazaaqmohammed.data.apk.tools;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;

import io.github.abdurazaaqmohammed.domain.apk.PermissionSourcePort;

/** Data adapter for permission queries. */
public final class PermissionSourceImpl implements PermissionSourcePort {

    private final Context appContext;

    public PermissionSourceImpl(Context context) {
        Context app = context != null ? context.getApplicationContext() : null;
        this.appContext = app != null ? app : context;
    }

    @Override
    public PermissionInfo getPermissionInfo(String permissionName, int flags)
            throws PackageManager.NameNotFoundException {
        return appContext.getPackageManager().getPermissionInfo(permissionName, flags);
    }

    @Override
    public CharSequence loadPermissionLabel(PermissionInfo info) {
        return info.loadLabel(appContext.getPackageManager());
    }

    @Override
    public CharSequence loadPermissionDescription(PermissionInfo info) {
        return info.loadDescription(appContext.getPackageManager());
    }
}