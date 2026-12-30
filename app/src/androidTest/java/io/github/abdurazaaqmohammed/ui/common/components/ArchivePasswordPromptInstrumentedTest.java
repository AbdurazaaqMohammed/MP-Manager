package io.github.abdurazaaqmohammed.ui.common.components;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/** Real shared prompts on a controlled host; no archive I/O or credential-cache changes. */
@SdkSuppress(minSdkVersion = 29)
public class ArchivePasswordPromptInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private String savedTheme;
    private ComponentGalleryActivity activity;
    private FutureTask<char[]> pending;
    private Thread worker;
    private View dialogRoot;

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Password prompt tests require the isolated editorRegressionBuild",
                context.getPackageName().endsWith(".editorregression"));
        savedTheme = ThemeRegistry.getCurrentId(context);
    }

    @After public void tearDown() throws Exception {
        instrumentation.runOnMainSync(() -> {
            if (dialogRoot != null && dialogRoot.isAttachedToWindow()) {
                dialogRoot.findViewById(android.R.id.button2).performClick();
            }
            if (activity != null) activity.finish();
            ComponentGalleryActivity.setReviewConfiguration(null);
            if (savedTheme != null) ThemeRegistry.setCurrentId(context, savedTheme);
        });
        instrumentation.waitForIdleSync();
        // A failed assertion must not leave a blocked password-prompt worker behind.
        if (pending != null) pending.cancel(true);
        if (worker != null) worker.join(1000);
    }

    @Test public void themedPromptsPreserveExactPasswordsAndRetryCancellation() throws Exception {
        String password = "  P\u00e4ss\u5bc6\u78bc!  ";
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            open(theme);
            View initial = beginPrompt(false);
            assertField(initial, false);
            capture(initial, theme + "_initial.png");
            instrumentation.runOnMainSync(() -> {
                find(initial, TextInputLayout.class).getEditText().setText(password);
            });
            settle(initial);
            instrumentation.runOnMainSync(() -> {
                EditText input = find(initial, TextInputLayout.class).getEditText();
                assertNotNull("Entered password has a rendered text layout", input.getLayout());
                CharSequence visible = input.getLayout().getText();
                assertEquals("Masked text preserves the password length", password.length(), visible.length());
                assertNotEquals("Rendered text conceals the raw password", password, visible.toString());
                assertFalse("Entering a password must not complete the worker", pending.isDone());
                initial.findViewById(android.R.id.button1).performClick();
            });
            assertArrayEquals("Confirmation preserves whitespace and Unicode characters",
                    password.toCharArray(), awaitResult());

            View retry = beginPrompt(true);
            assertField(retry, true);
            capture(retry, theme + "_retry.png");
            instrumentation.runOnMainSync(() -> {
                find(retry, TextInputLayout.class).getEditText().setText("discard this draft");
                retry.findViewById(android.R.id.button2).performClick();
            });
            assertNull("Cancel discards the retry draft and releases the worker", awaitResult());
            instrumentation.runOnMainSync(activity::finish);
            instrumentation.waitForIdleSync();
            activity = null;
        }
    }

    @Test public void emptyConfirmationAndBackRemainDistinctResults() throws Exception {
        open(BuiltInThemes.LIGHT_ID);
        View empty = beginPrompt(false);
        instrumentation.runOnMainSync(() -> empty.findViewById(android.R.id.button1).performClick());
        assertArrayEquals("Empty OK remains an empty credential, not cancellation",
                new char[0], awaitResult());

        View cancelled = beginPrompt(true);
        instrumentation.runOnMainSync(() -> {
            EditText input = find(cancelled, TextInputLayout.class).getEditText();
            input.setText("discard on Back");
            // This test concerns dialog Back cancellation, independently of an open IME.
            ((InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE))
                    .hideSoftInputFromWindow(input.getWindowToken(), 0);
        });
        awaitImeHidden(cancelled);
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        assertNull("Back discards the draft and releases the worker", awaitResult());
    }

    private void open(String theme) {
        instrumentation.runOnMainSync(() -> {
            ThemeRegistry.setCurrentId(context, theme);
            Configuration configuration = new Configuration();
            configuration.fontScale = 1.3f;
            configuration.setLocale(new Locale("ar"));
            configuration.setLayoutDirection(new Locale("ar"));
            ComponentGalleryActivity.setReviewConfiguration(configuration);
        });
        activity = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
    }

    private View beginPrompt(boolean wrongRetry) throws Exception {
        pending = new FutureTask<>(() -> ArchivePasswordPrompt.prompt(activity, wrongRetry));
        worker = new Thread(pending, "archive-password-prompt-test");
        worker.start();
        long deadline = SystemClock.uptimeMillis() + 5000;
        View[] found = new View[1];
        while (SystemClock.uptimeMillis() < deadline && found[0] == null) {
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (root.isShown() && root.findViewById(android.R.id.button2) != null
                            && find(root, TextInputLayout.class) != null) found[0] = root;
                }
            });
            if (found[0] == null) SystemClock.sleep(20);
        }
        assertNotNull("Worker must display the password dialog", found[0]);
        dialogRoot = found[0];
        settle(dialogRoot);
        assertFalse("Prompt waits for dismissal before returning", pending.isDone());
        return dialogRoot;
    }

    private void assertField(View root, boolean wrongRetry) {
        instrumentation.runOnMainSync(() -> {
            TextInputLayout field = find(root, TextInputLayout.class);
            assertNotNull("Prompt exposes an outlined password field", field);
            assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
            assertEquals(View.LAYOUT_DIRECTION_RTL, field.getLayoutDirection());
            assertEquals(1.3f, field.getResources().getConfiguration().fontScale, 0.01f);
            assertEquals(activity.getString(R.string.password), String.valueOf(field.getHint()));
            assertEquals(wrongRetry ? activity.getString(R.string.wrong_unzip_password) : null,
                    field.getPlaceholderText());
            EditText input = field.getEditText();
            assertNotNull(input);
            assertEquals("Every attempt starts with an empty draft", "", String.valueOf(input.getText()));
            assertEquals(InputType.TYPE_TEXT_VARIATION_PASSWORD,
                    input.getInputType() & InputType.TYPE_MASK_VARIATION);
            assertTrue("Password stays masked", input.getTransformationMethod()
                    instanceof PasswordTransformationMethod);
            assertEquals(1, input.getMaxLines());
            assertEquals(MaterialColors.getColor(input.getContext(),
                    com.google.android.material.R.attr.colorOnSurface, 0), input.getCurrentTextColor());
            AccessibilityNodeInfo node = input.createAccessibilityNodeInfo();
            try {
                assertTrue("Accessibility identifies sensitive input", node.isPassword());
                assertEquals("Password field retains an accessible label",
                        activity.getString(R.string.password), String.valueOf(node.getHintText()));
            } finally {
                node.recycle();
            }
            int minimum = (int) (48 * root.getResources().getDisplayMetrics().density);
            for (int id : new int[]{android.R.id.button1, android.R.id.button2}) {
                TextView action = root.findViewById(id);
                assertTrue("Dialog action keeps a 48dp target", action.getWidth() >= minimum
                        && action.getHeight() >= minimum);
                assertNotNull(action.getLayout());
                for (int line = 0; line < action.getLineCount(); line++) {
                    assertEquals("Dialog action text fits", 0, action.getLayout().getEllipsisCount(line));
                }
            }
        });
    }

    private char[] awaitResult() throws Exception {
        char[] result = pending.get(5, TimeUnit.SECONDS);
        instrumentation.waitForIdleSync();
        boolean[] attached = {true};
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (attached[0] && SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = dialogRoot.isAttachedToWindow());
            if (attached[0]) SystemClock.sleep(20);
        }
        assertFalse("Resolved prompt window closes", attached[0]);
        worker.join(1000);
        pending = null;
        worker = null;
        dialogRoot = null;
        return result;
    }

    private void awaitImeHidden(View root) {
        boolean[] hidden = {false};
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (!hidden[0] && SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(root);
                hidden[0] = insets == null || !insets.isVisible(WindowInsetsCompat.Type.ime());
            });
            if (!hidden[0]) SystemClock.sleep(20);
        }
        assertTrue("Keyboard is hidden before dialog Back cancellation", hidden[0]);
        instrumentation.waitForIdleSync();
    }

    private void settle(View root) throws Exception {
        CountDownLatch frames = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> root.postOnAnimation(() ->
                root.postOnAnimation(frames::countDown)));
        assertTrue("Dialog frames settle", frames.await(5, TimeUnit.SECONDS));
        instrumentation.waitForIdleSync();
    }

    private void capture(View root, String name) throws Exception {
        settle(root);
        instrumentation.getUiAutomation().waitForIdle(250, 3000);
        Bitmap screenshot = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(screenshot);
        try {
            File folder = new File(context.getExternalFilesDir(null), "archive_password_review");
            assertTrue(folder.isDirectory() || folder.mkdirs());
            try (FileOutputStream output = new FileOutputStream(new File(folder, name))) {
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output));
            }
        } finally {
            screenshot.recycle();
        }
    }

    private static <T extends View> T find(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = find(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }
}
