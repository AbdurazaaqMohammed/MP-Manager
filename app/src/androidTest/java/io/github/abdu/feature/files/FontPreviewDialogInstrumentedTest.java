package io.github.abdu.feature.files;

import io.github.abdu.ui.files.FileOpener;
import io.github.abdu.ui.files.FileOpenerViewers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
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
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.main.MainActivity;

/**
 * Font-preview dialog (§8.150, #148 residue): the shared-foundation wiring
 * (builder-context outlined custom-text field, app font on metadata,
 * {@code colorOnSurfaceVariant} token, {@code MpFields.integerSlider} for
 * preview size) driven through the real dialog construction reflectively
 * (the font-open entry point needs a MainActivity file-menu flow; the dialog
 * builder itself is the unit under test). Asserts slider range/step/initial
 * value, sample size tracking a user touch to 32sp, metadata text following
 * the size (including the SFNT line), and custom-text preview with fallback
 * to the sample string when cleared.
 */
@SdkSuppress(minSdkVersion = 29)
public class FontPreviewDialogInstrumentedTest {

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity host;
    private File fixture;
    private String fixtureName = "font-preview-fixture.ttf";

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixture = new File(context.getFilesDir(), fixtureName);
        if (fixture.exists()) fixture.delete();
        try (InputStream in = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream out = new FileOutputStream(fixture)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
        }
        assertTrue("Font fixture copied", fixture.isFile() && fixture.length() > 0);
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (fixture != null && fixture.exists()) fixture.delete();
    }

    @Test public void fontPreviewSliderAndCustomTextDriveSampleAndMeta()
            throws Exception {
        Typeface typeface = callOffMain(() -> Typeface.createFromFile(fixture));
        FontMetricsHelper.SfntInfo sfnt = callOffMain(() ->
                FontMetricsHelper.readSfntInfo(fixture));
        assertNotNull("Typeface loaded from fixture", typeface);
        assertNotNull("SFNT info parsed from fixture", sfnt);

        FileOpener opener = new FileOpener(host, new DialogUtil(host), true,
                null, null, null);
        Method showDialog = FileOpenerViewers.class.getDeclaredMethod(
                "showFontPreviewDialog", FileOpener.class, File.class, String.class, Typeface.class,
                FontMetricsHelper.SfntInfo.class);
        showDialog.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                showDialog.invoke(null, opener, fixture, fixtureName, typeface, sfnt);
            } catch (Exception e) {
                throw new AssertionError("showFontPreviewDialog failed", e);
            }
        });

        String expectedTitle = context.getString(R.string.font_preview) + ": " + fixtureName;
        View dialog = pollDialogStartingWith(expectedTitle, 30_000);
        assertNotNull("Font preview dialog shown", dialog);

        TextInputLayout customField = find(dialog, TextInputLayout.class);
        assertNotNull("Custom text outlined field present", customField);
        assertEquals("Custom field hint", context.getString(R.string.font_preview_custom_hint),
                customField.getHint() == null ? null : customField.getHint().toString());

        Slider slider = find(dialog, Slider.class);
        assertNotNull("Shared integer slider present", slider);
        assertEquals("Slider min", 10f, slider.getValueFrom(), 0.01f);
        assertEquals("Slider max", 46f, slider.getValueTo(), 0.01f);
        assertEquals("Slider step", 1f, slider.getStepSize(), 0.01f);
        assertEquals("Slider initial value", 20f, slider.getValue(), 0.01f);

        TextView sample = findSample(dialog);
        assertNotNull("Sample text present", sample);
        assertEquals("Sample starts at default string",
                context.getString(R.string.font_preview_sample),
                sample.getText().toString());
        assertTextSizeSp(sample, 20f);

        TextView meta = findMeta(dialog);
        assertNotNull("Metadata text present", meta);
        assertTrue("Meta names the fixture: " + meta.getText(),
                meta.getText().toString().contains(fixtureName));
        assertTrue("Meta shows initial 20sp: " + meta.getText(),
                meta.getText().toString().contains("Preview 20sp"));
        assertTrue("Meta shows SFNT line: " + meta.getText(),
                meta.getText().toString().contains("tables"));

        // Custom text drives the sample; clearing restores the default.
        instrumentation.runOnMainSync(() ->
                customField.getEditText().setText("Hello preview"));
        pollSampleText(sample, "Hello preview", 10_000);
        instrumentation.runOnMainSync(() -> customField.getEditText().setText(""));
        pollSampleText(sample, context.getString(R.string.font_preview_sample), 10_000);

        // User touch toward 32sp: sample + meta follow the landed step
        // (synthetic-touch coordinates may land a step off; assert against
        // the slider's actual value).
        touchSliderTo(slider, 32f);
        AtomicReference<Float> landed = new AtomicReference<>(-1f);
        instrumentation.runOnMainSync(() -> landed.set(slider.getValue()));
        float landedValue = landed.get();
        assertTrue("Slider moved from initial 20, landed: " + landedValue,
                Math.abs(landedValue - 32f) <= 1.01f);
        pollTextSizeSp(sample, landedValue, 10_000);
        pollMetaContains(meta, "Preview " + Math.round(landedValue) + "sp", 10_000);

        instrumentation.runOnMainSync(() -> {
            View ok = dialog.findViewById(android.R.id.button1);
            if (ok != null) ok.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private void assertTextSizeSp(TextView view, float expectedSp) {
        float scaledDensity = host.getResources().getDisplayMetrics().scaledDensity;
        assertEquals("Text size " + expectedSp + "sp",
                expectedSp * scaledDensity, view.getTextSize(), 1.0f);
    }

    private void pollTextSizeSp(TextView view, float expectedSp, long timeoutMs)
            throws Exception {
        float scaledDensity = host.getResources().getDisplayMetrics().scaledDensity;
        float expectedPx = expectedSp * scaledDensity;
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        float seen = -1f;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Float> current = new AtomicReference<>(-1f);
            instrumentation.runOnMainSync(() -> current.set(view.getTextSize()));
            seen = current.get();
            if (Math.abs(seen - expectedPx) <= 1.0f) return;
            Thread.sleep(200);
        }
        assertEquals("Text size " + expectedSp + "sp", expectedPx, seen, 1.0f);
    }

    private void pollSampleText(TextView sample, String expected, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String seen = null;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<String> current = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> current.set(sample.getText().toString()));
            seen = current.get();
            if (expected.equals(seen)) return;
            Thread.sleep(200);
        }
        assertEquals("Sample text", expected, seen);
    }

    private void pollMetaContains(TextView meta, String needle, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String seen = null;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<String> current = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> current.set(meta.getText().toString()));
            seen = current.get();
            if (seen != null && seen.contains(needle)) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Meta does not contain '" + needle + "': " + seen);
    }

    private void touchSliderTo(Slider slider, float targetValue) throws Exception {
        instrumentation.runOnMainSync(() -> {
            float fraction = (targetValue - slider.getValueFrom())
                    / (slider.getValueTo() - slider.getValueFrom());
            float x = slider.getPaddingLeft()
                    + fraction * (slider.getWidth() - slider.getPaddingLeft()
                            - slider.getPaddingRight());
            float y = slider.getHeight() / 2f;
            long now = SystemClock.uptimeMillis();
            MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0);
            MotionEvent up = MotionEvent.obtain(now, now + 50, MotionEvent.ACTION_UP, x, y, 0);
            slider.dispatchTouchEvent(down);
            slider.dispatchTouchEvent(up);
            down.recycle();
            up.recycle();
        });
        instrumentation.waitForIdleSync();
    }

    private TextView findSample(View dialog) {
        String sample = context.getString(R.string.font_preview_sample);
        return findTextViewContaining(dialog, sample.substring(0, 20));
    }

    private TextView findMeta(View dialog) {
        return findTextViewContaining(dialog, "Preview ");
    }

    private static TextView findTextViewContaining(View view, String needle) {
        if (view instanceof TextView textView && textView.getText() != null
                && textView.getText().toString().contains(needle)) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextViewContaining(group.getChildAt(i), needle);
                if (found != null) return found;
            }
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

    private View pollDialogStartingWith(String titlePrefix, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host) continue;
                View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (titleView instanceof TextView textView
                        && textView.getText().toString().startsWith(titlePrefix)) {
                    return root;
                }
            }
            Thread.sleep(200);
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

    private <T> T callOffMain(java.util.concurrent.Callable<T> task) throws Exception {
        FutureTask<T> future = new FutureTask<>(task);
        Thread thread = new Thread(future, "font-preview-io");
        thread.start();
        return future.get(30, TimeUnit.SECONDS);
    }
}
