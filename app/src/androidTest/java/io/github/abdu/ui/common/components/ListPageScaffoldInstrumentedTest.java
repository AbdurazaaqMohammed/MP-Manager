package io.github.abdu.ui.common.components;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ListReferenceActivity;
import io.github.abdu.ui.common.theme.BuiltInThemes;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.components.ListPageScaffold;

/**
 * Behavioral and rendered-layout coverage for {@link ListPageScaffold} through
 * the debug-only reference list.
 *
 * <p>Checks real row selection plus the detail header, removal/empty/content
 * transitions from the footer actions, selection and scroll survival across an
 * actual activity recreation, gallery launch wiring, and light/dark/black
 * rendered captures at 1.3x font scale with an RTL layout. All values are dummy
 * in-memory sample data.
 */
@SdkSuppress(minSdkVersion = 30)
public class ListPageScaffoldInstrumentedTest {

    private static final String[] THEMES = {
            BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID
    };
    private static final float REVIEW_FONT_SCALE = 1.3f;
    private static final int SEED_COUNT = 8;

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ListReferenceActivity list;
    private ComponentGalleryActivity gallery;
    private String savedTheme;

    @Before
    public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        savedTheme = ThemeRegistry.getCurrentId(context);
    }

    @After
    public void tearDown() {
        closeList();
        closeGallery();
        instrumentation.runOnMainSync(() -> {
            ListReferenceActivity.setReviewConfiguration(null);
            ComponentGalleryActivity.setReviewConfiguration(null);
            if (savedTheme != null) ThemeRegistry.setCurrentId(context, savedTheme);
        });
        instrumentation.waitForIdleSync();
    }

    @Test
    public void selectionDetailAndEmptyContentTransition() throws Exception {
        openList(BuiltInThemes.LIGHT_ID);
        ListPageScaffold scaffold = scaffold();
        assertEquals(SEED_COUNT, scaffold.itemCount());
        assertTrue("Fresh bind starts in the empty state", list.initialEmptyStateWasEmpty());
        assertEquals("Content state shows the list", View.VISIBLE, scaffold.list().getVisibility());
        assertEquals("Content state hides the empty message", View.GONE,
                scaffold.emptyView().getVisibility());
        assertFalse("No selection means no detail", list.detailVisible());

        // Tapping a real row selects it and fills the detail header.
        clickRow(0);
        assertEquals(0, scaffold.selectedIndex());
        assertTrue(list.detailVisible());
        assertEquals("Weekly report", String.valueOf(list.detailTitle()));
        assertTrue("Selected row exposes its state", rowAt(0).isSelected());
        assertTrue("Row keeps an accessible name",
                String.valueOf(rowAt(0).getContentDescription()).contains("Weekly report"));

        // Replacing items keeps a still-valid position selected and refreshes
        // the detail callback with the item now at that position.
        List<ListPageScaffold.Item> replacement = new ArrayList<>();
        replacement.add(new ListPageScaffold.Item("Replaced title", "Replaced supporting"));
        for (int i = 1; i < SEED_COUNT; i++) replacement.add(scaffold.itemAt(i));
        instrumentation.runOnMainSync(() -> scaffold.setItems(replacement));
        instrumentation.waitForIdleSync();
        awaitFrame();
        assertEquals("Replacement keeps the position-based selection", 0,
                scaffold.selectedIndex());
        assertEquals("Replacement refreshes the selected detail", "Replaced title",
                String.valueOf(list.detailTitle()));

        // Selecting another row moves both the state and the detail.
        clickRow(2);
        assertEquals(2, scaffold.selectedIndex());
        assertEquals("Archive", String.valueOf(list.detailTitle()));
        assertTrue(rowAt(2).isSelected());
        assertFalse(rowAt(0).isSelected());

        // Remove selected: list shrinks, selection clears and detail hides.
        MaterialButton remove = (MaterialButton) list.findTagged("list_remove");
        assertNotNull(remove);
        click(remove);
        assertEquals(SEED_COUNT - 1, scaffold.itemCount());
        assertEquals(RecyclerView.NO_POSITION, scaffold.selectedIndex());
        assertFalse(list.detailVisible());

        // Clear: empty state replaces the list.
        MaterialButton clear = (MaterialButton) list.findTagged("list_clear");
        assertNotNull(clear);
        click(clear);
        assertEquals(0, scaffold.itemCount());
        assertEquals(View.VISIBLE, scaffold.emptyView().getVisibility());
        assertEquals(View.GONE, scaffold.list().getVisibility());
        assertTrue("Empty message is meaningful",
                String.valueOf(scaffold.emptyView().getText()).length() > 0);

        // Add: content state returns and the new row can be selected.
        MaterialButton add = (MaterialButton) list.findTagged("list_add");
        assertNotNull(add);
        click(add);
        assertEquals(1, scaffold.itemCount());
        assertEquals(View.VISIBLE, scaffold.list().getVisibility());
        assertEquals(View.GONE, scaffold.emptyView().getVisibility());
        clickRow(0);
        assertEquals("Added item 1", String.valueOf(list.detailTitle()));
    }

    @Test
    public void selectionAndScrollSurviveRecreation() throws Exception {
        openList(BuiltInThemes.LIGHT_ID);
        final ListPageScaffold scaffold = scaffold();

        // Enough rows to make the scroll anchor meaningful.
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < 24; i++) {
                scaffold.addItem(new ListPageScaffold.Item(
                        "Extra row " + i, "Supporting " + i));
            }
        });
        instrumentation.waitForIdleSync();
        awaitFrame();
        assertEquals(SEED_COUNT + 24, scaffold.itemCount());

        // Add one sample before recreation so the counter round-trip is real.
        instrumentation.runOnMainSync(list::addSample);
        instrumentation.waitForIdleSync();
        awaitFrame();
        final int expectedCount = scaffold.itemCount();
        assertEquals(SEED_COUNT + 24 + 1, expectedCount);

        clickRow(20);
        assertEquals(20, scaffold.selectedIndex());
        String expectedTitle = String.valueOf(scaffold.itemAt(20).title());
        assertEquals(expectedTitle, String.valueOf(list.detailTitle()));
        LinearLayoutManager manager = (LinearLayoutManager) scaffold.list().getLayoutManager();
        int firstBefore = manager.findFirstVisibleItemPosition();

        Instrumentation.ActivityMonitor monitor =
                instrumentation.addMonitor(ListReferenceActivity.class.getName(), null, false);
        try {
            final ListReferenceActivity previous = list;
            instrumentation.runOnMainSync(previous::recreate);
            Activity recreated = monitor.waitForActivityWithTimeout(5000);
            assertNotNull("Recreation must produce a new activity", recreated);
            assertTrue("Recreated instance must differ", recreated != previous);
            instrumentation.waitForIdleSync();
            list = (ListReferenceActivity) recreated;
            awaitFrame();

            ListPageScaffold restored = scaffold();
            assertEquals("Items restore from the explicit draft", expectedCount,
                    restored.itemCount());
            assertEquals("Selection survives recreation", 20, restored.selectedIndex());
            assertEquals("Detail follows the restored selection", expectedTitle,
                    String.valueOf(list.detailTitle()));
            assertTrue("Detail is visible after recreation", list.detailVisible());

            LinearLayoutManager restoredManager =
                    (LinearLayoutManager) restored.list().getLayoutManager();
            int firstAfter = restoredManager.findFirstVisibleItemPosition();
            assertTrue("Scroll anchor restored near " + firstBefore + " but was " + firstAfter,
                    Math.abs(firstAfter - firstBefore) <= 3);

            // Appending after recreation must continue the counter, not replay
            // "Added item 1" from a reset field.
            instrumentation.runOnMainSync(list::addSample);
            instrumentation.waitForIdleSync();
            assertEquals("Appending after recreation continues the sample counter",
                    expectedCount + 1, restored.itemCount());
            assertEquals("Added item 2",
                    String.valueOf(restored.itemAt(expectedCount).title()));
        } finally {
            instrumentation.removeMonitor(monitor);
        }

        // Up navigation follows the same discard path.
        View navigation = navigationButton();
        assertNotNull("Toolbar exposes an up affordance", navigation);
        instrumentation.runOnMainSync(navigation::performClick);
        instrumentation.waitForIdleSync();
        assertTrue("Up navigation finishes the list page", list.isFinishing());
    }

    @Test
    public void galleryToolbarMenuOpensListReference() throws Exception {
        openGallery();
        assertNotNull(gallery.scaffold());
        assertNotNull("List reference is registered in the gallery toolbar menu",
                gallery.scaffold().toolbar().getMenu()
                        .findItem(ComponentGalleryActivity.MENU_LIST_REFERENCE));

        Instrumentation.ActivityMonitor monitor =
                instrumentation.addMonitor(ListReferenceActivity.class.getName(), null, false);
        try {
            boolean[] dispatched = {false};
            instrumentation.runOnMainSync(() -> dispatched[0] =
                    gallery.scaffold().toolbar().getMenu().performIdentifierAction(
                            ComponentGalleryActivity.MENU_LIST_REFERENCE, 0));
            assertTrue("Toolbar menu action dispatches", dispatched[0]);
            Activity opened = monitor.waitForActivityWithTimeout(5000);
            assertNotNull("Gallery action opens the reference list", opened);
            assertTrue(opened instanceof ListReferenceActivity);
            instrumentation.waitForIdleSync();
            list = (ListReferenceActivity) opened;
            assertNotNull("Reference list uses the shared scaffold", list.scaffold());
            assertTrue("Reference list is populated", list.itemCount() > 0);
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    @Test
    public void listLayoutAcrossThemesAtRtlLargeFont() throws Exception {
        for (String theme : THEMES) {
            openList(theme);
            assertListLayout(theme);

            clickRow(0);
            assertEquals("Weekly report", String.valueOf(list.detailTitle()));
            assertTrue("Detail header is visible in " + theme, list.detailVisible());
            assertReadable(detailText().getCurrentTextColor(), surface());
            captureScreen(theme + "_rtl_large_detail");

            MaterialButton clear = (MaterialButton) list.findTagged("list_clear");
            assertNotNull(clear);
            click(clear);
            awaitFrame();
            assertEmptyLayout(theme);
            captureScreen(theme + "_rtl_large_empty");
        }
    }

    // ------------------------------------------------------------------
    // Layout assertions and rendered captures

    private void assertListLayout(String theme) {
        ListPageScaffold scaffold = scaffold();
        assertNotNull(scaffold);
        assertEquals("List reference", String.valueOf(scaffold.toolbar().getTitle()));
        assertEquals("Page title is exposed to accessibility", "List reference",
                String.valueOf(ViewCompat.getAccessibilityPaneTitle(scaffold.root())));
        assertNotNull("Up affordance has an icon", scaffold.toolbar().getNavigationIcon());
        assertNotNull("Up affordance has a spoken label",
                scaffold.toolbar().getNavigationContentDescription());

        assertEquals(SEED_COUNT, scaffold.itemCount());
        assertEquals(View.VISIBLE, scaffold.list().getVisibility());
        assertEquals(View.GONE, scaffold.emptyView().getVisibility());

        int surface = surface();
        View row = rowAt(0);
        assertNotNull("First row is laid out in " + theme, row);
        assertTrue("Row meets the touch target in " + theme + ": " + row.getHeight(),
                row.getHeight() >= dp(48));
        assertNotNull("Row keeps an accessible name in " + theme, row.getContentDescription());
        assertRowGeometry(theme);

        ListPageScaffold.Item first = scaffold.itemAt(0);
        TextView title = textView(String.valueOf(first.title()));
        TextView supporting = textView(String.valueOf(first.supporting()));
        assertNotNull("Row title is rendered", title);
        assertNotNull("Row supporting line is rendered", supporting);
        assertReadable(title.getCurrentTextColor(), surface);
        assertReadable(supporting.getCurrentTextColor(), surface);
        assertRowsNotEllipsized(title);
        assertRowsNotEllipsized(supporting);

        // The long supporting label on the second sample must wrap, not clip.
        ListPageScaffold.Item longItem = scaffold.itemAt(1);
        TextView longSupporting = textView(String.valueOf(longItem.supporting()));
        assertNotNull("Long supporting label is rendered", longSupporting);
        assertRowsNotEllipsized(longSupporting);

        for (String tag : new String[]{"list_add", "list_remove", "list_clear"}) {
            TextView action = (TextView) list.findTagged(tag);
            assertNotNull("Missing footer action " + tag, action);
            assertTrue("Footer action touch target " + tag + " measured " + action.getHeight(),
                    action.getHeight() >= dp(48));
            assertNotNull(action.getLayout());
            for (int line = 0; line < action.getLineCount(); line++) {
                assertEquals("Footer action label is not truncated: " + tag, 0,
                        action.getLayout().getEllipsisCount(line));
            }
        }
    }

    private void assertEmptyLayout(String theme) {
        ListPageScaffold scaffold = scaffold();
        assertEquals(0, scaffold.itemCount());
        assertEquals("Empty state shows its message in " + theme, View.VISIBLE,
                scaffold.emptyView().getVisibility());
        assertEquals("Empty state hides the list in " + theme, View.GONE,
                scaffold.list().getVisibility());
        assertTrue("Empty message is present in " + theme,
                String.valueOf(scaffold.emptyView().getText()).length() > 0);
        assertReadable(scaffold.emptyView().getCurrentTextColor(), surface());
        assertFalse("Empty state clears the detail", list.detailVisible());
    }

    private void assertRowsNotEllipsized(TextView view) {
        assertNotNull(view.getLayout());
        for (int line = 0; line < view.getLineCount(); line++) {
            assertEquals("Row label is not truncated: " + view.getText(), 0,
                    view.getLayout().getEllipsisCount(line));
        }
    }

    /**
     * Rows must fill the recycler, not wrap their content: short and long rows
     * need the same width so the selection strip and labels stay on a common
     * leading edge with a 16dp gutter on both sides.
     */
    private void assertRowGeometry(String theme) {
        RecyclerView recycler = scaffold().list();
        int contentWidth = recycler.getWidth()
                - recycler.getPaddingLeft() - recycler.getPaddingRight();
        assertTrue("Recycler has a measured content width in " + theme, contentWidth > 0);
        View first = rowAt(0);
        View other = rowAt(2);
        assertNotNull("First row is laid out in " + theme, first);
        assertNotNull("Comparison row is laid out in " + theme, other);
        assertEquals("Row fills the recycler content width in " + theme,
                contentWidth, first.getWidth());
        assertEquals("Rows share the recycler content width in " + theme,
                contentWidth, other.getWidth());

        View firstStrip = ((ViewGroup) first).getChildAt(0);
        View otherStrip = ((ViewGroup) other).getChildAt(0);
        int[] firstLocation = new int[2];
        int[] otherLocation = new int[2];
        firstStrip.getLocationInWindow(firstLocation);
        otherStrip.getLocationInWindow(otherLocation);
        assertEquals("Selection strip keeps a common leading edge in " + theme,
                firstLocation[0], otherLocation[0]);
        assertEquals("Selection strip keeps a fixed width in " + theme,
                firstStrip.getWidth(), otherStrip.getWidth());
        assertEquals("Selection strip is decorative",
                View.IMPORTANT_FOR_ACCESSIBILITY_NO,
                firstStrip.getImportantForAccessibility());

        boolean rtl = first.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        if (rtl) {
            assertEquals("Selection strip sits at the leading (right) edge in " + theme,
                    first.getWidth(), firstStrip.getRight());
        } else {
            assertEquals("Selection strip sits at the leading (left) edge in " + theme,
                    0, firstStrip.getLeft());
        }

        TextView firstLabel = rowTitle(first);
        TextView otherLabel = rowTitle(other);
        assertNotNull("First row label is laid out", firstLabel);
        assertNotNull("Comparison row label is laid out", otherLabel);
        assertEquals("Row labels share a leading offset in " + theme,
                offsetWithin(first, firstLabel), offsetWithin(other, otherLabel));
        assertEquals("Row label leading gutter in " + theme,
                dp(16), offsetWithin(first, firstLabel), 1.0f);
        assertEquals("Row label trailing gutter in " + theme,
                first.getWidth() - dp(16),
                offsetWithin(first, firstLabel) + firstLabel.getWidth(), 1.0f);
        assertLeadingAligned(firstLabel, rtl);
        assertLeadingAligned(otherLabel, rtl);
    }

    @Nullable
    private static TextView rowTitle(View row) {
        if (!(row instanceof ViewGroup)) return null;
        ViewGroup group = (ViewGroup) row;
        if (group.getChildCount() < 2) return null;
        View text = group.getChildAt(1);
        if (!(text instanceof ViewGroup)) return null;
        ViewGroup column = (ViewGroup) text;
        if (column.getChildCount() < 1) return null;
        View title = column.getChildAt(0);
        return title instanceof TextView ? (TextView) title : null;
    }

    private static int offsetWithin(View row, View child) {
        int[] rowLocation = new int[2];
        int[] childLocation = new int[2];
        row.getLocationInWindow(rowLocation);
        child.getLocationInWindow(childLocation);
        return childLocation[0] - rowLocation[0];
    }

    /** Labels align to the start edge (right in RTL, left in LTR). */
    private void assertLeadingAligned(TextView label, boolean rtl) {
        assertNotNull(label.getLayout());
        if (rtl) {
            assertEquals("Label text aligns to the leading (right) edge",
                    label.getWidth(), label.getLayout().getLineRight(0), 1.0f);
        } else {
            assertEquals("Label text aligns to the leading (left) edge",
                    0f, label.getLayout().getLineLeft(0), 1.0f);
        }
    }

    private void captureScreen(String name) throws Exception {
        awaitFrame();
        instrumentation.getUiAutomation().waitForIdle(250, 3000);
        Bitmap bitmap = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull("Rendered screen is available: " + name, bitmap);
        File dir = new File(context.getExternalFilesDir(null), "list_reference");
        assertTrue(dir.isDirectory() || dir.mkdirs());
        File output = new File(dir, name + ".png");
        try (FileOutputStream stream = new FileOutputStream(output)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally {
            bitmap.recycle();
        }
        assertTrue("Screenshot must be written: " + output, output.length() > 0);
    }

    // ------------------------------------------------------------------
    // Fixture

    private void openList(String theme) throws Exception {
        closeList();
        closeGallery();
        Configuration review = new Configuration();
        review.fontScale = REVIEW_FONT_SCALE;
        review.setLocale(new Locale("ar"));
        instrumentation.runOnMainSync(() -> {
            ComponentGalleryActivity.setReviewConfiguration(null);
            ListReferenceActivity.setReviewConfiguration(review);
            ThemeRegistry.setCurrentId(context, theme);
        });
        list = (ListReferenceActivity) instrumentation.startActivitySync(
                new Intent(context, ListReferenceActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        awaitFrame();
        instrumentation.waitForIdleSync();
        assertEquals("Review font scale is scoped to the list", REVIEW_FONT_SCALE,
                list.getResources().getConfiguration().fontScale, 0.01f);
        assertEquals("Review layout is RTL", View.LAYOUT_DIRECTION_RTL,
                list.getWindow().getDecorView().getLayoutDirection());
        assertEquals(theme, ThemeRegistry.getCurrentId(context));
        boolean dark = (list.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        assertEquals("Theme applies its day/night mode", !BuiltInThemes.LIGHT_ID.equals(theme), dark);
    }

    private void openGallery() throws Exception {
        closeList();
        closeGallery();
        instrumentation.runOnMainSync(() -> {
            ListReferenceActivity.setReviewConfiguration(null);
            ComponentGalleryActivity.setReviewConfiguration(null);
            ThemeRegistry.setCurrentId(context, BuiltInThemes.LIGHT_ID);
        });
        gallery = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        awaitFrame();
        instrumentation.waitForIdleSync();
    }

    private void click(View view) {
        instrumentation.runOnMainSync(view::performClick);
        instrumentation.waitForIdleSync();
    }

    private void clickRow(int position) throws Exception {
        instrumentation.runOnMainSync(() -> scaffold().list().scrollToPosition(position));
        awaitFrame();
        instrumentation.runOnMainSync(() -> {
            View row = rowAt(position);
            assertNotNull("Row " + position + " is laid out", row);
            assertTrue("Row click is handled", row.performClick());
        });
        instrumentation.waitForIdleSync();
        awaitFrame();
    }

    private ListPageScaffold scaffold() {
        assertNotNull("Reference list is open", list);
        ListPageScaffold scaffold = list.scaffold();
        assertNotNull("Reference list uses the shared scaffold", scaffold);
        return scaffold;
    }

    @Nullable
    private View rowAt(int position) {
        RecyclerView recycler = scaffold().list();
        RecyclerView.ViewHolder holder = recycler.findViewHolderForAdapterPosition(position);
        return holder == null ? null : holder.itemView;
    }

    private TextView detailText() {
        for (View view : descendants(list.getWindow().getDecorView())) {
            if (view instanceof TextView text && "Weekly report".contentEquals(text.getText())) {
                return text;
            }
        }
        throw new AssertionError("Detail title is not rendered");
    }

    @Nullable
    private View navigationButton() {
        CharSequence label = list.scaffold().toolbar().getNavigationContentDescription();
        String description = label == null ? "" : label.toString();
        for (View view : descendants(list.getWindow().getDecorView())) {
            if (view.isClickable() && TextUtils.equals(description, view.getContentDescription())) {
                return view;
            }
        }
        return null;
    }

    private void closeList() {
        if (list == null) return;
        final ListReferenceActivity current = list;
        instrumentation.runOnMainSync(() -> {
            if (!current.isFinishing()) current.finish();
        });
        instrumentation.waitForIdleSync();
        list = null;
    }

    private void closeGallery() {
        if (gallery == null) return;
        final ComponentGalleryActivity current = gallery;
        instrumentation.runOnMainSync(() -> {
            if (!current.isFinishing()) current.finish();
        });
        instrumentation.waitForIdleSync();
        gallery = null;
    }

    private void awaitFrame() throws Exception {
        final Activity current = list != null ? list : gallery;
        assertNotNull("A reference activity is open", current);
        CountDownLatch drawn = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> current.getWindow().getDecorView()
                .postOnAnimation(() -> current.getWindow().getDecorView()
                        .postOnAnimation(drawn::countDown)));
        assertTrue("Frame completed", drawn.await(5, TimeUnit.SECONDS));
        instrumentation.waitForIdleSync();
    }

    private int surface() {
        int surface = MaterialColors.getColor(list,
                com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
        if (surface == Color.TRANSPARENT) surface = ThemeRegistry.elevatedSurfaceColor(list);
        return surface;
    }

    private int dp(int value) {
        return Math.round(value * list.getResources().getDisplayMetrics().density);
    }

    private void assertReadable(int foreground, int background) {
        assertTrue("Text contrast >= 4.5:1",
                ColorUtils.calculateContrast(foreground, background) >= 4.5);
    }

    private TextView textView(String text) {
        for (View view : descendants(list.getWindow().getDecorView())) {
            if (view instanceof TextView label && text.contentEquals(label.getText())) return label;
        }
        return null;
    }

    private static List<View> descendants(View root) {
        List<View> views = new ArrayList<>();
        collect(root, views);
        return views;
    }

    private static void collect(View view, List<View> out) {
        out.add(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), out);
        }
    }
}
