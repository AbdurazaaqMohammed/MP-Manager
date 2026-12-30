package io.github.abdurazaaqmohammed.ui.common.components;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.ratul.topactivity.extensions.ActivityExtensions;

/** Real keyboard/inset review; run on phone and tablet-sized emulator displays. */
@SdkSuppress(minSdkVersion = 30)
public class ComponentGalleryFeedbackInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private String savedTheme;
    private String savedHardwareKeyboardIme;
    private ComponentGalleryActivity activity;
    /** Last displayed Snackbar text view, so the next sample is provably fresh. */
    private TextView lastFeedbackText;

    @Before
    public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        savedTheme = ThemeRegistry.getCurrentId(context);
        // Emulators can report a hardware keyboard even with no visible host
        // keyboard, and a stale input-method cache can then keep the input
        // view hidden while the IME window still reports visible. Ensure the
        // setting is applied, but do not re-write it when it is already on:
        // an unchanged value need not notify the input-method service.
        savedHardwareKeyboardIme = shell("settings get secure show_ime_with_hard_keyboard");
        if (!"1".equals(savedHardwareKeyboardIme)) {
            shell("settings put secure show_ime_with_hard_keyboard 1");
            // The input-method service observes settings asynchronously; let
            // the write and that handshake settle before opening the keyboard.
            long deadline = SystemClock.uptimeMillis() + 3000;
            while (SystemClock.uptimeMillis() < deadline
                    && !"1".equals(shell("settings get secure show_ime_with_hard_keyboard"))) {
                SystemClock.sleep(100);
            }
            SystemClock.sleep(500);
        }
    }

    @After
    public void tearDown() throws Exception {
        try {
            close();
            instrumentation.runOnMainSync(() -> {
                ComponentGalleryActivity.setReviewConfiguration(null);
                if (savedTheme != null) ThemeRegistry.setCurrentId(context, savedTheme);
            });
            instrumentation.waitForIdleSync();
        } finally {
            if (savedHardwareKeyboardIme != null) {
                shell("null".equals(savedHardwareKeyboardIme)
                        ? "settings delete secure show_ime_with_hard_keyboard"
                        : "settings put secure show_ime_with_hard_keyboard " + savedHardwareKeyboardIme);
            }
        }
    }

    @Test
    public void feedbackClearsFooterAndRealImeWithoutLosingDraft() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            close();
            Configuration review = new Configuration();
            review.fontScale = 1.3f;
            review.setLocale(new Locale("ar"));
            instrumentation.runOnMainSync(() -> {
                ComponentGalleryActivity.setReviewConfiguration(review);
                ThemeRegistry.setCurrentId(context, theme);
            });
            activity = (ComponentGalleryActivity) instrumentation.startActivitySync(
                    new Intent(context, ComponentGalleryActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            awaitFrame();
            await(() -> activity.hasWindowFocus(), "Gallery window receives input focus");
            assertEquals(1.3f, activity.getResources().getConfiguration().fontScale, .01f);
            assertEquals(View.LAYOUT_DIRECTION_RTL,
                    activity.getWindow().getDecorView().getLayoutDirection());
            TextInputLayout name = (TextInputLayout) activity.findTagged("gallery_name");
            instrumentation.runOnMainSync(() -> {
                name.getEditText().setText("Feedback draft");
                name.getEditText().requestFocus();
            });
            openRealIme(name, theme);
            reviewFeedback(theme + "_ime", true);
            // Same keyboard, but no footer to anchor to: the helper must still
            // choose a Snackbar and keep it clear of the keyboard area.
            reviewFeedbackWithoutFooter(theme + "_ime_no_footer", false);
            reviewFeedbackWithoutFooter(theme + "_monitor_message_ime", true);
            instrumentation.runOnMainSync(() -> controller().hide(WindowInsetsCompat.Type.ime()));
            await(() -> !imeVisible(), "IME closes");
            // Let the previous transient message finish before triggering the next.
            await(() -> activity.findViewById(com.google.android.material.R.id.snackbar_text) == null,
                    "Previous feedback dismissed");
            reviewToastFallback(false);
            reviewToastFallback(true);
            reviewFeedback(theme + "_no_ime", false);
            assertEquals("Feedback draft", activity.captureState().getString("name"));
        }
    }

    /**
     * Opens the software keyboard from a focused, connected editor and waits
     * for a settled keyboard area.
     *
     * <p>A window-insets show request can be dropped while controls or a
     * settings observer are still settling, leaving the IME window reported
     * visible without an input view ({@code mIsInputViewShown=false}). The
     * activity is edge-to-edge, so the window-owned controller is asked first
     * and the IMM request is kept as the fallback; a bounded number of
     * requests is allowed. Every observation still requires real screen area,
     * not just a visibility flag.
     */
    private void openRealIme(TextInputLayout name, String theme) throws Exception {
        InputMethodManager imm = activity.getSystemService(InputMethodManager.class);
        await(() -> activity.hasWindowFocus() && name.getEditText().hasFocus()
                        && imm.isActive(name.getEditText()),
                "Editor is focused and connected for the real keyboard (" + theme + ")");
        for (int attempt = 1; attempt <= 3; attempt++) {
            instrumentation.runOnMainSync(() -> {
                controller().show(WindowInsetsCompat.Type.ime());
                imm.showSoftInput(name.getEditText(), InputMethodManager.SHOW_IMPLICIT);
            });
            if (awaitImeReady(3000L)) return;
            // Reset the client's "already shown" state and let a pending
            // settings/layout handshake finish. The next request then
            // re-evaluates the input view instead of being ignored, mirroring
            // the Back + tap recovery that shows the keyboard manually.
            instrumentation.runOnMainSync(() -> controller().hide(WindowInsetsCompat.Type.ime()));
            waitForImeHidden(2000L);
            instrumentation.getUiAutomation().waitForIdle(500, 2000);
            awaitFrame();
        }
        captureImeFailure(theme);
        fail(imeDiagnostics("Real IME did not open with screen area after 3 requests (" + theme + ")"));
    }

    /**
     * True when the keyboard is visible with a bottom inset larger than the
     * system bars on two consecutive frame boundaries, so a single transient
     * inset sample cannot satisfy the precondition.
     */
    private boolean awaitImeReady(long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        int stable = 0;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ready = {false};
            instrumentation.runOnMainSync(() -> ready[0] = imeReady());
            if (ready[0]) {
                if (++stable >= 2) return true;
            } else {
                stable = 0;
            }
            awaitFrame();
        }
        return false;
    }

    private boolean imeReady() {
        WindowInsetsCompat insets = rootInsets();
        if (insets == null || !insets.isVisible(WindowInsetsCompat.Type.ime())) return false;
        return insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                > insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
    }

    /** Best-effort wait used between retry attempts; never fails the test. */
    private boolean waitForImeHidden(long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] hidden = {false};
            instrumentation.runOnMainSync(() -> hidden[0] = !imeVisible());
            if (hidden[0]) return true;
            awaitFrame();
        }
        return false;
    }

    private WindowInsetsCompat rootInsets() {
        return ViewCompat.getRootWindowInsets(activity.getWindow().getDecorView());
    }

    /**
     * Diagnostic state for an unresolved keyboard precondition. Read on the
     * main thread when needed so it is safe from both assertions and retries.
     */
    private String imeDiagnostics(String label) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            return imeDiagnosticsOnMain(label);
        }
        String[] result = new String[1];
        instrumentation.runOnMainSync(() -> result[0] = imeDiagnosticsOnMain(label));
        return result[0];
    }

    private String imeDiagnosticsOnMain(String label) {
        if (activity == null) return label + " [no activity]";
        WindowInsetsCompat insets = rootInsets();
        boolean visible = insets != null && insets.isVisible(WindowInsetsCompat.Type.ime());
        int ime = insets == null ? -1 : insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
        int bars = insets == null ? -1 : insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
        TextInputLayout name = (TextInputLayout) activity.findTagged("gallery_name");
        boolean focused = name != null && name.getEditText() != null && name.getEditText().hasFocus();
        boolean connected = name != null && name.getEditText() != null
                && activity.getSystemService(InputMethodManager.class).isActive(name.getEditText());
        return label + " [imeVisible=" + visible
                + ", imeBottom=" + ime
                + ", systemBarsBottom=" + bars
                + ", editorFocused=" + focused
                + ", inputConnectionActive=" + connected
                + ", windowFocused=" + activity.hasWindowFocus()
                + ", decorHeight=" + activity.getWindow().getDecorView().getHeight() + "]";
    }

    /**
     * Saves the current screen and the input-method dump when the fixture
     * cannot observe a settled keyboard, so the next run can distinguish
     * "keyboard never requested" from "window visible without input view".
     */
    private void captureImeFailure(String label) throws Exception {
        if (activity == null) return;
        String name = label.replaceAll("[^A-Za-z0-9._-]", "_");
        File directory = new File(context.getExternalFilesDir(null), "gallery_feedback");
        if (!directory.isDirectory() && !directory.mkdirs()) return;
        Bitmap bitmap = instrumentation.getUiAutomation().takeScreenshot();
        if (bitmap != null) {
            try (FileOutputStream output = new FileOutputStream(
                    new File(directory, "ime_failure_" + name + ".png"))) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
            } finally {
                bitmap.recycle();
            }
        }
        String dump = imeDiagnostics(label) + "\n\n" + shell("dumpsys input_method");
        try (FileOutputStream output = new FileOutputStream(
                new File(directory, "ime_failure_" + name + ".txt"))) {
            output.write(dump.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    private void reviewFeedback(String name, boolean keyboard) throws Exception {
        instrumentation.runOnMainSync(() -> activity.findTagged("gallery_icon").performClick());
        await(() -> activity.findViewById(com.google.android.material.R.id.snackbar_text) != null,
                "Feedback appears");
        // Settle the entry animation before checking the actual screen positions.
        instrumentation.getUiAutomation().waitForIdle(350, 3000);
        awaitFrame();
        instrumentation.runOnMainSync(() -> {
            assertEquals("Keyboard visibility is preserved", keyboard, imeVisible());
            TextView text = feedbackText();
            assertEquals("Gallery information", text.getText().toString());
            Rect message = bounds((View) text.getParent());
            View footer = (View) activity.findTagged("gallery_apply").getParent();
            Rect actions = bounds(footer);
            assertTrue("Feedback clears sticky actions: " + message + " / " + actions,
                    message.bottom <= actions.top);
            View decor = activity.getWindow().getDecorView();
            WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(decor);
            assertNotNull(insets);
            if (keyboard) {
                assertTrue("IME occupies screen space, not only a visibility flag: "
                                + imeDiagnostics("feedback " + name),
                        insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                                > insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom);
            }
            int bottom = decor.getHeight() - insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime()).bottom;
            assertTrue("Footer clears keyboard/system bars", actions.bottom <= bottom);
            assertTrue("Feedback stays inside the visible window", message.top >=
                    insets.getInsets(WindowInsetsCompat.Type.systemBars()).top);
            for (String tag : new String[]{"gallery_apply", "gallery_dialogs", "gallery_popup", "gallery_close"}) {
                View action = activity.findTagged(tag);
                Rect visible = new Rect();
                assertTrue("Action remains visible: " + tag, action.getGlobalVisibleRect(visible));
                assertEquals("Action isn't vertically clipped: " + tag, action.getHeight(), visible.height());
            }
            assertFeedbackTextFits(text);
            lastFeedbackText = text;
        });
        capture(name);
    }

    /**
     * Hides the footer so the helper receives no anchor. With the keyboard
     * still open it must keep using a Snackbar, placed clear of the keyboard
     * area, rather than the Toast fallback.
     *
     * <p>The previous anchored sample is allowed to finish first, so the
     * observation below can only be the newly requested feedback. Without a
     * stored Snackbar instance there is no public getter for the anchor, so
     * isolation is established by the empty tree before the click plus a
     * different Snackbar view afterwards.
     */
    private void reviewFeedbackWithoutFooter(String name, boolean monitorMessage) throws Exception {
        // An awaiting-nonnull check would otherwise accept the previous
        // anchored Snackbar that the earlier sample left on screen.
        await(() -> activity.findViewById(com.google.android.material.R.id.snackbar_text) == null,
                "Previous anchored feedback dismissed");
        TextView previous = lastFeedbackText;
        instrumentation.runOnMainSync(() -> {
            assertNull("No Snackbar remains before the unanchored sample",
                    activity.findViewById(com.google.android.material.R.id.snackbar_text));
            activity.scaffold().actions().setVisibility(View.GONE);
            showUnanchoredFeedback(monitorMessage);
        });
        await(() -> activity.findViewById(com.google.android.material.R.id.snackbar_text) != null,
                "Feedback without a footer still appears above the keyboard");
        instrumentation.getUiAutomation().waitForIdle(350, 3000);
        awaitFrame();
        instrumentation.runOnMainSync(() -> {
            View footer = (View) activity.findTagged("gallery_apply").getParent();
            assertEquals("Footer is not a usable anchor", View.GONE, footer.getVisibility());
            assertTrue("Keyboard visibility is preserved", imeVisible());
            TextView text = feedbackText();
            assertNotSame("Unanchored feedback is a fresh Snackbar view", previous, text);
            assertEquals(monitorMessage ? activity.getString(R.string.checking_for_update)
                    : "Gallery information", text.getText().toString());
            Rect message = bounds((View) text.getParent());
            View decor = activity.getWindow().getDecorView();
            WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(decor);
            assertNotNull(insets);
            int ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            assertTrue("IME occupies screen space, not only a visibility flag: "
                            + imeDiagnostics("unanchored " + name),
                    ime > insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom);
            int visibleBottom = decor.getHeight()
                    - insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime()).bottom;
            assertTrue("Feedback without a footer clears the keyboard: "
                    + message + " / " + visibleBottom, message.bottom <= visibleBottom);
            // Material positions an unanchored Snackbar directly above the
            // inset it applies itself. A larger gap means the inset was applied
            // twice: once by the padded content and once by the Snackbar.
            int gap = visibleBottom - message.bottom;
            int maxGap = Math.round(24 * activity.getResources().getDisplayMetrics().density);
            assertTrue("Feedback without a footer sits at a normal Snackbar gutter above the keyboard"
                            + " (gap=" + gap + "px, max=" + maxGap + "px, "
                            + message + " / " + visibleBottom + ")",
                    gap <= maxGap);
            assertTrue("Feedback stays inside the visible window", message.top >=
                    insets.getInsets(WindowInsetsCompat.Type.systemBars()).top);
            assertFeedbackTextFits(text);
            lastFeedbackText = text;
        });
        capture(name);
    }

    private void showUnanchoredFeedback(boolean monitorMessage) {
        if (monitorMessage) {
            ActivityExtensions.showMessage(activity, R.string.checking_for_update);
        } else {
            activity.findTagged("gallery_icon").performClick();
        }
    }

    /**
     * With neither a footer nor a keyboard the helper falls back to a Toast.
     * Toasts are system-rendered outside the activity hierarchy on current
     * APIs, so the decisive in-app evidence here is that no Snackbar was
     * added and the draft is untouched; the Toast itself is not asserted.
     */
    private void reviewToastFallback(boolean monitorMessage) throws Exception {
        instrumentation.runOnMainSync(() -> {
            activity.scaffold().actions().setVisibility(View.GONE);
            assertFalse("Keyboard is closed for the Toast fallback", imeVisible());
            showUnanchoredFeedback(monitorMessage);
        });
        instrumentation.getUiAutomation().waitForIdle(700, 3000);
        awaitFrame();
        instrumentation.runOnMainSync(() -> {
            assertNull("Toast fallback does not add an in-app Snackbar",
                    activity.findViewById(com.google.android.material.R.id.snackbar_text));
            assertEquals("Feedback draft", activity.captureState().getString("name"));
        });
        // A short Toast lasts about two seconds; let it expire so it cannot
        // leak into the next theme's capture.
        SystemClock.sleep(2200);
        instrumentation.runOnMainSync(() -> activity.scaffold().actions().setVisibility(View.VISIBLE));
        awaitFrame();
    }

    private TextView feedbackText() {
        TextView text = activity.findViewById(com.google.android.material.R.id.snackbar_text);
        assertNotNull("Feedback text is present", text);
        return text;
    }

    private static void assertFeedbackTextFits(TextView text) {
        assertNotNull(text.getLayout());
        for (int line = 0; line < text.getLineCount(); line++) {
            assertEquals("Feedback text fits", 0, text.getLayout().getEllipsisCount(line));
        }
    }

    private void capture(String name) throws Exception {
        Bitmap bitmap = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(bitmap);
        File directory = new File(context.getExternalFilesDir(null), "gallery_feedback");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        try (FileOutputStream output = new FileOutputStream(new File(directory, name + ".png"))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
        } finally {
            bitmap.recycle();
        }
    }

    private Rect bounds(View view) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return new Rect(location[0], location[1], location[0] + view.getWidth(), location[1] + view.getHeight());
    }

    private boolean imeVisible() {
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(activity.getWindow().getDecorView());
        return insets != null && insets.isVisible(WindowInsetsCompat.Type.ime());
    }

    private WindowInsetsControllerCompat controller() {
        return new WindowInsetsControllerCompat(activity.getWindow(), activity.getWindow().getDecorView());
    }

    private void await(BooleanSupplier condition, String message) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 8000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] met = {false};
            instrumentation.runOnMainSync(() -> met[0] = condition.getAsBoolean());
            if (met[0]) return;
            awaitFrame();
        }
        fail(message);
    }

    private void awaitFrame() throws Exception {
        CountDownLatch drawn = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> activity.getWindow().getDecorView()
                .postOnAnimation(() -> activity.getWindow().getDecorView().postOnAnimation(drawn::countDown)));
        assertTrue("Frame completed", drawn.await(5, TimeUnit.SECONDS));
        instrumentation.waitForIdleSync();
    }

    private void close() {
        if (activity == null) return;
        instrumentation.runOnMainSync(activity::finish);
        instrumentation.waitForIdleSync();
        activity = null;
    }

    private String shell(String command) throws IOException {
        try (ParcelFileDescriptor.AutoCloseInputStream input =
                     new ParcelFileDescriptor.AutoCloseInputStream(
                             instrumentation.getUiAutomation().executeShellCommand(command));
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toString("UTF-8").trim();
        }
    }
}
