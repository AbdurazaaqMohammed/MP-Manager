package io.github.abdurazaaqmohammed.feature.sqlite;

import io.github.abdurazaaqmohammed.ui.database.SqliteViewerActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * SQLCipher passphrase prompt (§8.157, #162 cipher cluster): shared
 * BaseDialog construction with an MpFields outlined password field
 * (password-toggle end icon) and keep-open validation on empty input.
 * A non-SQLite garbage fixture routes the viewer into the passphrase
 * prompt on open; a wrong passphrase then lands on the migrated
 * open-failure retry dialog (or the dependency-failure dialog if the
 * SQLCipher runtime cannot provision on this device).
 */
@SdkSuppress(minSdkVersion = 29)
public class SqlitePassphrasePromptInstrumentedTest {

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SqliteViewerActivity host;
    private File fixture;
    private File fixtureDir;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixtureDir = new File(context.getCacheDir(), "sqlite-passphrase-fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        fixture = new File(fixtureDir, "garbage.db");
        if (fixture.exists()) fixture.delete();
        Files.write(fixture.toPath(),
                "not a sqlite database, definitely not encrypted either"
                        .getBytes(StandardCharsets.UTF_8));

        Intent intent = new Intent(context, SqliteViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(SqliteViewerActivity.EXTRA_DB_PATH, fixture.getAbsolutePath())
                .putExtra(SqliteViewerActivity.EXTRA_ORIGINAL_PATH, fixture.getAbsolutePath())
                .putExtra(SqliteViewerActivity.EXTRA_ENCRYPTED, true);
        host = (SqliteViewerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (fixtureDir != null && fixtureDir.exists()) {
            File[] files = fixtureDir.listFiles();
            if (files != null) {
                for (File f : files) f.delete();
            }
            fixtureDir.delete();
        }
    }

    @Test public void passphrasePromptEmptyKeepOpenAndWrongPassRetry()
            throws Exception {
        String promptTitle = context.getString(R.string.sqlite_passphrase_title);
        View dialog = pollDialog(promptTitle, 60_000);
        assertNotNull("Passphrase prompt shown for non-plain fixture", dialog);

        TextInputLayout layout = find(dialog, TextInputLayout.class);
        assertNotNull("Password outlined field present", layout);
        assertEquals("Password field outlined",
                TextInputLayout.BOX_BACKGROUND_OUTLINE,
                layout.getBoxBackgroundMode());
        assertEquals("Password toggle end icon",
                TextInputLayout.END_ICON_PASSWORD_TOGGLE, layout.getEndIconMode());
        assertEquals("Passphrase hint",
                context.getString(R.string.sqlite_passphrase_hint),
                layout.getHint() == null ? null : layout.getHint().toString());
        assertTrue("Password edit is TextInputEditText",
                layout.getEditText() instanceof TextInputEditText);
        int inputType = layout.getEditText().getInputType();
        assertTrue("Password input variation",
                (inputType & InputType.TYPE_TEXT_VARIATION_PASSWORD) != 0);

        // Empty unlock: keep-open with the empty-passphrase error.
        clickButton(dialog, android.R.id.button1);
        pollError(layout, context.getString(R.string.sqlite_passphrase_empty), 15_000);
        assertNotNull("Prompt stays open on empty passphrase",
                pollDialog(promptTitle, 5_000));

        // Wrong passphrase: unlock attempt lands on a failure dialog. The
        // dependency provisioning progress dialog shares the cipher title
        // but has no buttons; skip dialog instances without a positive
        // button and keep polling for the actual failure dialog.
        instrumentation.runOnMainSync(() ->
                layout.getEditText().setText("wrong-pass"));
        clickButton(dialog, android.R.id.button1);
        View failure = pollFailureDialog(90_000);
        assertNotNull("Failure dialog after wrong passphrase", failure);
        TextView failureTitle = failure.findViewById(androidx.appcompat.R.id.alertTitle);
        String failureTitleText = failureTitle == null ? ""
                : failureTitle.getText().toString();

        if (context.getString(R.string.sqlite_cipher_title).equals(failureTitleText)) {
            // SQLCipher runtime unavailable on this device: dependency
            // dialog is the migrated surface reached; Cancel dismisses it.
            clickButton(failure, android.R.id.button2);
            assertTrue("Dependency dialog dismissed on Cancel",
                    pollDialog(context.getString(R.string.sqlite_cipher_title), 5_000) == null);
        } else {
            // Open-failure dialog: Retry returns to the prompt carrying the
            // wrong-passphrase message.
            View retry = failure.findViewById(android.R.id.button1);
            assertNotNull("Retry button present", retry);
            assertEquals("Retry button label",
                    context.getString(R.string.sqlite_retry_password),
                    ((TextView) retry).getText().toString());
            instrumentation.runOnMainSync(retry::performClick);
            instrumentation.waitForIdleSync();
            assertTrue("Failure dialog dismissed on Retry",
                    pollDialog(context.getString(R.string.sqlite_viewer), 5_000) == null);
            View reprompt = pollDialog(promptTitle, 30_000);
            assertNotNull("Passphrase prompt re-shown on retry", reprompt);
            TextView message = reprompt.findViewById(android.R.id.message);
            assertNotNull("Reprompt message present", message);
            assertEquals("Reprompt carries wrong-passphrase message",
                    context.getString(R.string.sqlite_wrong_passphrase),
                    message.getText().toString());
            clickButton(reprompt, android.R.id.button2);
            Thread.sleep(1_000);
            assertTrue("Reprompt dismissed on Cancel",
                    pollDialog(promptTitle, 3_000) == null);
        }
        // Both branches' Cancel listeners call finish() (unchanged from
        // pre-migration); activity destruction under the instrumentation
        // NEW_TASK launch interacts with BaseActivity secondary-task
        // management and is not asserted — dismissal is proven above.
    }

    private View pollFailureDialog(long timeoutMs) throws InterruptedException {
        String[] titles = {
                context.getString(R.string.sqlite_viewer),
                context.getString(R.string.sqlite_cipher_title)};
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            View dialog = pollAnyDialog(titles, 1_000);
            if (dialog != null && dialog.findViewById(android.R.id.button1) != null) {
                return dialog;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void pollError(TextInputLayout layout, String expected, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        CharSequence seen = null;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<CharSequence> current = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> current.set(layout.getError()));
            seen = current.get();
            if (expected.contentEquals(seen == null ? "" : seen)) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Field error not shown; seen: " + seen);
    }


    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private View pollDialog(String title, long timeoutMs) throws InterruptedException {
        return pollAnyDialog(new String[]{title}, timeoutMs);
    }

    private View pollAnyDialog(String[] titles, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host) continue;
                View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (titleView instanceof TextView textView) {
                    String text = textView.getText().toString();
                    for (String title : titles) {
                        if (title.equals(text)) return root;
                    }
                }
            }
            Thread.sleep(200);
        }
        return null;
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

    private static android.app.Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof android.app.Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof android.app.Activity activity ? activity : null;
    }
}
