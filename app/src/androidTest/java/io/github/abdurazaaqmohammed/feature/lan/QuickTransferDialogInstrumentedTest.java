package io.github.abdurazaaqmohammed.feature.lan;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.network.lan.QuickTransferDialog;

/**
 * Quick-transfer dialogs (Wave F, #251 intake): builder-context
 * construction for the peer-list sheet and the stacked manual-entry
 * dialog, bounded scroll bodies, app-font chrome (including PIN/host
 * inputs whose input-type change resets the typeface), 48dp targets for
 * the manual button, the LAN-screen row and the dialog actions, and
 * keep-open host/PIN validation. The manual leg ends in a real send
 * attempt to a closed loopback port, which must dismiss both dialogs
 * and finish through the existing progress/failure path.
 *
 * <p>The peer PIN prompt shares the same field/dialog helpers as the
 * manual dialog; it is only reachable through live mDNS discovery,
 * which the emulator cannot provide, so this class does not drive it.
 * Stacked-dialog sizing at narrow widths, discovery lifecycle and
 * recreation remain open.
 */
@SdkSuppress(minSdkVersion = 29)
public class QuickTransferDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private File fixtureDir;
    private File firstFile;
    private File secondFile;
    private File fontFile;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // filesDir, not cacheDir: MainActivity.onDestroy wipes cacheDir children.
        fixtureDir = new File(context.getFilesDir(), "quick-transfer-fixture");
        firstFile = new File(fixtureDir, "first.txt");
        secondFile = new File(fixtureDir, "second.txt");
        fontFile = new File(context.getFilesDir(), "quick-transfer-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        // MainActivity redirects to the All-files-access settings page
        // without this grant, detaching any dialog shown from it.
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        resetFixture();
    }

    @After public void tearDown() throws Exception {
        closeHost();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fixtureDir != null) deleteTree(fixtureDir);
        if (fontFile != null) fontFile.delete();
    }

    @Test public void peerSheetChromeAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme);
            instrumentation.runOnMainSync(() -> QuickTransferDialog.show(
                    host, List.of(firstFile, secondFile)));
            View sheet = pollByTitle(host.getString(R.string.quick_transfer_title), 30_000);
            assertNotNull("Quick transfer sheet shown (" + theme + ")", sheet);

            pollSheetReady(sheet);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                List<NestedScrollView> scrolls = all(sheet, NestedScrollView.class);
                assertFalse("Sheet body is a bounded scroll view (" + theme + ")",
                        scrolls.isEmpty());
                int cap55 = Math.round(
                        host.getResources().getDisplayMetrics().heightPixels * 0.55f);
                assertTrue("Sheet scroll stays within the 55% cap",
                        scrolls.get(0).getHeight() <= cap55);
                assertAppFont(sheet.findViewById(androidx.appcompat.R.id.alertTitle),
                        "sheet title");

                TextView count = textByValue(sheet,
                        host.getString(R.string.quick_transfer_items, 2));
                assertAppFont(count, "items count");
                assertEquals("Items count keeps bold style",
                        Typeface.BOLD, count.getTypeface().getStyle());
                assertAppFont(textByValue(sheet,
                        host.getString(R.string.quick_transfer_same_network)), "same-network");
                assertAppFont(statusText(sheet), "discovery status");

                MaterialButton manual = buttonByText(sheet,
                        host.getString(R.string.quick_transfer_connect_manually));
                assertAppFont(manual, "manual connect button");
                assertTrue("Manual connect button keeps a 48dp target",
                        manual.getHeight() >= dp(48));

                TextView lanScreen = textByValue(sheet,
                        host.getString(R.string.quick_transfer_lan_screen));
                assertAppFont(lanScreen, "LAN screen row");
                assertTrue("LAN screen row keeps a 48dp target",
                        lanScreen.getHeight() >= dp(48));
                assertEquals("LAN screen row content description",
                        host.getString(R.string.quick_transfer_lan_screen),
                        String.valueOf(lanScreen.getContentDescription()));
            });
            assertButton48(sheet, android.R.id.button2);

            clickButton(sheet, android.R.id.button2);
            awaitDetached(sheet);
            closeHost();
        }
    }

    @Test public void manualEntryValidationAndClosedPortSend() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);
        instrumentation.runOnMainSync(() -> QuickTransferDialog.show(
                host, List.of(firstFile, secondFile)));
        View sheet = pollByTitle(host.getString(R.string.quick_transfer_title), 30_000);
        assertNotNull("Quick transfer sheet shown", sheet);
        pollSheetReady(sheet);

        instrumentation.runOnMainSync(() -> {
            MaterialButton manual = buttonByText(sheet,
                    host.getString(R.string.quick_transfer_connect_manually));
            assertTrue("Manual connect click handled", manual.performClick());
        });
        View manual = pollByTitle(host.getString(R.string.quick_transfer_manual_title), 30_000);
        assertNotNull("Manual entry dialog shown", manual);

        instrumentation.runOnMainSync(() -> {
            List<NestedScrollView> scrolls = all(manual, NestedScrollView.class);
            assertFalse("Manual body is a bounded scroll view", scrolls.isEmpty());
            int cap55 = Math.round(
                    host.getResources().getDisplayMetrics().heightPixels * 0.55f);
            assertTrue("Manual scroll stays within the 55% cap",
                    scrolls.get(0).getHeight() <= cap55);
            TextInputLayout hostBox = fieldByHint(manual, R.string.quick_transfer_host_hint);
            TextInputLayout pinBox = fieldByHint(manual, R.string.quick_transfer_pin_hint);
            assertTrue("Host field inside the bounded scroll",
                    hasAncestorOfType(hostBox, NestedScrollView.class));
            assertTrue("PIN field inside the bounded scroll",
                    hasAncestorOfType(pinBox, NestedScrollView.class));
            for (TextInputLayout box : new TextInputLayout[]{hostBox, pinBox}) {
                assertEquals("Field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                        box.getBoxBackgroundMode());
                assertAppFont(box.getEditText(), "manual input");
            }
            assertTrue("PIN variation kept",
                    (pinBox.getEditText().getInputType()
                            & InputType.TYPE_NUMBER_VARIATION_PASSWORD) != 0);
            assertTrue("PIN numeric class kept",
                    (pinBox.getEditText().getInputType()
                            & InputType.TYPE_CLASS_NUMBER) != 0);
            assertNotNull("PIN masking kept",
                    pinBox.getEditText().getTransformationMethod());
            assertAppFont(manual.findViewById(androidx.appcompat.R.id.alertTitle),
                    "manual title");
        });
        assertButton48(manual, android.R.id.button1);
        assertButton48(manual, android.R.id.button2);

        // Empty host keeps the stacked dialog open with a field error.
        clickButton(manual, android.R.id.button1);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Empty host error",
                    host.getString(R.string.quick_transfer_invalid_host),
                    String.valueOf(fieldByHint(manual, R.string.quick_transfer_host_hint)
                            .getError()));
            assertTrue("Manual still shown after empty host", manual.isShown());
        });

        // Valid host with an empty PIN keeps it open with a field error.
        instrumentation.runOnMainSync(() ->
                fieldByHint(manual, R.string.quick_transfer_host_hint).getEditText()
                        .setText("127.0.0.1"));
        clickButton(manual, android.R.id.button1);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Empty PIN error",
                    host.getString(R.string.quick_transfer_invalid_pin),
                    String.valueOf(fieldByHint(manual, R.string.quick_transfer_pin_hint)
                            .getError()));
            assertTrue("Manual still shown after empty PIN", manual.isShown());
            assertTrue("Peer sheet still shown underneath", sheet.isShown());
        });

        // A complete entry dismisses both dialogs and starts the send;
        // loopback port 53317 is closed, so the run ends in the existing
        // failure feedback without producing a transfer.
        instrumentation.runOnMainSync(() ->
                fieldByHint(manual, R.string.quick_transfer_pin_hint).getEditText()
                        .setText("123456"));
        clickButton(manual, android.R.id.button1);
        awaitDetached(manual);
        awaitDetached(sheet);
        closeHost();
    }

    @Test public void emptySelectionShowsNoDialog() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);
        instrumentation.runOnMainSync(() -> QuickTransferDialog.show(host, List.of()));
        View sheet = pollByTitle(host.getString(R.string.quick_transfer_title), 2_000);
        assertTrue("No files keeps the sheet closed", sheet == null);
        closeHost();
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (MainActivity) instrumentation.startActivitySync(new Intent(context,
                MainActivity.class).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void pollSheetReady(View sheet) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] ready = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                MaterialButton manual = null;
                TextView lanScreen = null;
                for (MaterialButton button : all(sheet, MaterialButton.class)) {
                    if (host.getString(R.string.quick_transfer_connect_manually)
                            .contentEquals(button.getText())) manual = button;
                }
                for (TextView text : all(sheet, TextView.class)) {
                    if (host.getString(R.string.quick_transfer_lan_screen)
                            .contentEquals(text.getText())) lanScreen = text;
                }
                ready[0] = manual != null && manual.getHeight() >= dp(48)
                        && lanScreen != null && lanScreen.getHeight() >= dp(48);
            });
            if (ready[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Sheet actions laid out at 48dp", ready[0]);
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        assertFalse("Dialog dismissed", attached[0]);
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertButton48(View dialog, int id) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] ready = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                TextView button = dialog.findViewById(id);
                ready[0] = button != null && button.getHeight() >= dp(48)
                        && isAppFont(button);
            });
            if (ready[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Action keeps a 48dp target with app font: " + id, ready[0]);
    }

    private TextView statusText(View root) {
        for (int res : new int[]{R.string.quick_transfer_waiting,
                R.string.quick_transfer_no_peers, R.string.quick_transfer_allow_receiving}) {
            String expected = host.getString(res);
            for (TextView candidate : all(root, TextView.class)) {
                if (expected.contentEquals(candidate.getText())) return candidate;
            }
        }
        throw new AssertionError("Discovery status text missing");
    }

    private MaterialButton buttonByText(View root, String text) {
        for (MaterialButton button : all(root, MaterialButton.class)) {
            if (text.contentEquals(button.getText())) return button;
        }
        throw new AssertionError("Button missing: " + text);
    }

    private TextInputLayout fieldByHint(View root, int hintRes) {
        String hint = host.getString(hintRes);
        for (TextInputLayout field : all(root, TextInputLayout.class)) {
            if (field.getHint() != null && hint.contentEquals(field.getHint())) return field;
        }
        throw new AssertionError("Field missing: " + hint);
    }

    private TextView textByValue(View root, String text) {
        for (TextView view : all(root, TextView.class)) {
            if (text.contentEquals(view.getText())) return view;
        }
        throw new AssertionError("Text missing: " + text);
    }

    private boolean isAppFont(TextView view) {
        Typeface font = AppFont.typeface(view.getContext());
        if (font == null) return false;
        Typeface actual = view.getTypeface();
        int style = actual == null ? Typeface.NORMAL : actual.getStyle();
        return Typeface.create(font, style).equals(actual);
    }

    private void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        Typeface actual = view.getTypeface();
        int style = actual == null ? Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    private void resetFixture() throws Exception {
        if (!fixtureDir.isDirectory()) Files.createDirectories(fixtureDir.toPath());
        Files.write(firstFile.toPath(),
                "quick transfer one\n".getBytes(StandardCharsets.UTF_8));
        Files.write(secondFile.toPath(),
                "quick transfer two\n".getBytes(StandardCharsets.UTF_8));
    }

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity activity) return activity;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity activity ? activity : null;
    }

    private static boolean hasAncestorOfType(View view, Class<? extends View> type) {
        View current = view;
        while (current != null) {
            if (type.isInstance(current.getParent())) return true;
            if (current.getParent() instanceof View parent) current = parent;
            else return false;
        }
        return false;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(all(group.getChildAt(i), type));
            }
        }
        return result;
    }

    private static void deleteTree(File directory) {
        if (directory == null || !directory.exists()) return;
        File[] children = directory.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        directory.delete();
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
            else if (value instanceof java.util.Set<?> set) {
                java.util.Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
