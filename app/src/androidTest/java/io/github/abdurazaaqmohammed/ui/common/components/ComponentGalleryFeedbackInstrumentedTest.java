package io.github.abdurazaaqmohammed.ui.common.components;

import static org.junit.Assert.*;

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

import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/** Real keyboard/inset review; run on phone and tablet-sized emulator displays. */
@SdkSuppress(minSdkVersion = 30)
public class ComponentGalleryFeedbackInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private String savedTheme;
    private String savedHardwareKeyboardIme;
    private ComponentGalleryActivity activity;

    @Before
    public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        savedTheme = ThemeRegistry.getCurrentId(context);
        // Emulators can report a hardware keyboard even with no visible host
        // keyboard. A visible IME flag alone then has zero bottom inset.
        savedHardwareKeyboardIme = shell("settings get secure show_ime_with_hard_keyboard");
        shell("settings put secure show_ime_with_hard_keyboard 1");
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
            await(() -> activity.getSystemService(InputMethodManager.class)
                    .isActive(name.getEditText()), "Editor input connection becomes active");
            instrumentation.runOnMainSync(() -> activity.getSystemService(InputMethodManager.class)
                    .showSoftInput(name.getEditText(), InputMethodManager.SHOW_IMPLICIT));
            await(() -> imeVisible() && ViewCompat.getRootWindowInsets(activity.getWindow().getDecorView())
                    .getInsets(WindowInsetsCompat.Type.ime()).bottom > 0, "Real IME opens with screen area");
            reviewFeedback(theme + "_ime", true);
            instrumentation.runOnMainSync(() -> controller().hide(WindowInsetsCompat.Type.ime()));
            await(() -> !imeVisible(), "IME closes");
            // Let the previous transient message finish before triggering the next.
            await(() -> activity.findViewById(com.google.android.material.R.id.snackbar_text) == null,
                    "Previous feedback dismissed");
            reviewFeedback(theme + "_no_ime", false);
            assertEquals("Feedback draft", activity.captureState().getString("name"));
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
            TextView text = activity.findViewById(com.google.android.material.R.id.snackbar_text);
            assertNotNull(text);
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
                assertTrue("IME occupies screen space, not only a visibility flag",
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
            assertNotNull(text.getLayout());
            for (int line = 0; line < text.getLineCount(); line++) {
                assertEquals("Feedback text fits", 0, text.getLayout().getEllipsisCount(line));
            }
        });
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
