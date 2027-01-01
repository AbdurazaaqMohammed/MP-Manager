package io.github.abdurazaaqmohammed.util.net;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.provider.Settings;
import android.service.quicksettings.TileService;

import androidx.preference.PreferenceManager;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.github.abdurazaaqmohammed.util.text.ShellQuote;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeChannelPrefsPort;
import io.github.abdurazaaqmohammed.util.misc.CorePortsHolder;

public class DnsManager {

    /** DNS texts; the composition root binds them via {@link #setTexts}. */
    private static volatile java.util.function.Supplier<DnsTexts> texts =
            () -> { throw new IllegalStateException("DnsTexts not bound"); };

    /** Binds the DNS texts at the composition root. */
    public static void setTexts(java.util.function.Supplier<DnsTexts> supplier) { texts = supplier; }

    /**
     * Feedback and shortcut-icon surface. The ui adapter implements it at
     * the composition root so this class does not import the ui layer.
     */
    public interface UiPort {
        /** Shows the in-place feedback bar for one activity. */
        void feedback(Activity activity, CharSequence message);

        /** Builds the pinned-shortcut icon with the app glyph resources. */
        Icon dnsShortcutIcon(Activity activity);
    }

    /** Ui port; the composition root binds the ui adapter via {@link #setUiPort}. */
    private static volatile UiPort uiPort;

    /** Binds the ui port at the composition root. */
    public static void setUiPort(UiPort port) { uiPort = port; }

    /** The bound ui port. Throws before the composition root runs. */
    private static UiPort uiPort() {
        UiPort port = uiPort;
        if (port == null) throw new IllegalStateException("DnsManager.UiPort not bound");
        return port;
    }
    public static final String APPLY_ACTION = "io.github.abdurazaaqmohammed.MPManager.APPLY_DNS_PROFILE";
    public static final String EXTRA_PROFILE_ID = "profile_id";
    private static final String PREFS_CUSTOM = "dns_custom_profiles";
    private static final String PREFS_ACTIVE = "dns_active_profile";

    public static class DnsProfile {
        public final String id;
        public final String name;
        public final String mode;
        public final String hostname;

        public DnsProfile(String id, String name, String mode, String hostname) {
            this.id = id;
            this.name = name;
            this.mode = mode;
            this.hostname = hostname == null ? "" : hostname;
        }

        public String describe() {
            if ("off".equals(mode)) return "Off";
            if ("opportunistic".equals(mode)) return "Automatic";
            return hostname == null || hostname.isEmpty() ? "Hostname" : hostname;
        }
    }

    public static List<DnsProfile> builtins() {
        List<DnsProfile> list = new ArrayList<>();
        list.add(new DnsProfile("off", "Off", "off", ""));
        list.add(new DnsProfile("auto", "Automatic", "opportunistic", ""));
        list.add(new DnsProfile("cloudflare", "Cloudflare", "hostname", "one.one.one.one"));
        list.add(new DnsProfile("google", "Google", "hostname", "dns.google"));
        list.add(new DnsProfile("adguard", "AdGuard", "hostname", "dns.adguard-dns.com"));
        list.add(new DnsProfile("quad9", "Quad9", "hostname", "dns.quad9.net"));
        list.add(new DnsProfile("opendns", "OpenDNS", "hostname", "doh.opendns.com"));
        return list;
    }

    public static List<DnsProfile> getProfiles(Context context) {
        List<DnsProfile> all = new ArrayList<>(builtins());
        try {
            String saved = PreferenceManager.getDefaultSharedPreferences(context).getString(PREFS_CUSTOM, "[]");
            List<DnsProfile> custom = new Gson().fromJson(saved, new TypeToken<List<DnsProfile>>() {
            }.getType());
            if (custom != null) all.addAll(custom);
        } catch (Exception ignored) {
        }
        return all;
    }

    public static DnsProfile findProfile(Context context, String id) {
        if (id == null) return null;
        for (DnsProfile p : getProfiles(context)) {
            if (id.equals(p.id)) return p;
        }
        return null;
    }

