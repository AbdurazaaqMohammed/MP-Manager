package io.github.abdurazaaqmohammed.ui.common.components;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.widget.PopupMenu;
import androidx.core.graphics.ColorUtils;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;

/** Real popup windows, selection and Back cancellation, scoped to the isolated gallery. */
@SdkSuppress(minSdkVersion = 29)
public class ComponentGalleryPopupInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private String savedTheme;
    private ComponentGalleryActivity activity;
    private PopupMenu popup;

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        savedTheme = ThemeRegistry.getCurrentId(context);
    }

    @After public void tearDown() {
        close();
        instrumentation.runOnMainSync(() -> {
            ComponentGalleryActivity.setReviewConfiguration(null);
            ThemeRegistry.setCurrentId(context, savedTheme);
        });
        instrumentation.waitForIdleSync();
    }

    @Test public void themedPopupSelectionAndBackAtRtlLargeFont() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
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
            AtomicInteger selected = new AtomicInteger();
            show(selected);
            ListView list = findPopup();
            assertNotNull("Popup is displayed", list);
            settle(list);
            Bitmap screenshot = instrumentation.getUiAutomation().takeScreenshot();
            assertNotNull(screenshot);
            instrumentation.runOnMainSync(() -> {
                assertEquals(View.LAYOUT_DIRECTION_RTL, list.getLayoutDirection());
                for (int i = 0; i < list.getChildCount(); i++) {
                    View row = list.getChildAt(i);
                    TextView title = row.findViewById(androidx.appcompat.R.id.title);
                    assertNotNull("Popup exposes its title", title);
                    assertEquals(MaterialColors.getColor(activity,
                            com.google.android.material.R.attr.colorOnSurface, Color.MAGENTA),
                            title.getCurrentTextColor());
                    assertTrue("Menu row has a 48dp target", row.getHeight() >=
                            Math.round(48 * row.getResources().getDisplayMetrics().density));
                    assertNotNull(title.getLayout());
                    for (int line = 0; line < title.getLineCount(); line++) {
                        assertEquals("Menu title fits", 0, title.getLayout().getEllipsisCount(line));
                    }
                    int[] location = new int[2];
                    list.getLocationOnScreen(location);
                    int background = screenshot.getPixel(location[0] + list.getWidth() - 3,
                            location[1] + row.getTop() + row.getHeight() / 2);
                    assertTrue("Rendered menu text contrasts with popup surface",
                            ColorUtils.calculateContrast(title.getCurrentTextColor(), background) >= 4.5);
                }
            });
            File folder = new File(context.getExternalFilesDir(null), "popup_review");
            assertTrue(folder.isDirectory() || folder.mkdirs());
            try (FileOutputStream output = new FileOutputStream(new File(folder, theme + ".png"))) {
                screenshot.compress(Bitmap.CompressFormat.PNG, 100, output);
            } finally {
                screenshot.recycle();
            }
            CountDownLatch selectedWindowClosed = whenDetached(list);
            instrumentation.runOnMainSync(() -> {
                View row = list.getChildAt(1);
                assertNotNull(row);
                assertTrue(list.performItemClick(row, 1, list.getAdapter().getItemId(1)));
            });
            assertTrue("Selected popup window closes", selectedWindowClosed.await(5, TimeUnit.SECONDS));
            instrumentation.waitForIdleSync();
            assertEquals("Selection delivers the stable menu ID", 42, selected.get());
            assertNull("Selection dismisses the popup", findPopup());
            selected.set(0);
            show(selected);
            ListView reopened = findPopup();
            assertNotNull(reopened);
            CountDownLatch cancelledWindowClosed = whenDetached(reopened);
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            assertTrue("Cancelled popup window closes", cancelledWindowClosed.await(5, TimeUnit.SECONDS));
            instrumentation.waitForIdleSync();
            assertNull("Back dismisses the popup", findPopup());
            assertEquals("Back does not select an action", 0, selected.get());
            close();
        }
    }

    private void show(AtomicInteger selected) {
        instrumentation.runOnMainSync(() -> popup = PopupMenus.show(activity.scaffold().toolbar(), menu -> {
            menu.add(0, 41, 0, "Copy dummy state").setIcon(android.R.drawable.ic_menu_edit);
            menu.add(0, 42, 1, "Clear dummy note").setIcon(android.R.drawable.ic_menu_delete);
        }, item -> {
            selected.set(item.getItemId());
            return true;
        }));
        instrumentation.waitForIdleSync();
    }

    private ListView findPopup() {
        ListView[] found = new ListView[1];
        instrumentation.runOnMainSync(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                ListView list = findList(root);
                if (list != null && list.isShown() && list.getAdapter() != null
                        && list.getAdapter().getCount() == 2) found[0] = list;
            }
        });
        return found[0];
    }

    private static ListView findList(View view) {
        if (view instanceof ListView list) return list;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                ListView found = findList(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private void settle(View view) throws Exception {
        CountDownLatch frames = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> view.postOnAnimation(() ->
                view.postOnAnimation(frames::countDown)));
        assertTrue("Popup frames settle", frames.await(5, TimeUnit.SECONDS));
        instrumentation.waitForIdleSync();
    }

    private CountDownLatch whenDetached(View view) {
        CountDownLatch detached = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> view.addOnAttachStateChangeListener(
                new View.OnAttachStateChangeListener() {
                    @Override public void onViewAttachedToWindow(View attachedView) { }
                    @Override public void onViewDetachedFromWindow(View detachedView) {
                        detachedView.removeOnAttachStateChangeListener(this);
                        detached.countDown();
                    }
                }));
        return detached;
    }

    private void close() {
        instrumentation.runOnMainSync(() -> {
            if (popup != null) popup.dismiss();
            popup = null;
            if (activity != null) activity.finish();
            activity = null;
        });
        instrumentation.waitForIdleSync();
    }
}
