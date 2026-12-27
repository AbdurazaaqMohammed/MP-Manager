package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.appcompat.widget.SearchView;
import androidx.appcompat.widget.Toolbar;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * Smali instructions dialog (Wave E): shared {@code BaseDialog} construction
 * inflated in the builder context and shown via
 * {@code DialogUtil.showHorizontal}, with the app font on the toolbar title,
 * the SearchView query text, the OK button and the instruction row
 * header/content. Driven through the real DexEditorActivity options-menu
 * {@code smali_instruction} dispatch; the search filter is exercised with
 * the query {@code "move"}, which matches many shipped
 * {@code smali_instructions.txt} sections (e.g. {@code move vA, vB}).
 */
@SdkSuppress(minSdkVersion = 29)
public class DexSmaliInstructionsDialogInstrumentedTest {

    private static final String TYPE = "Lcom/example/Foo;";
    // ClassTree strips the L...; decoration (initClassMap keys) and tree
    // clicks call openClass(node.getFullName()), so the editor only finds
    // the class by its internal name; the descriptor stays empty-loaded.
    private static final String OPEN_NAME = "com/example/Foo";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity main;
    private DexEditorActivity activity;
    private File dexFile;
    private File fontFile;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private Menu menu;
    private int min48Px;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        min48Px = (int) (48 * context.getResources().getDisplayMetrics().density + 0.5f);

        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Same non-root fixture posture as DexRenameDialogInstrumentedTest.
        prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false).commit();

        // Seed the bundled app font exactly like DexToolsDialogsInstrumentedTest:
        // copy fonts/mono.ttf out of the assets (into filesDir, which
        // MainActivity.onDestroy does not wipe like cacheDir), point
        // AppFont.PREF_KEY at it (after the snapshot above, so tearDown's
        // restore covers it) and invalidate the cached typeface.
        fontFile = File.createTempFile("dex-smali-instructions-font-", ".ttf",
                context.getFilesDir());
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
        assertTrue("App font preference saved", prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
        instrumentation.runOnMainSync(() -> AppFont.invalidate());

        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }

        dexFile = File.createTempFile("dex-smali-instructions-dialog-", ".dex", context.getCacheDir());
        FileDataStore store = new FileDataStore(dexFile);
        try {
            DexPool pool = new DexPool(Opcodes.getDefault());
            pool.internClass(new ImmutableClassDef(
                    TYPE,
                    AccessFlags.PUBLIC.getValue(),
                    "Ljava/lang/Object;",
                    null,
                    null,
                    null,
                    null,
                    List.of(fooMethod())));
            pool.writeTo(store);
        } finally {
            store.close();
        }

        main = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                DexEditorActivity.class.getName(), null, false);
        instrumentation.runOnMainSync(() -> main.startActivity(
                new Intent(main, DexEditorActivity.class)
                        .putExtra("path", dexFile.getPath())
                        .putStringArrayListExtra("SelectedDexFiles",
                                new ArrayList<>(List.of(dexFile.getPath())))));
        Activity opened = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
        instrumentation.removeMonitor(monitor);
        assertNotNull("DexEditorActivity launched", opened);
        activity = (DexEditorActivity) opened;

        long deadline = SystemClock.uptimeMillis() + 20_000;
        while ((activity.classTree == null
                || !activity.getLifecycle().getCurrentState()
                        .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
                && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(100);
        }
        assertNotNull("Class tree loaded", activity.classTree);
        assertTrue("Dex editor resumed", activity.getLifecycle().getCurrentState()
                .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        instrumentation.runOnMainSync(() -> {
            if (activity != null && !activity.isDestroyed()) activity.finish();
            if (main != null && !main.isDestroyed()) main.finish();
        });
        instrumentation.waitForIdleSync();
        if (prefsBefore != null) {
            // The snapshot predates the font seed, so restoring it also
            // restores AppFont.PREF_KEY; invalidate so no stale typeface
            // (pointing at the about-to-be-deleted copy) survives.
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
            });
            instrumentation.waitForIdleSync();
        }
        if (dexFile != null && dexFile.exists()) dexFile.delete();
        if (fontFile != null && fontFile.exists()) fontFile.delete();
    }

    @Test public void smaliInstructionsDialogChromeFontSearchAndDismiss() throws Exception {
        instrumentation.runOnMainSync(() -> activity.openClass(OPEN_NAME));

        // Editor-ready poll, copied from DexJumpDialogInstrumentedTest.
        AtomicReference<UnifiedEditorFragment> fragmentRef = new AtomicReference<>();
        AtomicReference<Integer> lineCountRef = new AtomicReference<>();
        AtomicReference<String> stateRef = new AtomicReference<>("not-polled");
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                try {
                    StringBuilder sb = new StringBuilder();
                    sb.append("tabs=").append(activity.tabs.size());
                    UnifiedEditorFragment current = null;
                    try {
                        current = activity.getCurrentFragment();
                    } catch (Throwable t) {
                        sb.append(" currentEx=").append(t.getClass().getSimpleName())
                                .append(":").append(t.getMessage());
                    }
                    UnifiedEditorFragment fragment = current;
                    String which = "current";
                    if (fragment == null && !activity.tabs.isEmpty()) {
                        try {
                            fragment = activity.getFragmentAtIndex(activity.tabs.size() - 1);
                            which = "lastIndex";
                        } catch (Throwable t) {
                            sb.append(" altEx=").append(t.getClass().getSimpleName())
                                    .append(":").append(t.getMessage());
                        }
                    }
                    sb.append(" which=").append(which);
                    if (fragment == null) {
                        sb.append(" fragment=null");
                    } else if (fragment.getEditor() == null) {
                        sb.append(" fragment editor=null");
                    } else {
                        sb.append(" lines=").append(fragment.getEditor().getLineCount())
                                .append(" textNull=").append(fragment.getEditor().getText() == null)
                                .append(" textLen=").append(fragment.getEditor().getText() == null
                                        ? -1 : fragment.getEditor().getText().length());
                        if (fragment.getEditor().getText() != null
                                && fragment.getEditor().getLineCount() >= 5) {
                            fragmentRef.set(fragment);
                            lineCountRef.set(fragment.getEditor().getLineCount());
                            ready.set(true);
                        }
                    }
                    stateRef.set(sb.toString());
                } catch (Throwable t) {
                    stateRef.set("exception " + t.getClass().getName() + ": " + t.getMessage());
                }
            });
            if (Boolean.TRUE.equals(ready.get())) break;
            Thread.sleep(200);
        }
        assertTrue("Editor fragment ready; last state: " + stateRef.get(),
                fragmentRef.get() != null);
        assertNotNull("Editor line count captured; last state: " + stateRef.get(),
                lineCountRef.get());

        // Drive the real menu path following CompareDexJumpInstrumentedTest:
        // a fresh PopupMenu menu is built by onCreateOptionsMenu and the
        // smali_instruction item is dispatched through onOptionsItemSelected.
        // DexEditorActivity's toolbar id is R.id._toolbar and the item lives
        // in the action_more submenu, so fall back to that submenu if the
        // top-level findItem does not surface it.
        instrumentation.runOnMainSync(() -> {
            View toolbar = activity.findViewById(R.id._toolbar);
            assertNotNull("Dex editor toolbar present", toolbar);
            menu = new PopupMenu(activity, toolbar).getMenu();
            assertTrue("Options menu created", activity.onCreateOptionsMenu(menu));
            MenuItem item = menu.findItem(R.id.smali_instruction);
            if (item == null) {
                MenuItem more = menu.findItem(R.id.action_more);
                assertNotNull("More menu item present", more);
                assertNotNull("More submenu present", more.getSubMenu());
                item = more.getSubMenu().findItem(R.id.smali_instruction);
            }
            assertNotNull("Smali instruction menu item present", item);
            assertTrue("Smali instruction handled",
                    activity.onOptionsItemSelected(item));
        });
        instrumentation.waitForIdleSync();

        // Custom poll: the title is the dialog Toolbar's title TextView,
        // not an alertTitle (the dialog has no builder title).
        String title = context.getString(R.string.smali_instructions);
        View dialog = pollDialog(title, 30_000);
        assertNotNull("Smali instructions dialog shown", dialog);

        AtomicReference<Typeface> fontRef = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            Typeface appFont = AppFont.typeface(activity);
            assertNotNull("Seeded app font loaded", appFont);
            fontRef.set(appFont);

            Toolbar toolbar = dialog.findViewById(R.id.toolbar);
            assertNotNull("Dialog toolbar present", toolbar);
            TextView titleView = null;
            for (int i = 0; i < toolbar.getChildCount(); i++) {
                View child = toolbar.getChildAt(i);
                if (child instanceof TextView textView
                        && title.equals(textView.getText().toString())) {
                    titleView = textView;
                }
            }
            assertNotNull("Toolbar title text present", titleView);
            assertAppFont(titleView, "toolbar title", appFont);

            RecyclerView recycler = dialog.findViewById(R.id.instructions_recycler);
            assertNotNull("Instructions recycler present", recycler);
            assertNotNull("Instructions adapter present", recycler.getAdapter());

            TextView ok = dialog.findViewById(android.R.id.button1);
            assertNotNull("OK button present", ok);
            assertEquals(context.getString(android.R.string.ok), ok.getText().toString());
            assertAppFont(ok, "OK button", appFont);
        });
        Typeface appFont = fontRef.get();
        assertNotNull("Seeded app font captured", appFont);

        // First visible holder: capture the initial (unfiltered) count and
        // the row header/content, then assert the app font on both. The
        // BOLD highlight spans are style-only and survive applyTo.
        AtomicInteger initialCount = new AtomicInteger(-1);
        AtomicReference<TextView> headerRef = new AtomicReference<>();
        AtomicReference<TextView> contentRef = new AtomicReference<>();
        long holderDeadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < holderDeadline) {
            instrumentation.runOnMainSync(() -> {
                RecyclerView recycler = dialog.findViewById(R.id.instructions_recycler);
                if (recycler == null || recycler.getAdapter() == null) return;
                if (initialCount.get() < 0) {
                    initialCount.set(recycler.getAdapter().getItemCount());
                }
                RecyclerView.ViewHolder holder = recycler.findViewHolderForAdapterPosition(0);
                if (holder == null) return;
                TextView header = holder.itemView.findViewById(R.id.header_text);
                TextView content = holder.itemView.findViewById(R.id.content_text);
                if (header != null && content != null) {
                    headerRef.set(header);
                    contentRef.set(content);
                }
            });
            if (headerRef.get() != null) break;
            Thread.sleep(200);
        }
        assertNotNull("First instruction holder shown", headerRef.get());
        assertNotNull("First instruction content shown", contentRef.get());
        assertTrue("Initial instruction count > 0: " + initialCount.get(),
                initialCount.get() > 0);
        int unfilteredCount = initialCount.get();
        instrumentation.runOnMainSync(() -> {
            assertAppFont(headerRef.get(), "row header", appFont);
            assertAppFont(contentRef.get(), "row content", appFont);
        });

        // OK button keeps the shared 48dp minimum target height.
        AtomicInteger okHeight = new AtomicInteger(0);
        long heightDeadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < heightDeadline) {
            instrumentation.runOnMainSync(() -> {
                View ok = dialog.findViewById(android.R.id.button1);
                if (ok != null) okHeight.set(ok.getHeight());
            });
            if (okHeight.get() >= min48Px) break;
            Thread.sleep(200);
        }
        assertTrue("OK button height >= 48dp: " + okHeight.get() + "px < " + min48Px,
                okHeight.get() >= min48Px);

        // Search filter: find the dialog SearchView by class, expand it and
        // query "move" (matches shipped smali_instructions.txt sections).
        List<SearchView> searchViews = findAll(dialog, SearchView.class);
        assertEquals("Exactly one dialog SearchView", 1, searchViews.size());
        SearchView searchView = searchViews.get(0);
        instrumentation.runOnMainSync(() -> {
            if (searchView.isIconified()) searchView.setIconified(false);
            searchView.setQuery("move", false);
            TextView queryText = searchView.findViewById(
                    androidx.appcompat.R.id.search_src_text);
            assertNotNull("Search query text present", queryText);
            assertAppFont(queryText, "search query text", appFont);
        });
        instrumentation.waitForIdleSync();

        AtomicInteger filteredCount = new AtomicInteger(-1);
        long filterDeadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < filterDeadline) {
            instrumentation.runOnMainSync(() -> {
                RecyclerView recycler = dialog.findViewById(R.id.instructions_recycler);
                if (recycler != null && recycler.getAdapter() != null) {
                    filteredCount.set(recycler.getAdapter().getItemCount());
                }
            });
            int count = filteredCount.get();
            if (count >= 0 && count < unfilteredCount) break;
            Thread.sleep(200);
        }
        assertTrue("Search filtered instructions (initial=" + unfilteredCount
                        + ", filtered=" + filteredCount.get() + ")",
                filteredCount.get() >= 0 && filteredCount.get() < unfilteredCount);

        // OK dismisses.
        clickButton(dialog, android.R.id.button1);
        assertNull("Smali instructions dialog dismissed", pollDialog(title, 0));
    }

    @Test public void tracePopupsDispatch() throws Exception {
        instrumentation.runOnMainSync(() -> activity.openClass(OPEN_NAME));
        UnifiedEditorFragment fragment = pollEditorReadyFragment(30_000);
        assertNotNull("Editor fragment ready for trace popups", fragment);

        // Leg 1 (methodName click, site 1): park the cursor on the .method
        // line, click the method-name view, and dispatch Trace to method,
        // which jumps back to the method start line.
        AtomicReference<Integer> methodLineRef = new AtomicReference<>(-1);
        AtomicReference<String> methodLineState = new AtomicReference<>("not-scanned");
        instrumentation.runOnMainSync(() -> {
            assertNotNull("Editor present for method-line scan", fragment.getEditor());
            assertNotNull("Editor text present for method-line scan", fragment.getEditor().getText());
            int found = -1;
            StringBuilder state = new StringBuilder();
            int lineCount = fragment.getEditor().getLineCount();
            state.append("lines=").append(lineCount);
            for (int i = 0; i < lineCount; i++) {
                String line = fragment.getEditor().getText().getLineString(i);
                if (line != null && line.trim().startsWith(".method")) {
                    found = i;
                    state.append(" methodLineText=").append(line.trim());
                    break;
                }
            }
            if (found >= 0) {
                fragment.getEditor().setSelection(found, 0);
            }
            methodLineRef.set(found);
            methodLineState.set(state.toString());
        });
        instrumentation.waitForIdleSync();
        int methodLine = methodLineRef.get() == null ? -1 : methodLineRef.get();
        assertTrue("Method line found; state: " + methodLineState.get(), methodLine >= 0);

        AtomicReference<View> methodNameRef = new AtomicReference<>();
        AtomicReference<String> methodNameState = new AtomicReference<>("not-located");
        instrumentation.runOnMainSync(() -> {
            View root = fragment.getView();
            View methodName = root != null ? root.findViewById(R.id.methodName) : null;
            methodNameRef.set(methodName);
            methodNameState.set("fragmentView=" + (root != null ? root.getClass().getSimpleName() : "null")
                    + " methodName=" + methodName);
        });
        assertNotNull("methodName view present in fragment layout; state: "
                + methodNameState.get(), methodNameRef.get());
        instrumentation.runOnMainSync(() -> methodNameRef.get().performClick());
        instrumentation.waitForIdleSync();
        String traceToMethod = context.getString(R.string.trace_to_method);
        View methodPopup = pollPopupWithText(20_000, traceToMethod, true);
        assertNotNull("Trace-to-method popup shown", methodPopup);
        clickPopupRowByText(methodPopup, traceToMethod, true);
        long cursorDeadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < cursorDeadline) {
            if (cursorLineOnMain(fragment) == methodLine) break;
            Thread.sleep(200);
        }
        assertEquals("Trace to method moves the cursor to the method line",
                methodLine, cursorLineOnMain(fragment));
        awaitPopupGone(10_000, traceToMethod, true);

        // Leg 2 (handleTraceStringClick, site 4): the private handler lives
        // on the fragment's inner TextActionCallback, so instantiate that
        // callback reflectively and invoke it with the editor as the view
        // (its production caller passes the clicked text-action view).
        int contentCountBefore = contentChildCountOnMain();
        instrumentation.runOnMainSync(() -> {
            try {
                Class<?> callbackClass = Class.forName(
                        "io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment$TextActionCallback");
                Constructor<?> constructor = callbackClass.getDeclaredConstructor(
                        UnifiedEditorFragment.class, String.class);
                constructor.setAccessible(true);
                Object callback = constructor.newInstance(fragment, OPEN_NAME);
                Method handle = callbackClass.getDeclaredMethod("handleTraceStringClick",
                        View.class, String.class, String.class);
                handle.setAccessible(true);
                handle.invoke(callback, fragment.getEditor(), "\"hello\"", OPEN_NAME);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
        String traceString = context.getString(R.string.trace_string_usages);
        View stringPopup = pollPopupWithText(20_000, traceString, false);
        assertNotNull("Trace-string popup shown", stringPopup);
        assertTrue("Temp anchor added to the activity content while popup is shown",
                contentChildCountOnMain() > contentCountBefore);
        clickPopupRowByText(stringPopup, traceString, false);
        awaitPopupGone(10_000, traceString, false);
        // Case 4 calls DexEditorActivity.searchStringInClasses("hello"):
        // the popup dismiss removes the temp anchor (content child count
        // returns to the pre-invoke count) and the activity switches to
        // its Search tab (explorer pager page 2).
        long anchorDeadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < anchorDeadline) {
            if (contentChildCountOnMain() == contentCountBefore) break;
            Thread.sleep(200);
        }
        assertEquals("Temp anchor removed from activity content on dismiss",
                contentCountBefore, contentChildCountOnMain());
        long pagerDeadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < pagerDeadline) {
            if (explorerCurrentItemOnMain() == 2) break;
            Thread.sleep(200);
        }
        assertEquals("Trace string usages switches to the search tab",
                2, explorerCurrentItemOnMain());
    }

    private static ImmutableMethod fooMethod() {
        return new ImmutableMethod(TYPE, "foo", Collections.emptyList(), "V",
                AccessFlags.PUBLIC.getValue() | AccessFlags.STATIC.getValue(),
                Collections.emptySet(), Collections.emptySet(),
                new ImmutableMethodImplementation(1,
                        List.of(new ImmutableInstruction10x(Opcode.RETURN_VOID)), null, null));
    }

    private View pollDialog(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != activity) continue;
                if (root.findViewById(R.id.instructions_recycler) != null
                        && findText(root, title) != null) {
                    return root;
                }
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private void clickButton(View dialog, int buttonId) {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            assertNotNull("Dialog button present: " + buttonId, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    // Editor-ready poll adapted from the inline poll in
    // smaliInstructionsDialogChromeFontSearchAndDismiss above.
    private UnifiedEditorFragment pollEditorReadyFragment(long timeoutMs) throws InterruptedException {
        AtomicReference<UnifiedEditorFragment> fragmentRef = new AtomicReference<>();
        AtomicReference<String> stateRef = new AtomicReference<>("not-polled");
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                try {
                    StringBuilder sb = new StringBuilder();
                    sb.append("tabs=").append(activity.tabs.size());
                    UnifiedEditorFragment fragment = null;
                    try {
                        fragment = activity.getCurrentFragment();
                    } catch (Throwable t) {
                        sb.append(" currentEx=").append(t.getClass().getSimpleName())
                                .append(":").append(t.getMessage());
                    }
                    if (fragment == null && !activity.tabs.isEmpty()) {
                        try {
                            fragment = activity.getFragmentAtIndex(activity.tabs.size() - 1);
                            sb.append(" which=lastIndex");
                        } catch (Throwable t) {
                            sb.append(" altEx=").append(t.getClass().getSimpleName())
                                    .append(":").append(t.getMessage());
                        }
                    }
                    if (fragment == null) {
                        sb.append(" fragment=null");
                    } else if (fragment.getEditor() == null) {
                        sb.append(" fragment editor=null");
                    } else {
                        sb.append(" lines=").append(fragment.getEditor().getLineCount())
                                .append(" textNull=").append(fragment.getEditor().getText() == null);
                        if (fragment.getEditor().getText() != null
                                && fragment.getEditor().getLineCount() >= 5) {
                            fragmentRef.set(fragment);
                            ready.set(true);
                        }
                    }
                    stateRef.set(sb.toString());
                } catch (Throwable t) {
                    stateRef.set("exception " + t.getClass().getName() + ": " + t.getMessage());
                }
            });
            if (Boolean.TRUE.equals(ready.get())) return fragmentRef.get();
            Thread.sleep(200);
        }
        assertNotNull("Editor fragment ready; last state: " + stateRef.get(), fragmentRef.get());
        return fragmentRef.get();
    }

    private int cursorLineOnMain(UnifiedEditorFragment fragment) {
        AtomicReference<Integer> line = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> {
            if (fragment.getEditor() != null && fragment.getEditor().getCursor() != null) {
                line.set(fragment.getEditor().getCursor().getLeftLine());
            }
        });
        return line.get();
    }

    private int contentChildCountOnMain() {
        AtomicReference<Integer> count = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> {
            ViewGroup content = activity.findViewById(android.R.id.content);
            assertNotNull("Activity content root present", content);
            count.set(content.getChildCount());
        });
        return count.get();
    }

    private int explorerCurrentItemOnMain() {
        AtomicReference<Integer> current = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> {
            ViewPager2 pager = activity.findViewById(R.id.explorer_view_pager);
            assertNotNull("Explorer pager present", pager);
            current.set(pager.getCurrentItem());
        });
        return current.get();
    }

    // Popup polls copied/adapted from EditorStatusStripInstrumentedTest.
    private View pollPopupWithText(long timeoutMs, String text, boolean prefix)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (activity != null && activity.getWindow() != null
                            && root == activity.getWindow().peekDecorView()) continue;
                    if (findListViewWithText(root, text, prefix) != null
                            || findTextMatching(root, text, prefix) != null) {
                        found.set(root);
                        return;
                    }
                }
            });
            if (found.get() != null) return found.get();
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private void awaitPopupGone(long timeoutMs, String text, boolean prefix)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (pollPopupWithText(0, text, prefix) == null) return;
            Thread.sleep(200);
        }
        assertTrue("Popup did not dismiss: " + text, false);
    }

    private static boolean titleMatches(CharSequence title, String text, boolean prefix) {
        return title != null && (prefix
                ? title.toString().startsWith(text)
                : text.contentEquals(title));
    }

    private static ListView findListViewWithText(View root, String text, boolean prefix) {
        if (root instanceof ListView list && listContainsText(list, text, prefix)) return list;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                ListView found = findListViewWithText(group.getChildAt(i), text, prefix);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean listContainsText(ListView list, String text, boolean prefix) {
        if (findTextMatching(list, text, prefix) != null) return true;
        if (list.getAdapter() == null) return false;
        for (int i = 0; i < list.getAdapter().getCount(); i++) {
            Object item = list.getAdapter().getItem(i);
            if (item instanceof MenuItem menuItem
                    && titleMatches(menuItem.getTitle(), text, prefix)) {
                return true;
            }
        }
        return false;
    }

    private static int positionForText(ListView list, String text, boolean prefix) {
        for (int i = 0; i < list.getChildCount(); i++) {
            if (findTextMatching(list.getChildAt(i), text, prefix) != null) {
                return list.getFirstVisiblePosition() + i;
            }
        }
        if (list.getAdapter() != null) {
            for (int i = 0; i < list.getAdapter().getCount(); i++) {
                Object item = list.getAdapter().getItem(i);
                if (item instanceof MenuItem menuItem
                        && titleMatches(menuItem.getTitle(), text, prefix)) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static View rowForText(ListView list, String text, boolean prefix) {
        int position = positionForText(list, text, prefix);
        if (position < 0) return null;
        int childIndex = position - list.getFirstVisiblePosition();
        if (childIndex >= 0 && childIndex < list.getChildCount()) {
            View row = list.getChildAt(childIndex);
            if (row != null && row.isShown()) return row;
        }
        return list.getAdapter() != null
                ? list.getAdapter().getView(position, null, list) : null;
    }

    private void clickPopupRowByText(View popupRoot, String text, boolean prefix) {
        AtomicReference<Boolean> clicked = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            ListView list = findListViewWithText(popupRoot, text, prefix);
            assertNotNull("Popup list present for row: " + text, list);
            assertNotNull("Popup adapter present for row: " + text, list.getAdapter());
            int position = positionForText(list, text, prefix);
            assertTrue("Popup row present: " + text, position >= 0);
            View row = rowForText(list, text, prefix);
            assertNotNull("Popup row view present: " + text, row);
            clicked.set(list.performItemClick(row, position,
                    list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
        assertTrue("Popup row click handled: " + text, Boolean.TRUE.equals(clicked.get()));
    }

    private static TextView findTextMatching(View view, String text, boolean prefix) {
        if (view instanceof TextView textView
                && titleMatches(textView.getText(), text, prefix)) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextMatching(group.getChildAt(i), text, prefix);
                if (found != null) return found;
            }
        }
        return null;
    }

    /**
     * Same comparison as the other app-font dialog tests: {@code applyTo}
     * wraps the loaded font via {@code Typeface.create(font, style)}, and
     * the platform caches created typefaces, so equality holds per style.
     */
    private static void assertAppFont(TextView view, String role, Typeface font) {
        assertNotNull(role + " present", view);
        Typeface actual = view.getTypeface();
        assertNotNull(role + " typeface", actual);
        int style = actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView textView && text.equals(textView.getText().toString())) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T extends View> List<T> findAll(View view, Class<T> type) {
        List<T> out = new ArrayList<>();
        collect(view, type, out);
        return out;
    }

    private static <T extends View> void collect(View view, Class<T> type, List<T> out) {
        if (type.isInstance(view)) out.add(type.cast(view));
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), type, out);
            }
        }
    }

    private static Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof Activity activity ? activity : null;
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean) edit.putBoolean(entry.getKey(), (Boolean) value);
            else if (value instanceof Integer) edit.putInt(entry.getKey(), (Integer) value);
            else if (value instanceof Long) edit.putLong(entry.getKey(), (Long) value);
            else if (value instanceof Float) edit.putFloat(entry.getKey(), (Float) value);
            else if (value instanceof String) edit.putString(entry.getKey(), (String) value);
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked")
                Set<String> strings = (Set<String>) value;
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        edit.commit();
    }
}