    public static void addCustom(Context context, String name, String hostname) {
        List<DnsProfile> custom = new ArrayList<>();
        try {
            String saved = PreferenceManager.getDefaultSharedPreferences(context).getString(PREFS_CUSTOM, "[]");
            List<DnsProfile> loaded = new Gson().fromJson(saved, new TypeToken<List<DnsProfile>>() {
            }.getType());
            if (loaded != null) custom.addAll(loaded);
        } catch (Exception ignored) {
        }
        custom.add(new DnsProfile("custom_" + UUID.randomUUID().toString().substring(0, 8), name, "hostname", hostname));
        PreferenceManager.getDefaultSharedPreferences(context).edit().putString(PREFS_CUSTOM, new Gson().toJson(custom)).apply();
    }

    public static void removeCustom(Context context, String id) {
        List<DnsProfile> custom = new ArrayList<>();
        try {
            String saved = PreferenceManager.getDefaultSharedPreferences(context).getString(PREFS_CUSTOM, "[]");
            List<DnsProfile> loaded = new Gson().fromJson(saved, new TypeToken<List<DnsProfile>>() {
            }.getType());
            if (loaded != null) custom.addAll(loaded);
        } catch (Exception ignored) {
        }
        List<DnsProfile> kept = new ArrayList<>();
        for (DnsProfile p : custom) {
            if (!id.equals(p.id)) kept.add(p);
        }
        PreferenceManager.getDefaultSharedPreferences(context).edit().putString(PREFS_CUSTOM, new Gson().toJson(kept)).apply();
    }

    public static boolean isCustomId(String id) {
        return id != null && id.startsWith("custom_");
    }

    public static String currentMode(Context context) {
        try {
            String mode = Settings.Global.getString(context.getContentResolver(), "private_dns_mode");
            return mode == null ? "" : mode;
        } catch (Exception e) {
            return "";
        }
    }

    public static String currentHostname(Context context) {
        try {
            String host = Settings.Global.getString(context.getContentResolver(), "private_dns_specifier");
            return host == null ? "" : host;
        } catch (Exception e) {
            return "";
        }
    }

    public static DnsProfile matchingProfile(Context context) {
        String mode = currentMode(context);
        String host = currentHostname(context);
        for (DnsProfile p : getProfiles(context)) {
            if (p.mode.equals(mode)) {
                if (!"hostname".equals(mode)) return p;
                if (p.hostname.equalsIgnoreCase(host)) return p;
            }
        }
        return null;
    }

