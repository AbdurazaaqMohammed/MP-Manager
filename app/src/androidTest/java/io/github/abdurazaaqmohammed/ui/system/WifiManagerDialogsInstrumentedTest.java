package io.github.abdurazaaqmohammed.ui.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;

import com.google.android.material.button.MaterialButton;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.util.net.DnsManager;
import io.github.abdurazaaqmohammed.util.net.WifiPasswordUtil;
import io.github.abdurazaaqmohammed.ui.system.WifiManagerActivity;

/**
 * WifiManagerActivity dialog/feedback tail: add-profile, tile-help and QR
 * dialogs on `BaseDialog` with builder-context bodies, bounded scrolls and
 * app-font chrome, driven reflectively over the real activity. The
 * root-grant dialog shares the verified construction but needs a rooted
 * device and is not driven here. DNS row shortcut/delete icon buttons
 * carry content descriptions and 48dp targets.
 */
@SdkSuppress(minSdkVersion = 29)
public class WifiManagerDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private WifiManagerActivity host;
    private String createdProfileId;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so the activity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "wifi-dialogs-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            java.nio.file.Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        host = (WifiManagerActivity) instrumentation.startActivitySync(
                new Intent(context, WifiManagerActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        if (createdProfileId != null) {
            DnsManager.removeCustom(host, createdProfileId);
            createdProfileId = null;
        }
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fontFile != null) fontFile.delete();
    }

    @Test public void addProfileDialogChromeEmptyGuardAndSave() throws Exception {
        int profilesBefore = DnsManager.getProfiles(host).size();

        invokeHost("showAddProfile");
        View dialog = pollByTitle(context.getString(R.string.wifi_new_profile), 30_000);
        assertNotNull("Add-profile dialog shown", dialog);
        pollUntil(() -> all(dialog, EditText.class).size() >= 2, "Profile fields rendered");
        List<EditText> fields = all(dialog, EditText.class);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "add-profile title");
            assertAppFont(dialog.findViewById(android.R.id.button1), "save button");
            assertAppFont(dialog.findViewById(android.R.id.button2), "cancel button");
            assertAppFont(fields.get(0), "name field");
            assertAppFont(fields.get(1), "host field");
            assertTrue("Form built under the dialog builder context",
                    fields.get(0).getContext() != host);
        });
        pollUntil(() -> {
            Button save = dialog.findViewById(android.R.id.button1);
            Button cancel = dialog.findViewById(android.R.id.button2);
            return save != null && cancel != null && save.isLaidOut() && cancel.isLaidOut()
                    && save.getHeight() >= dp48() && cancel.getHeight() >= dp48();
        }, "Add-profile buttons at least 48dp");

        NestedScrollView scroll = climbScroll(fields.get(0));
        assertNotNull("Bounded add-profile body present", scroll);
        pollUntil(() -> scroll.getHeight() > 0 && scroll.isLaidOut(), "Add-profile body laid out");
        int cap55 = Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.55f);
        instrumentation.runOnMainSync(() -> assertTrue("Add-profile body within the 55% cap (height="
                        + scroll.getHeight() + ", cap=" + cap55 + ")",
                scroll.getHeight() <= cap55 + 2));

        // Empty fields: nothing saved (existing dismiss-on-save behavior kept).
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
        Thread.sleep(400);
        assertEquals("Empty save adds no profile", profilesBefore,
                DnsManager.getProfiles(host).size());

        invokeHost("showAddProfile");
        View again = pollByTitle(context.getString(R.string.wifi_new_profile), 30_000);
        assertNotNull("Add-profile dialog reshown", again);
        List<EditText> againFields = all(again, EditText.class);
        instrumentation.runOnMainSync(() -> {
            againFields.get(0).setText("ProbeProfile");
            againFields.get(1).setText("dns.probe.example");
        });
        clickButton(again, android.R.id.button1);
        awaitDetached(again);
        pollUntil(() -> DnsManager.getProfiles(host).stream()
                        .anyMatch(p -> "ProbeProfile".equals(p.name)),
                "Saved profile persisted");
        for (DnsManager.DnsProfile profile : DnsManager.getProfiles(host)) {
            if ("ProbeProfile".equals(profile.name)) createdProfileId = profile.id;
        }
        assertNotNull("Created profile id captured", createdProfileId);
    }

    @Test public void dnsRowIconButtonsLabeledAnd48dp() throws Exception {
        DnsManager.addCustom(host, "ProbeDnsIcons", "1.1.1.1");
        for (DnsManager.DnsProfile profile : DnsManager.getProfiles(host)) {
            if ("ProbeDnsIcons".equals(profile.name)) createdProfileId = profile.id;
        }
        assertNotNull("Created profile id captured", createdProfileId);
        invokeHost("refreshDns");
        String shortcutLabel = context.getString(R.string.plugin_create_shortcut);
        String deleteLabel = context.getString(R.string.delete);
        pollUntil(() -> findByContentDescription(
                        host.getWindow().getDecorView(), shortcutLabel) != null,
                "Shortcut icon labeled");
        pollUntil(() -> findByContentDescription(
                        host.getWindow().getDecorView(), deleteLabel) != null,
                "Delete icon labeled");
        instrumentation.runOnMainSync(() -> {
            View shortcut = findByContentDescription(
                    host.getWindow().getDecorView(), shortcutLabel);
            assertNotNull("Shortcut icon present", shortcut);
            assertTrue("Shortcut target >= 48dp: " + shortcut.getWidth() + "x"
                            + shortcut.getHeight(),
                    shortcut.getWidth() >= dp48() && shortcut.getHeight() >= dp48());
            View delete = findByContentDescription(
                    host.getWindow().getDecorView(), deleteLabel);
            assertNotNull("Delete icon present", delete);
            assertTrue("Delete target >= 48dp: " + delete.getWidth() + "x"
                            + delete.getHeight(),
                    delete.getWidth() >= dp48() && delete.getHeight() >= dp48());
        });
    }

    private ImageView findByContentDescription(View root, String description) {
        for (ImageView candidate : all(root, ImageView.class)) {
            if (candidate.getContentDescription() != null
                    && description.contentEquals(candidate.getContentDescription())) {
                return candidate;
            }
        }
        return null;
    }

    @Test public void tileHelpDialogChrome() throws Exception {
        Assume.assumeTrue("Fallback tile-help dialog only below API 33",
                Build.VERSION.SDK_INT < 33);
        invokeHost("showTileHelp");
        View dialog = pollByTitle(context.getString(R.string.wifi_tile_title), 30_000);
        assertNotNull("Tile-help dialog shown", dialog);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "tile title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Tile-help message present", message);
            assertEquals("Long-form tile guidance below API 33",
                    context.getString(R.string.wifi_tile_msg_long), message.getText().toString());
            assertAppFont(message, "tile message");
            assertAppFont(dialog.findViewById(android.R.id.button1), "tile OK");
        });
        pollUntil(() -> {
            Button ok = dialog.findViewById(android.R.id.button1);
            return ok != null && ok.isLaidOut() && ok.getHeight() >= dp48();
        }, "Tile-help OK at least 48dp");

        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
    }

    @Test public void qrDialogChromeAndCopyContract() throws Exception {
        WifiPasswordUtil.WifiEntry entry =
                new WifiPasswordUtil.WifiEntry("ProbeNet", "secret123", "WPA2");
        invokeHost("showWifiQr", new Class<?>[]{WifiPasswordUtil.WifiEntry.class}, entry);
        View dialog = pollByTitle(context.getString(R.string.wifi_share_wifi), 30_000);
        assertNotNull("QR dialog shown", dialog);
        TextView ssid = findTextExact(dialog, "ProbeNet");
        assertNotNull("SSID line rendered", ssid);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "QR title");
            assertAppFont(ssid, "QR SSID line");
            assertAppFont(dialog.findViewById(android.R.id.button1), "QR share button");
            assertAppFont(dialog.findViewById(android.R.id.button3), "QR save-image button");
            assertAppFont(dialog.findViewById(android.R.id.button2), "QR cancel button");
            TextView security = findTextContaining(dialog, "WPA2");
            assertNotNull("Security line rendered", security);
        });
        pollUntil(() -> {
            Button share = dialog.findViewById(android.R.id.button1);
            Button save = dialog.findViewById(android.R.id.button3);
            Button cancel = dialog.findViewById(android.R.id.button2);
            return share != null && save != null && cancel != null
                    && share.isLaidOut() && save.isLaidOut() && cancel.isLaidOut()
                    && share.getHeight() >= dp48() && save.getHeight() >= dp48()
                    && cancel.getHeight() >= dp48();
        }, "QR buttons at least 48dp");

        NestedScrollView scroll = climbScroll(ssid);
        assertNotNull("Bounded QR body present", scroll);
        pollUntil(() -> scroll.getHeight() > 0 && scroll.isLaidOut(), "QR body laid out");
        int cap55 = Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.55f);
        instrumentation.runOnMainSync(() -> assertTrue("QR body within the 55% cap (height="
                        + scroll.getHeight() + ", cap=" + cap55 + ")",
                scroll.getHeight() <= cap55 + 2));

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);

        invokeHost("copyPlain", new Class<?>[]{String.class, String.class}, "wifi", "probe-value");
        pollUntil(() -> {
            ClipboardManager cm = (ClipboardManager) context
                    .getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return false;
            ClipData clip = cm.getPrimaryClip();
            return clip != null && clip.getItemCount() > 0
                    && clip.getItemAt(0).getText() != null
                    && "probe-value".contentEquals(clip.getItemAt(0).getText().toString());
        }, "Plain copy lands on the clipboard");
    }

    @Test public void copyAndShareMenusViaPopupMenus() throws Exception {
        // Wait for the unrooted load to settle, then seed one visible entry.
        pollUntil(() -> findTextExact(host.getWindow().getDecorView(),
                        context.getString(R.string.wifi_root_needed_passwords)) != null,
                "Password load settled");
        instrumentation.runOnMainSync(() -> {
            List<WifiPasswordUtil.WifiEntry> visible = fieldValue("passVisible");
            visible.add(new WifiPasswordUtil.WifiEntry("ProbeNet", "secret123", "WPA2"));
            BaseAdapter adapter = fieldValue("passAdapter");
            assertNotNull("Password adapter present", adapter);
            adapter.notifyDataSetChanged();
        });
        pollUntil(() -> {
            ListView list = fieldValue("passList");
            return list != null && list.getChildCount() > 0 && list.getChildAt(0).isLaidOut();
        }, "Seeded password row laid out");
        View row = fieldValue("passList");
        row = ((ListView) row).getChildAt(0);

        // Copy menu (PopupMenus): password-only lands on the clipboard.
        MaterialButton copyButton = findButtonExact(row, context.getString(android.R.string.copy));
        assertNotNull("Copy button present", copyButton);
        instrumentation.runOnMainSync(() -> assertTrue("Copy button click handled",
                copyButton.performClick()));
        View copyPopup = pollPopup(context.getString(R.string.wifi_password_only));
        clickListItem(copyPopup, 1);
        pollUntil(() -> {
            ClipboardManager cm = (ClipboardManager) context
                    .getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return false;
            ClipData clip = cm.getPrimaryClip();
            return clip != null && clip.getItemCount() > 0
                    && clip.getItemAt(0).getText() != null
                    && "secret123".contentEquals(clip.getItemAt(0).getText().toString());
        }, "Password-only copy lands on the clipboard");

        // Share menu (PopupMenus): QR entry opens the migrated QR dialog.
        MaterialButton shareButton = findButtonExact(row, context.getString(R.string.share));
        assertNotNull("Share button present", shareButton);
        instrumentation.runOnMainSync(() -> assertTrue("Share button click handled",
                shareButton.performClick()));
        View sharePopup = pollPopup(context.getString(R.string.wifi_qr_code));
        clickListItem(sharePopup, 0);
        View qr = pollByTitle(context.getString(R.string.wifi_share_wifi), 30_000);
        assertNotNull("QR dialog opened from the share menu", qr);
        clickButton(qr, android.R.id.button2);
        awaitDetached(qr);
    }

    private View pollPopup(String itemText) throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        pollUntil(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                if (findTextExact(root, itemText) != null) {
                    found.set(root);
                    return true;
                }
            }
            return false;
        }, "Popup menu shown with item: " + itemText);
        return found.get();
    }

    private void clickListItem(View dialog, int index) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ListView list = all(dialog, ListView.class).stream().findFirst().orElse(null);
            assertNotNull("Popup list present", list);
            assertTrue("Popup has item " + index, list.getChildCount() > index);
            assertTrue("Popup item click handled",
                    list.performItemClick(list.getChildAt(index), index, index));
        });
        instrumentation.waitForIdleSync();
    }

    private MaterialButton findButtonExact(View root, String text) {
        for (MaterialButton button : all(root, MaterialButton.class)) {
            if (button.getText() != null && text.contentEquals(button.getText())) {
                return button;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private <T> T fieldValue(String name) {
        try {
            java.lang.reflect.Field field =
                    WifiManagerActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(host);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void invokeHost(String name, Class<?>[] types, Object... args) throws Exception {
        Method method = WifiManagerActivity.class.getDeclaredMethod(name, types);
        method.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                method.invoke(host, args);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private void invokeHost(String name) throws Exception {
        invokeHost(name, new Class<?>[]{});
    }

    private int dp48() {
        return Math.round(48 * context.getResources().getDisplayMetrics().density);
    }

    private NestedScrollView climbScroll(View from) {
        View cursor = from;
        while (cursor != null) {
            if (cursor instanceof NestedScrollView found) return found;
            cursor = cursor.getParent() instanceof View parent ? parent : null;
        }
        return null;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                if (title.contentEquals(candidate.getText())) return root;
            }
            if (timeoutMs <= 1) return null;
            Thread.sleep(150);
        }
        return null;
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(150);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        throw new AssertionError("Dialog dismissed");
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                android.graphics.Typeface.create(font, style), actual);
    }

    private TextView findTextExact(View root, String text) {
        for (TextView candidate : all(root, TextView.class)) {
            if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                return candidate;
            }
        }
        return null;
    }

    private TextView findTextContaining(View root, String needle) {
        for (TextView candidate : all(root, TextView.class)) {
            if (candidate.getText() != null
                    && candidate.getText().toString().contains(needle)) {
                return candidate;
            }
        }
        return null;
    }

    private static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof Activity act ? act : null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (root == null) return result;
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(all(group.getChildAt(i), type));
            }
        }
        return result;
    }

    private String shellRead(String command) throws Exception {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            int read;
            StringBuilder out = new StringBuilder();
            while ((read = input.read(buffer)) != -1) {
                out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            }
            return out.toString().trim();
        }
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean flag) edit.putBoolean(entry.getKey(), flag);
            else if (value instanceof Integer number) edit.putInt(entry.getKey(), number);
            else if (value instanceof Long number) edit.putLong(entry.getKey(), number);
            else if (value instanceof Float number) edit.putFloat(entry.getKey(), number);
            else if (value instanceof String text) edit.putString(entry.getKey(), text);
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
