package io.github.abdurazaaqmohammed.feature.hardening;
import io.github.abdurazaaqmohammed.ui.hardening.HardeningDialog;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleCallback;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * Actual #198 dialog windows on the existing debug gallery host. Window sizing
 * and font scaling are scoped to the fixture; no system display setting changes.
 * Apply is exercised only with no selected rules, so APK hardening/encryption and
 * signing never run. Activity/process recreation and appearance acceptance are
 * separate gates.
 */
@SdkSuppress(minSdkVersion = 29)
public class HardeningDialogInstrumentedTest {
    private static final int[] LABELS = {
            R.string.hardening_rule_debuggable, R.string.hardening_rule_test_only,
            R.string.hardening_rule_allow_backup, R.string.hardening_rule_cleartext,
            R.string.hardening_rule_encrypt_strings, R.string.hardening_rule_control_flow,
            R.string.hardening_rule_debug_guard, R.string.hardening_sign_after
    };

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final AtomicInteger applied = new AtomicInteger();
    private Context context;
    private ComponentGalleryActivity host;
    private View dialog;
    private SharedPreferences defaults;
    private SharedPreferences packs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private File directory;
    private File apk;
    private File font;
    private byte[] sourceBytes;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        defaults = PreferenceManager.getDefaultSharedPreferences(context);
        packs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(defaults.getAll());
        packsBefore = new HashMap<>(packs.getAll());
        directory = new File(context.getCacheDir(), "hardening-dialog-" + UUID.randomUUID());
        assertTrue("Private fixture directory created", directory.mkdir());
        font = new File(directory, "app-font.ttf");
        apk = new File(directory, "source.apk");
        copy(context, "fonts/mono.ttf", font);
        copy(instrumentation.getContext(), "aapt2-fixture.apk", apk);
        sourceBytes = Files.readAllBytes(apk.toPath());
        instrumentation.runOnMainSync(() -> {
            ComponentGalleryActivity.setReviewConfiguration(null);
            ThemePacks.deactivate(context);
            assertTrue(defaults.edit().remove(ThemeRegistry.ACCENT_PREF_KEY)
                    .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY).commit());
        });
    }

    @After public void tearDown() throws Exception {
        // Attempt every restore even when closing the host or an earlier step fails.
        List<Throwable> failures = new ArrayList<>();
        cleanup(failures, this::finishHost);
        cleanup(failures, () -> instrumentation.runOnMainSync(
                () -> ComponentGalleryActivity.setReviewConfiguration(null)));
        if (defaultsBefore != null) cleanup(failures, () -> restore(defaults, defaultsBefore));
        if (packsBefore != null) cleanup(failures, () -> restore(packs, packsBefore));
        if (defaultsBefore != null) {
            cleanup(failures, () -> instrumentation.runOnMainSync(() -> {
                ThemePacks.invalidateCachedSnapshot();
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            }));
        }
        for (File owned : new File[]{apk, font, directory}) {
            cleanup(failures, () -> {
                if (owned != null && owned.exists()) assertTrue("Owned fixture removed: " + owned, owned.delete());
            });
        }
        if (!failures.isEmpty()) {
            AssertionError error = new AssertionError("Hardening dialog fixture cleanup failed");
            for (Throwable failure : failures) error.addSuppressed(failure);
            throw error;
        }
    }

    @Test public void eightRulesKeepDefaultsThemeFontAndReachableActions() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            for (boolean customFont : new boolean[]{false, true}) {
                launch(theme, customFont, 1.0f);
                show();
                assertDefaultsAndChrome(customFont);
                for (int i = 0; i < LABELS.length; i++) {
                    MaterialCheckBox box = box(i);
                    reveal(box);
                    AtomicBoolean checked = new AtomicBoolean();
                    instrumentation.runOnMainSync(() -> checked.set(box.isChecked()));
                    tap(box);
                    instrumentation.runOnMainSync(() ->
                            assertEquals("Each rule toggles", !checked.get(), box.isChecked()));
                    tap(box);
                    instrumentation.runOnMainSync(() ->
                            assertEquals("Second click restores selection", checked.get(), box.isChecked()));
                    assertActions();
                }
                cancel(false);
                assertNoWork();
            }
        }
    }

    @Test public void shortNarrowLargeFontWindowsBoundBodyAndKeepBothActionsVisible() throws Exception {
        launch(BuiltInThemes.DARK_ID, true, 1.6f);
        show();
        assertDefaultsAndChrome(true);
        reveal(box(4));
        tap(box(4));
        // Includes a landscape-shaped window, a narrow window and their combined
        // constraint. Resizing the real window also exercises remeasurement.
        for (int[] size : new int[][]{{640, 320}, {240, 480}, {240, 440}}) {
            instrumentation.runOnMainSync(() -> {
                WindowManager.LayoutParams params = new WindowManager.LayoutParams();
                params.copyFrom((WindowManager.LayoutParams) dialog.getLayoutParams());
                View hostRoot = host.getWindow().getDecorView();
                params.width = Math.min(dp(size[0]), hostRoot.getWidth());
                params.height = Math.min(dp(size[1]), hostRoot.getHeight());
                host.getWindowManager().updateViewLayout(dialog, params);
            });
            settle();
            instrumentation.runOnMainSync(() -> {
                NestedScrollView body = body();
                assertTrue("Real body honors the height cap after AppCompat attachment",
                        body.getHeight() <= Math.round(body.getResources().getDisplayMetrics().heightPixels * 0.55f));
                assertTrue("Rules overflow into the bounded scroll viewport", body.canScrollVertically(-1)
                        || body.canScrollVertically(1));
                assertTrue("Resize preserves encryption draft", box(4).isChecked());
                if (size[0] == 240) {
                    Button apply = dialog.findViewById(android.R.id.button1);
                    assertEquals("Narrow large-font fixture keeps shared horizontal actions",
                            LinearLayout.HORIZONTAL, ((LinearLayout) apply.getParent()).getOrientation());
                }
            });
            assertActions();
            for (int i = 0; i < LABELS.length; i++) {
                reveal(box(i));
                assertActions();
            }
        }
        cancel(false);
        assertNoWork();
    }

    @Test public void cancelBackAndEmptyApplyDiscardDraftsWithoutWriting() throws Exception {
        launch(BuiltInThemes.LIGHT_ID, false, 1.0f);
        for (boolean back : new boolean[]{false, true}) {
            show();
            for (int i = 0; i < LABELS.length; i++) {
                MaterialCheckBox box = box(i);
                reveal(box);
                tap(box);
            }
            cancel(back);
            assertNoWork();
            show();
            assertDefaultsAndChrome(false);
            cancel(false);
        }
        show();
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < LABELS.length; i++) box(i).setChecked(false);
        });
        assertActions();
        instrumentation.runOnMainSync(() -> dialog.findViewById(android.R.id.button1).performClick());
        settle();
        instrumentation.runOnMainSync(() -> assertFalse("Empty Apply keeps existing dismissal contract", dialog.isAttachedToWindow()));
        assertNoWork();
        show();
        assertDefaultsAndChrome(false);
        cancel(false);
    }

    private void launch(String theme, boolean customFont, float scale) throws Exception {
        finishHost();
        instrumentation.runOnMainSync(() -> {
            assertTrue(defaults.edit().putString(AppFont.PREF_KEY,
                    customFont ? font.getAbsolutePath() : "").commit());
            AppFont.invalidate();
            ThemeRegistry.setCurrentId(context, theme);
            Configuration review = new Configuration(context.getResources().getConfiguration());
            review.fontScale = scale;
            ComponentGalleryActivity.setReviewConfiguration(review);
        });
        host = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        settle();
        assertEquals("Scoped font scale reaches host", scale,
                host.getResources().getConfiguration().fontScale, 0.01f);
    }

    private void show() throws Exception {
        instrumentation.runOnMainSync(() -> HardeningDialog.show(host, apk, applied::incrementAndGet));
        settle();
        AtomicReference<View> found = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (owner(root.getContext()) == host && root.isAttachedToWindow()
                        && root.findViewById(android.R.id.button1) != null
                        && text(root, host.getString(R.string.hardening_title)) != null) {
                    found.set(root);
                    break;
                }
            }
        });
        dialog = found.get();
        assertNotNull("Real host-owned hardening dialog shown", dialog);
        instrumentation.runOnMainSync(() -> body().setSmoothScrollingEnabled(false));
    }

    private void assertDefaultsAndChrome(boolean customFont) {
        instrumentation.runOnMainSync(() -> {
            assertEquals("All eight rules remain present", LABELS.length, all(dialog, MaterialCheckBox.class).size());
            assertTrue("Actual body is bounded after AppCompat attachment", body().getHeight()
                    <= Math.round(body().getResources().getDisplayMetrics().heightPixels * 0.55f));
            TextView intro = text(dialog, host.getString(R.string.hardening_intro));
            assertNotNull("Introduction preserved", intro);
            assertEquals("Introduction uses live builder-context token", MaterialColors.getColor(intro,
                    com.google.android.material.R.attr.colorOnSurfaceVariant), intro.getCurrentTextColor());
            assertFont(intro, customFont);
            for (int i = 0; i < LABELS.length; i++) {
                MaterialCheckBox box = box(i);
                assertEquals("DEX stages are opt-in, manifest rules default on",
                        i != 4 && i != 5 && i != 6, box.isChecked());
                assertTrue("Shared checkbox has a 48dp target", box.getHeight() >= dp(48));
                assertTrue("Checkbox is focusable", box.isFocusable());
                assertEquals("Control retains the themed activity owner", owner(intro.getContext()), owner(box.getContext()));
                assertEquals("Builder surface token reaches control", MaterialColors.getColor(intro,
                                com.google.android.material.R.attr.colorSurface), MaterialColors.getColor(box,
                                com.google.android.material.R.attr.colorSurface));
                assertFont(box, customFont);
                AccessibilityNodeInfo node = box.createAccessibilityNodeInfo();
                try {
                    assertTrue("Rule is announced as checkable", node.isCheckable());
                    assertEquals("Rule exposes checked state", box.isChecked(), node.isChecked());
                    assertEquals("Rule exposes its label", box.getText().toString(), node.getText().toString());
                } finally {
                    node.recycle();
                }
            }
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            assertNotNull("Shared title preserved", title);
            assertFont(title, customFont);
        });
        assertActions();
    }

    private void assertActions() {
        instrumentation.runOnMainSync(() -> {
            for (int id : new int[]{android.R.id.button2, android.R.id.button1}) {
                Button action = dialog.findViewById(id);
                assertNotNull("Cancel/Apply exists", action);
                assertEquals("Action label preserved", host.getString(id == android.R.id.button2
                        ? android.R.string.cancel : R.string.hardening_apply), action.getText().toString());
                assertTrue("Action stays enabled", action.isEnabled());
                assertTrue("Action has a 48dp target", action.getHeight() >= dp(48) && action.getWidth() >= dp(48));
                assertFullyVisible(action);
                assertReadable(action);
                assertFont(action, !defaults.getString(AppFont.PREF_KEY, "").isEmpty());
            }
        });
    }

    private void reveal(MaterialCheckBox box) throws Exception {
        // requestRectangleOnScreen's scroll delta does not land reliably for
        // this NestedScrollView/dialog geometry (box left below the viewport
        // with only a sliver visible); scroll deterministically instead.
        instrumentation.runOnMainSync(() -> {
            NestedScrollView scroll = body();
            if (scroll.getChildCount() == 0 || scroll.getChildAt(0).getHeight() == 0) {
                box.requestRectangleOnScreen(
                        new Rect(0, 0, box.getWidth(), box.getHeight()), false);
                return;
            }
            int[] b = new int[2];
            int[] s = new int[2];
            box.getLocationOnScreen(b);
            scroll.getLocationOnScreen(s);
            int topInContent = b[1] - s[1] + scroll.getScrollY();
            int maxScroll = Math.max(0, scroll.getChildAt(0).getHeight() - scroll.getHeight());
            int target = Math.max(0, Math.min(
                    topInContent - Math.max(0, (scroll.getHeight() - box.getHeight()) / 2),
                    maxScroll));
            scroll.scrollTo(0, target);
        });
        settle();
        instrumentation.runOnMainSync(() -> {
            if (box.getHeight() > body().getHeight()) {
                // At narrow width + large font the longest rule labels wrap
                // taller than the capped scroll viewport, so no scroll
                // position can show the whole control at once. The reachable
                // contract is top-aligned visibility inside the body (the
                // tick and first lines stay tappable; the rest scrolls in).
                Rect visible = new Rect();
                assertTrue("Tall control is on screen", box.getGlobalVisibleRect(visible));
                assertTrue("Tall control fills the body viewport",
                        visible.height() >= Math.min(box.getHeight(), body().getHeight()) - 2);
            } else {
                assertFullyVisible(box);
            }
            assertReadable(box);
        });
    }

    // CompoundButton toggles from its touch handling and production registers
    // no OnClickListener, so performClick() does not toggle it. Dispatch a
    // real touch tap at the checkbox center instead. View posts the click
    // on ACTION_UP, so idle-sync after dispatching flushes the toggle before
    // callers assert checked state in a later main-sync block.
    private void tap(View view) throws Exception {
        instrumentation.runOnMainSync(() -> dispatchTap(view));
        instrumentation.waitForIdleSync();
    }

    private static void dispatchTap(View view) {
        long downTime = SystemClock.uptimeMillis();
        MotionEvent.PointerProperties[] properties = {new MotionEvent.PointerProperties()};
        properties[0].id = 0;
        properties[0].toolType = MotionEvent.TOOL_TYPE_FINGER;
        MotionEvent.PointerCoords[] coords = {new MotionEvent.PointerCoords()};
        coords[0].x = view.getWidth() / 2f;
        coords[0].y = view.getHeight() / 2f;
        coords[0].pressure = 1f;
        MotionEvent down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN,
                1, properties, coords, 0, 0, 1f, 1f, 0, 0,
                InputDevice.SOURCE_TOUCHSCREEN, 0);
        MotionEvent up = MotionEvent.obtain(downTime, downTime + 50, MotionEvent.ACTION_UP,
                1, properties, coords, 0, 0, 1f, 1f, 0, 0,
                InputDevice.SOURCE_TOUCHSCREEN, 0);
        try {
            view.dispatchTouchEvent(down);
            view.dispatchTouchEvent(up);
        } finally {
            down.recycle();
            up.recycle();
        }
    }

    private void cancel(boolean back) throws Exception {
        assertActions();
        if (back) instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        else instrumentation.runOnMainSync(() -> dialog.findViewById(android.R.id.button2).performClick());
        settle();
        instrumentation.runOnMainSync(() -> assertFalse("Cancel/Back dismisses", dialog.isAttachedToWindow()));
    }

    private void assertNoWork() throws Exception {
        assertEquals("No successful hardening callback", 0, applied.get());
        assertArrayEquals("Source APK stays byte-for-byte intact", sourceBytes, Files.readAllBytes(apk.toPath()));
        String[] names = directory.list();
        assertNotNull(names);
        assertEquals("No hardened output created", 2, names.length);
    }

    private void settle() throws Exception {
        instrumentation.waitForIdleSync();
        if (host == null) return;
        CountDownLatch frames = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> host.getWindow().getDecorView()
                .postOnAnimation(() -> host.getWindow().getDecorView().postOnAnimation(frames::countDown)));
        assertTrue("Dialog frames settle", frames.await(5, TimeUnit.SECONDS));
        instrumentation.waitForIdleSync();
    }

    private void finishHost() throws Exception {
        if (host == null) return;
        Activity closing = host;
        CountDownLatch destroyed = new CountDownLatch(1);
        ActivityLifecycleCallback callback = (activity, stage) -> {
            if (activity == closing && stage == Stage.DESTROYED) destroyed.countDown();
        };
        instrumentation.runOnMainSync(() -> {
            ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(callback);
            if (dialog != null && dialog.isAttachedToWindow()) {
                dialog.findViewById(android.R.id.button2).performClick();
            }
            if (closing.isDestroyed()) destroyed.countDown();
            else closing.finish();
        });
        try {
            assertTrue("Host closes before restoring appearance", destroyed.await(10, TimeUnit.SECONDS));
            instrumentation.waitForIdleSync();
            host = null;
            dialog = null;
        } finally {
            instrumentation.runOnMainSync(() -> ActivityLifecycleMonitorRegistry.getInstance()
                    .removeLifecycleCallback(callback));
        }
    }

    private MaterialCheckBox box(int index) {
        AtomicReference<MaterialCheckBox> found = new AtomicReference<>();
        // Also called from the instrumentation thread when choosing a scroll target.
        Runnable lookup = () -> {
            for (MaterialCheckBox box : all(dialog, MaterialCheckBox.class)) {
                if (host.getString(LABELS[index]).contentEquals(box.getText())) {
                    found.set(box);
                    break;
                }
            }
        };
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) lookup.run();
        else instrumentation.runOnMainSync(lookup);
        assertNotNull("Hardening rule present: " + index, found.get());
        return found.get();
    }

    private NestedScrollView body() {
        return (NestedScrollView) box(0).getParent().getParent();
    }

    private int dp(int value) { return Math.round(value * host.getResources().getDisplayMetrics().density); }

    private static void assertFullyVisible(View view) {
        Rect visible = new Rect();
        assertTrue("Control is on screen", view.getGlobalVisibleRect(visible));
        assertEquals("Control fits horizontally", view.getWidth(), visible.width());
        assertEquals("Control fits vertically", view.getHeight(), visible.height());
        Rect frame = new Rect();
        view.getWindowVisibleDisplayFrame(frame);
        assertTrue("Control stays within visible display frame", frame.contains(visible));
    }

    private static void assertReadable(TextView view) {
        assertNotNull("Control text laid out", view.getLayout());
        for (int line = 0; line < view.getLineCount(); line++) {
            assertEquals("No truncated label", 0, view.getLayout().getEllipsisCount(line));
        }
        assertTrue("All label lines fit vertically", view.getLayout().getHeight()
                <= view.getHeight() - view.getCompoundPaddingTop() - view.getCompoundPaddingBottom());
    }

    private static void assertFont(TextView view, boolean custom) {
        if (!custom) return;
        Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Bundled custom app font loaded", font);
        assertEquals("App font preserves emphasis", Typeface.create(font, view.getTypeface().getStyle()), view.getTypeface());
    }

    private static Activity owner(Context context) {
        while (context instanceof ContextWrapper wrapper) {
            if (context instanceof Activity activity) return activity;
            context = wrapper.getBaseContext();
        }
        return context instanceof Activity activity ? activity : null;
    }

    private static TextView text(View root, String value) {
        for (TextView view : all(root, TextView.class)) {
            if (value.contentEquals(view.getText())) return view;
        }
        return null;
    }

    private static <T extends View> List<T> all(View view, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (type.isInstance(view)) result.add(type.cast(view));
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) result.addAll(all(group.getChildAt(i), type));
        }
        return result;
    }

    private static void copy(Context source, String asset, File destination) throws Exception {
        try (InputStream input = source.getAssets().open(asset);
             FileOutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        }
    }

    @SuppressWarnings("unchecked")
    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor editor = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (value instanceof String) editor.putString(key, (String) value);
            else if (value instanceof Integer) editor.putInt(key, (Integer) value);
            else if (value instanceof Long) editor.putLong(key, (Long) value);
            else if (value instanceof Float) editor.putFloat(key, (Float) value);
            else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
            else if (value instanceof Set) editor.putStringSet(key, new HashSet<>((Set<String>) value));
        }
        assertTrue("Preferences restored", editor.commit());
    }

    private interface Cleanup { void run() throws Exception; }

    private static void cleanup(List<Throwable> failures, Cleanup action) {
        try {
            action.run();
        } catch (Throwable failure) {
            failures.add(failure);
        }
    }
}