    public static boolean canWriteDirect(Context context) {
        if (Build.VERSION.SDK_INT < 23) return false;
        try {
            return context.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean applyProfile(Context context, DnsProfile profile) {
        if (profile == null) return false;
        if (canWriteDirect(context)) {
            try {
                Settings.Global.putString(context.getContentResolver(), "private_dns_mode", profile.mode);
                Settings.Global.putString(context.getContentResolver(), "private_dns_specifier", profile.hostname == null ? "" : profile.hostname);
                rememberActive(context, profile.id);
                requestTileRefresh(context);
                return true;
            } catch (Exception ignored) {
            }
        }
        try {
            try {
                PrivilegeManager.Root.autoEnableRootIfAvailable(context);
            } catch (Exception ignored) {
            }
            if (PrivilegeManager.Root.isRootAvailable(context)
                    && pcChannelPrefs().enabled(context, PrivilegeChannelPrefsPort.Channel.ROOT)) {
                String mode = validDnsMode(profile.mode);
                String host = validDnsHostname(profile.hostname);
                if (mode == null || host == null) return false;
                ShellSession.ShellResult r1 = PrivilegeManager.Root.execute(context, "settings put global private_dns_mode " + ShellQuote.quoteForSh(mode), 10);
                ShellSession.ShellResult r2 = PrivilegeManager.Root.execute(context, "settings put global private_dns_specifier " + ShellQuote.quoteForSh(host), 10);
                if (r1.isSuccess() && r2.isSuccess()) {
                    rememberActive(context, profile.id);
                    requestTileRefresh(context);
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        try {
            if (runShizukuSettingsPut(context, "private_dns_mode", profile.mode)
                    && runShizukuSettingsPut(context, "private_dns_specifier", profile.hostname == null ? "" : profile.hostname)) {
                rememberActive(context, profile.id);
                requestTileRefresh(context);
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static boolean runShizukuSettingsPut(Context context, String key, String value) {
        try {
            if (!PrivilegeManager.Shizuku.ready()) return false;
            if (!"private_dns_mode".equals(key) && !"private_dns_specifier".equals(key)) return false;
            String checked = "private_dns_mode".equals(key) ? validDnsMode(value) : validDnsHostname(value);
            if (checked == null) return false;
            return PrivilegeManager.Shizuku.shellOk(context, "settings put global " + key + " " + ShellQuote.quoteForSh(checked), 10);
        } catch (Exception e) {
            return false;
        }
    }

    private static String validDnsMode(String mode) {
        if ("off".equals(mode) || "opportunistic".equals(mode) || "hostname".equals(mode)) return mode;
        return null;
    }

    private static String validDnsHostname(String hostname) {
        if (hostname == null) return "";
        String h = hostname.trim();
        if (h.isEmpty()) return "";
        if (h.length() > 253 || !h.matches("^[A-Za-z0-9]+([-.][A-Za-z0-9]+)*\\.?$")) return null;
        return h;
    }

    public static DnsProfile applyNextProfile(Context context) {
        List<DnsProfile> all = getProfiles(context);
        if (all.isEmpty()) return null;
        DnsProfile current = matchingProfile(context);
        int next = 0;
        if (current != null) {
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).id.equals(current.id)) {
                    next = (i + 1) % all.size();
                    break;
                }
            }
        } else {
            String active = activeId(context);
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).id.equals(active)) {
                    next = (i + 1) % all.size();
                    break;
                }
            }
        }
        DnsProfile target = all.get(next);
        return applyProfile(context, target) ? target : null;
    }

    private static void rememberActive(Context context, String id) {
        try {
            PreferenceManager.getDefaultSharedPreferences(context).edit().putString(PREFS_ACTIVE, id).apply();
        } catch (Exception ignored) {
        }
    }

    public static String activeId(Context context) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(context).getString(PREFS_ACTIVE, "auto");
        } catch (Exception e) {
            return "auto";
        }
    }

    private static void requestTileRefresh(Context context) {
        try {
            if (Build.VERSION.SDK_INT >= 24) {
                TileService.requestListeningState(context, new ComponentName(context, "io.github.abdurazaaqmohammed.ui.system.PrivateDnsTileService"));
            }
        } catch (Exception ignored) {
        }
    }

    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        uiPort().feedback(activity, message);
    }

    private static void feedback(Activity activity, @androidx.annotation.StringRes int resId) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        feedback(activity, activity.getString(resId));
    }

    public static void pinShortcut(Activity activity, DnsProfile profile) {
        if (Build.VERSION.SDK_INT < 26 || profile == null) {
            feedback(activity, texts.get().shortcutO());
            return;
        }
        try {
            ShortcutManager sm = (ShortcutManager) activity.getSystemService(Context.SHORTCUT_SERVICE);
            if (sm == null || !sm.isRequestPinShortcutSupported()) {
                feedback(activity, texts.get().pinnedUnsupported());
                return;
            }
            Intent intent = new Intent(APPLY_ACTION);
            intent.setClassName(activity.getPackageName(), "io.github.abdurazaaqmohammed.ui.system.WifiManagerActivity");
            intent.putExtra(EXTRA_PROFILE_ID, profile.id);
            ShortcutInfo info = new ShortcutInfo.Builder(activity, "dns_" + profile.id)
                    .setShortLabel(String.format(texts.get().applied(), profile.name))
                    .setLongLabel(String.format(texts.get().qsPrivateDnsX(), profile.name) + " (" + profile.describe() + ")")
                    .setIcon(uiPort().dnsShortcutIcon(activity))
                    .setIntent(intent)
                    .build();
            sm.requestPinShortcut(info, null);
        } catch (Exception e) {
            feedback(activity, texts.get().shortcutFailed());
        }
    }

    public static SharedPreferences prefs(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    /** Privilege-channel port from the composition root. */
    private static PrivilegeChannelPrefsPort pcChannelPrefs() {
        return CorePortsHolder.privilegeChannel();
    }
}
