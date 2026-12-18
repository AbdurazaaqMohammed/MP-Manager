package io.github.abdurazaaqmohammed.privilege.internal;

import io.github.abdurazaaqmohammed.privilege.internal.RootManager;

import io.github.abdurazaaqmohammed.privilege.internal.ShizukuManager;
import io.github.abdurazaaqmohammed.util.net.DnsManager;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.data.prefs.WorkingModePrefs;

import android.app.AppOpsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.text.TextUtils;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.List;

import io.github.ratul.topactivity.utils.PermissionUtil;
import io.github.abdurazaaqmohammed.data.prefs.PrivilegeChannelPrefs;

public class RootPermissionHelper {
    private static final String ACCESSIBILITY_SERVICE = "io.github.ratul.topactivity.services.AccessibilityMonitoringService";

    public static boolean hasUsageAccess(Context context) {
        try {
            AppOpsManager ops = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
            if (ops == null) return false;
            int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.getPackageName());
            if (mode == AppOpsManager.MODE_DEFAULT) {
                return context.checkCallingOrSelfPermission("android.permission.PACKAGE_USAGE_STATS") == PackageManager.PERMISSION_GRANTED;
            }
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean hasOverlay(Context context) {
        try {
            if (Build.VERSION.SDK_INT >= 23) return Settings.canDrawOverlays(context);
        } catch (Exception ignored) {
        }
        return true;
    }

    public static boolean hasAccessibility(Context context) {
        return hasAccessibilityFor(context, ACCESSIBILITY_SERVICE);
    }

    public static boolean hasAccessibilityFor(Context context, String serviceClass) {
        if (context == null || serviceClass == null || serviceClass.isEmpty()) return false;
        String target = serviceClass.contains("/")
                ? serviceClass
                : new ComponentName(context.getPackageName(), serviceClass).flattenToString();
        String targetShort = serviceClass.contains("/")
                ? serviceClass
                : new ComponentName(context.getPackageName(), serviceClass).flattenToShortString();
        try {
            int enabled = 0;
            try {
                enabled = Settings.Secure.getInt(context.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED);
            } catch (Exception ignored) {
            }
            if (enabled != 1) return false;
            String active = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (TextUtils.isEmpty(active)) return false;
            // Accept the long and the short flattened component forms.
            for (String part : active.split(":")) {
                if (target.equalsIgnoreCase(part.trim())
                        || targetShort.equalsIgnoreCase(part.trim())) return true;
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isRootShellReady(Context context) {
        try {
            RootManager rm = RootManager.getInstance(context);
            try {
                rm.autoEnableRootIfAvailable();
            } catch (Exception ignored) {
            }
            // Channel switch first (short-circuit): never exec su unless the
            // root channel is enabled. autoEnable above is pref-gated/off.
            if (!PrivilegeChannelPrefs.enabled(context, PrivilegeChannelPrefs.Channel.ROOT)) return false;
            return rm.isRootMode() && rm.isRootAvailable();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isShizukuShellReady(Context context) {
        try {
            boolean shizukuEnabled = false;
            try {
                shizukuEnabled = PrivilegeChannelPrefs.enabled(context, PrivilegeChannelPrefs.Channel.SHIZUKU);
            } catch (Exception ignored) {
            }
            return shizukuEnabled && ShizukuManager.ready();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean hasElevatedShell(Context context) {
        return isRootShellReady(context) || isShizukuShellReady(context);
    }

    public static boolean hasAllInspector(Context context) {
        return hasUsageAccess(context) && hasOverlay(context) && hasAccessibility(context);
    }

    public static boolean grantViaRoot(Context context, String command) {
        if (!isRootShellReady(context)) return shizukuGrant(context, command);
        try {
            ShellSession.ShellResult r = RootManager.getInstance(context).execute(command, 15);
            if (r.isSuccess()) return true;
        } catch (Exception ignored) {
        }
        return shizukuGrant(context, command);
    }

    private static boolean shizukuGrant(Context context, String command) {
        try {
            if (!isShizukuShellReady(context)) return false;
            if (Looper.myLooper() == Looper.getMainLooper()) {
                return ShizukuManager.shellOkFast(context, command, 15);
            }
            return ShizukuManager.shellOk(context, command, 15);
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean grantUsageAccessViaRoot(Context context) {
        return grantViaRoot(context, "appops set " + context.getPackageName() + " GET_USAGE_STATS allow");
    }

    public static boolean grantOverlayViaRoot(Context context) {
        return grantViaRoot(context, "appops set " + context.getPackageName() + " SYSTEM_ALERT_WINDOW allow");
    }

    public static boolean grantWriteSecureViaRoot(Context context) {
        return grantViaRoot(context, "pm grant " + context.getPackageName() + " android.permission.WRITE_SECURE_SETTINGS");
    }

    public static boolean enableAccessibilityViaRoot(Context context) {
        return enableAccessibilityForViaElevated(context, ACCESSIBILITY_SERVICE);
    }

    public static boolean enableAccessibilityForViaElevated(Context context, String serviceClass) {
        if (context == null || serviceClass == null || serviceClass.isEmpty()) return false;
        if (!hasElevatedShell(context)) return false;
        try {
            String flat = serviceClass.contains("/")
                    ? serviceClass
                    : new ComponentName(context.getPackageName(), serviceClass).flattenToString();
            String current = "";
            try {
                String c = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
                if (c != null) current = c;
            } catch (Exception ignored) {
            }
            String updated = current;
            boolean found = false;
            if (!TextUtils.isEmpty(current)) {
                for (String part : current.split(":")) {
                    if (flat.equalsIgnoreCase(part.trim())) {
                        found = true;
                        break;
                    }
                }
            }
            if (!found) updated = TextUtils.isEmpty(current) ? flat : current + ":" + flat;
            boolean ok1 = grantViaRoot(context, "settings put secure enabled_accessibility_services " + ShellQuote.quoteForSh(updated));
            boolean ok2 = grantViaRoot(context, "settings put secure accessibility_enabled 1");
            return ok1 && ok2;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean disableAccessibilityViaRoot(Context context) {
        return disableAccessibilityForViaElevated(context, ACCESSIBILITY_SERVICE);
    }

    public static boolean disableAccessibilityForViaElevated(Context context, String serviceClass) {
        if (context == null || serviceClass == null || serviceClass.isEmpty()) return false;
        try {
            if (!hasAccessibilityFor(context, serviceClass)) return true;
            if (!hasElevatedShell(context)) return false;
            ComponentName component = serviceClass.contains("/")
                    ? null
                    : new ComponentName(context.getPackageName(), serviceClass);
            String flat = component != null ? component.flattenToString() : serviceClass;
            String flatShort = component != null ? component.flattenToShortString() : serviceClass;
            String current = Settings.Secure.getString(context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            String updated = removeServiceFromListBothForms(current, flat, flatShort);
            if (updated.isEmpty()) {
                boolean deleted = grantViaRoot(context,
                        "settings delete secure enabled_accessibility_services");
                if (!deleted) {
                    deleted = grantViaRoot(context,
                            "settings put secure enabled_accessibility_services ''");
                }
                boolean disabled = grantViaRoot(context,
                        "settings put secure accessibility_enabled 0");
                return deleted && disabled && !hasAccessibilityFor(context, serviceClass);
            }
            boolean put = grantViaRoot(context,
                    "settings put secure enabled_accessibility_services "
                            + ShellQuote.quoteForSh(updated));
            return put && !hasAccessibilityFor(context, serviceClass);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Removes every matching component from an Android enabled-services list.
     * Other services keep their original order.
     */
    public static String removeServiceFromList(String current, String flat) {
        if (TextUtils.isEmpty(current) || TextUtils.isEmpty(flat)) {
            return current == null ? "" : current;
        }
        List<String> kept = new ArrayList<>();
        boolean removed = false;
        for (String part : current.split(":")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) continue;
            if (trimmed.equalsIgnoreCase(flat)) {
                removed = true;
                continue;
            }
            kept.add(trimmed);
        }
        if (!removed) return current;
        StringBuilder joined = new StringBuilder();
        for (String service : kept) {
            if (joined.length() > 0) joined.append(':');
            joined.append(service);
        }
        return joined.toString();
    }

    /** Removes the long and short flattened forms of one component. */
    static String removeServiceFromListBothForms(String current, String flat, String flatShort) {
        return removeServiceFromList(removeServiceFromList(current, flat), flatShort);
    }

    public static boolean tryAutoGrantInspector(Context context) {
        if (!hasElevatedShell(context)) return false;
        try {
            if (!hasUsageAccess(context)) grantUsageAccessViaRoot(context);
        } catch (Exception ignored) {
        }
        try {
            if (!hasOverlay(context)) grantOverlayViaRoot(context);
        } catch (Exception ignored) {
        }
        try {
            if (!hasAccessibility(context)) enableAccessibilityViaRoot(context);
        } catch (Exception ignored) {
        }
        try {
            if (!DnsManager.canWriteDirect(context)) grantWriteSecureViaRoot(context);
        } catch (Exception ignored) {
        }
        return hasUsageAccess(context) && hasAccessibility(context);
    }

    public static boolean ensureUsageAccess(AppCompatActivity activity) {
        if (hasUsageAccess(activity)) return true;
        if (grantUsageAccessViaRoot(activity) && hasUsageAccess(activity)) return true;
        try {
            PermissionUtil.requestUsageStatsPermission(activity);
        } catch (Exception ignored) {
        }
        return false;
    }
}
