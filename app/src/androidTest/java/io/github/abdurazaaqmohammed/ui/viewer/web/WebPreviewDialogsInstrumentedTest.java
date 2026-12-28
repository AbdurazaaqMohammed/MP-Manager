package io.github.abdurazaaqmohammed.ui.viewer.web;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.InputType;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.accessibility.AccessibilityEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.function.ThrowingRunnable;
import org.junit.runners.model.MultipleFailureException;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Stream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.data.prefs.SearchHistoryHelper;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;
import io.github.abdurazaaqmohammed.ui.system.StorageManagerActivity;
import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.FileTypeResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.WebPreviewActionHandler;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.WebPreviewEligibilityChecker;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.WebPreviewOpeningDialog;
import io.github.abdurazaaqmohammed.feature.webpreview.library.WebPreviewLibrary;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.LiveCodeEditor;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.ProjectFileExplorer;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.WorkspaceStateManager;
import io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry;
import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;
import io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint;
import io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.feature.webpreview.ui.WebPreviewUiHelper;
import io.github.abdurazaaqmohammed.ui.system.StorageManagerActivity;

/** Behavioral coverage for shared Web Preview dialogs, using the ErrorUtil dialog harness. */
@SdkSuppress(minSdkVersion = 29)
public class WebPreviewDialogsInstrumentedTest {
    private static final List<String> ENTRIES = Arrays.asList(
            "index.html", "pages/about.html", "nested/start.htm");
    private static final int[] BUTTON_IDS = {
            android.R.id.button1, android.R.id.button2, android.R.id.button3};

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Map<String, Integer> defaultStyles = new HashMap<>();
    // API 31 toast windows can be absent from WindowInspector; retain accessibility feedback.
    private final ConcurrentLinkedQueue<String> toastTexts = new ConcurrentLinkedQueue<>();
    private Context context;
    private BaseActivity host;
    private SharedPreferences prefs, packPrefs, hintPrefs;
    private Map<String, ?> defaultsBefore, packsBefore, hintsBefore;
    private File fixtureDirectory, fontFile, libraryFile;
    private byte[] libraryBefore;
    private boolean libraryBackedUp, customFont;
    private String theme;
    private Typeface selectedFont;
    private WebProject alpha, beta, unpreviewed;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());
        fixtureDirectory = new File(context.getFilesDir(), "webpreview-dialogs-" + UUID.randomUUID());
        assertTrue("Fixture directory created", fixtureDirectory.mkdirs());
        fontFile = new File(fixtureDirectory, "bundled-app-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath());
        }
        // The helper creates fresh library instances; seed its real store rather than a cached object.
        libraryFile = new File(context.getFilesDir(), "web_preview_library.json");
        libraryBefore = libraryFile.exists() ? Files.readAllBytes(libraryFile.toPath()) : null;
        libraryBackedUp = true;
        Files.write(libraryFile.toPath(), "[]".getBytes(StandardCharsets.UTF_8));
        instrumentation.runOnMainSync(() -> {
            ThemePacks.deactivate(context);
            ThemeRegistry.reload(context);
        });
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) toastTexts.add(text.toString());
                }
            }
        });
    }

    @After public void tearDown() throws Exception {
        List<Throwable> failures = new ArrayList<>();
        for (ThrowingRunnable cleanup : new ThrowingRunnable[]{
                () -> {
                    instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
                    toastTexts.clear();
                },
                this::finishHost,
                () -> restorePreferences(prefs, defaultsBefore),
                () -> restorePreferences(packPrefs, packsBefore),
                () -> restorePreferences(hintPrefs, hintsBefore),
                () -> {
                    if (defaultsBefore == null) return;
                    instrumentation.runOnMainSync(() -> {
                        ThemePacks.invalidateCachedSnapshot();
                        AppFont.invalidate();
                        ThemeRegistry.reload(context);
                    });
                },
                () -> {
                    if (!libraryBackedUp) return;
                    if (libraryBefore == null) {
                        Files.deleteIfExists(libraryFile.toPath());
                        assertFalse("Originally absent library removed", libraryFile.exists());
                    } else {
                        Files.write(libraryFile.toPath(), libraryBefore);
                        assertArrayEquals("Original library bytes restored", libraryBefore,
                                Files.readAllBytes(libraryFile.toPath()));
                    }
                },
                () -> deleteTree(fixtureDirectory)
        }) {
            try { cleanup.run(); }
            catch (Throwable failure) { failures.add(failure); }
        }
        MultipleFailureException.assertEmpty(failures);
    }

    @Test public void helperDialogsPreserveBehaviorAcrossThemesAndFonts() throws Exception {
        for (String id : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID}) {
            for (boolean useFont : new boolean[]{false, true}) {
                configureAppearance(id, useFont);
                seedLibrary();
                host = (StorageManagerActivity) instrumentation.startActivitySync(new Intent(context,
                        StorageManagerActivity.class).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                await("Host did not become foreground", () -> !host.isDestroyed() && host.hasWindowFocus());
                checkEntryChooser();
                checkProjectLists();
                checkArchiveSubProjectChooser();
                checkRename();
                checkStructure();
                checkExternalCancellation();
                finishHost();
            }
        }
    }

    @Test public void explorerDialogsPreserveBehaviorAcrossThemesAndFonts() throws Exception {
        File projectRoot = new File(fixtureDirectory, "explorer-project");
        assertTrue("Writable explorer fixture created", projectRoot.mkdirs() && projectRoot.canWrite());
        Files.write(new File(projectRoot, "index.html").toPath(),
                "<!doctype html><title>Explorer fixture</title>".getBytes(StandardCharsets.UTF_8));
        File asset = new File(projectRoot, "fixture.png");
        Bitmap image = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
        try (OutputStream output = Files.newOutputStream(asset.toPath())) {
            assertTrue("PNG fixture written", image.compress(Bitmap.CompressFormat.PNG, 100, output));
        } finally {
            image.recycle();
        }
        WebProject project = new WebProject("explorer-fixture", "Explorer fixture",
                WebProjectType.FOLDER, projectRoot.getAbsolutePath());
        for (String id : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID}) {
            for (boolean useFont : new boolean[]{false, true}) {
                configureAppearance(id, useFont);
                host = (StorageManagerActivity) instrumentation.startActivitySync(new Intent(context,
                        StorageManagerActivity.class).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                await("Host did not become foreground", () -> !host.isDestroyed() && host.hasWindowFocus());
                WorkspaceStateManager state = new WorkspaceStateManager();
                List<String> created = new ArrayList<>();
                AtomicReference<View> rootReference = new AtomicReference<>();
                AtomicReference<ProjectFileExplorer> explorerReference = new AtomicReference<>();
                instrumentation.runOnMainSync(() -> {
                    state.resetForProject(project, projectRoot);
                    assertFalse("Folder fixture is writable", state.isReadOnlyProject());
                    View root = attachExplorerRoot();
                    ProjectFileExplorer explorer = new ProjectFileExplorer(host, root, state);
                    explorer.setListener(new ProjectFileExplorer.ExplorerListener() {
                        @Override public void onCodeFileSelected(String relativePath) { }
                        @Override public void onCreateFileRequested(String relativePath) { created.add(relativePath); }
                        @Override public void onCloseExplorerRequested() { }
                    });
                    rootReference.set(root);
                    explorerReference.set(explorer);
                    explorer.refreshTreeAsync();
                });
                View root = rootReference.get();
                ProjectFileExplorer explorer = explorerReference.get();
                RecyclerView tree = root.findViewById(R.id.lr_explorer_recycler);
                await("Explorer did not render the scanned image", () -> {
                    View row = explorerRow(tree, asset.getName());
                    return explorer.getProjectFilesSnapshot().containsAll(List.of("index.html", asset.getName()))
                            && root.isAttachedToWindow() && !tree.isComputingLayout()
                            && row != null && row.isShown() && row.isLaidOut();
                });
                instrumentation.runOnMainSync(() -> {
                    for (int i = 0; i < tree.getChildCount(); i++) {
                        View rowRoot = tree.getChildAt(i).findViewById(R.id.node_root);
                        if (rowRoot != null) {
                            assertTrue("Explorer rows keep a 48dp target",
                                    rowRoot.getHeight() >= dp(48));
                        }
                    }
                    View assetRow = explorerRow(tree, asset.getName());
                    assertNotNull("Image row present for badge checks", assetRow);
                    TextView badge = assetRow.findViewById(R.id.node_type_badge);
                    assertEquals("File badge visible", View.VISIBLE, badge.getVisibility());
                    assertEquals("Image badge label", "IMG", badge.getText().toString());
                    assertTrue("Badge keeps its 34dp minimum width", badge.getWidth() >= dp(34));
                    assertTrue("Badge keeps its 22dp minimum height", badge.getHeight() >= dp(22));
                    assertNotNull("Badge laid out", badge.getLayout());
                    assertEquals("Badge text not ellipsized", 0,
                            badge.getLayout().getEllipsisCount(0));
                });
                checkExplorerAssetDialog(tree, asset);
                checkExplorerNewFileDialogs(root, state, projectRoot, created);
                finishHost();
            }
        }
    }

    @Test public void explorerSearchChromeRealLayoutAcrossFontStates() throws Exception {
        File projectRoot = new File(fixtureDirectory, "explorer-search-project");
        assertTrue("Writable explorer search fixture created",
                projectRoot.mkdirs() && projectRoot.canWrite());
        Files.write(new File(projectRoot, "index.html").toPath(),
                "<!doctype html><title>Explorer search fixture</title>"
                        .getBytes(StandardCharsets.UTF_8));
        Files.write(new File(projectRoot, "about.html").toPath(),
                "<!doctype html><title>About fixture</title>".getBytes(StandardCharsets.UTF_8));
        WebProject project = new WebProject("explorer-search-fixture", "Explorer search fixture",
                WebProjectType.FOLDER, projectRoot.getAbsolutePath());
        for (boolean useFont : new boolean[]{false, true}) {
            configureAppearance(BuiltInThemes.LIGHT_ID, useFont);
            host = (StorageManagerActivity) instrumentation.startActivitySync(new Intent(context,
                    StorageManagerActivity.class).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            await("Host did not become foreground", () -> !host.isDestroyed() && host.hasWindowFocus());
            // Seed history on the first font pass only; popup selection is exercised there.
            if (!useFont) {
                SearchHistoryHelper.push(context, SearchHistoryHelper.KEY_LIVE_EXPLORER_SEARCH, "beta");
            }
            WorkspaceStateManager state = new WorkspaceStateManager();
            AtomicReference<View> rootReference = new AtomicReference<>();
            AtomicReference<ProjectFileExplorer> explorerReference = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                state.resetForProject(project, projectRoot);
                View root = LayoutInflater.from(host).inflate(
                        R.layout.activity_web_live_reload, null, false);
                host.setContentView(root);
                root.findViewById(R.id.lr_explorer_card).setVisibility(View.VISIBLE);
                ProjectFileExplorer explorer = new ProjectFileExplorer(host, root, state);
                explorer.setListener(new ProjectFileExplorer.ExplorerListener() {
                    @Override public void onCodeFileSelected(String relativePath) { }
                    @Override public void onCreateFileRequested(String relativePath) { }
                    @Override public void onCloseExplorerRequested() { }
                });
                rootReference.set(root);
                explorerReference.set(explorer);
                explorer.refreshTreeAsync();
            });
            View root = rootReference.get();
            ProjectFileExplorer explorer = explorerReference.get();
            RecyclerView tree = root.findViewById(R.id.lr_explorer_recycler);
            await("Explorer search tree did not render both files", () ->
                    explorer.getProjectFilesSnapshot().containsAll(List.of("index.html", "about.html"))
                            && root.isAttachedToWindow() && tree.isLaidOut() && !tree.isComputingLayout()
                            && tree.getAdapter() != null && tree.getAdapter().getItemCount() >= 3);
            AtomicInteger baselineReference = new AtomicInteger();
            instrumentation.runOnMainSync(() ->
                    baselineReference.set(tree.getAdapter().getItemCount()));
            int baseline = baselineReference.get();
            instrumentation.runOnMainSync(() -> {
                int[] headerIds = {R.id.lr_explorer_back_btn, R.id.lr_explorer_search_btn,
                        R.id.lr_explorer_add_btn, R.id.lr_explorer_expand_btn};
                View header = null;
                for (int id : headerIds) {
                    View button = root.findViewById(id);
                    assertNotNull("Explorer header button present: " + id, button);
                    assertTrue("Explorer header button at least 48dp wide: " + id,
                            button.getWidth() >= dp(48));
                    assertTrue("Explorer header button at least 48dp high: " + id,
                            button.getHeight() >= dp(48));
                    header = (View) button.getParent();
                }
                assertNotNull("Explorer header row present", header);
                assertTrue("Explorer header row at least 48dp high", header.getHeight() >= dp(48));
                assertEquals("Explorer search bar starts gone", View.GONE,
                        root.findViewById(R.id.lr_explorer_search_bar).getVisibility());
                EditText input = root.findViewById(R.id.lr_explorer_search_input);
                assertNotNull("Explorer search input present", input);
                assertTrue("Explorer search input is inside a TextInputLayout",
                        fieldLayoutOf(input) != null);
                TextInputLayout layout = fieldLayoutOf(input);
                assertEquals("Explorer search field is outlined",
                        TextInputLayout.BOX_BACKGROUND_OUTLINE, layout.getBoxBackgroundMode());
                assertTrue("Explorer search input is single line", input.isSingleLine());
                assertTrue("Explorer search input uses the search IME action",
                        (input.getImeOptions() & EditorInfo.IME_ACTION_SEARCH) != 0);
                assertFont(input, "explorer/search-input");
            });
            instrumentation.runOnMainSync(() ->
                    assertTrue("Explorer search toggle handled",
                            root.findViewById(R.id.lr_explorer_search_btn).performClick()));
            await("Explorer search field did not lay out", () -> {
                View bar = root.findViewById(R.id.lr_explorer_search_bar);
                EditText input = root.findViewById(R.id.lr_explorer_search_input);
                View layout = fieldLayoutOf(input);
                return bar.getVisibility() == View.VISIBLE && layout.isLaidOut()
                        && layout.getHeight() > 0 && !layout.isLayoutRequested();
            });
            instrumentation.runOnMainSync(() -> {
                EditText input = root.findViewById(R.id.lr_explorer_search_input);
                TextInputLayout layout = fieldLayoutOf(input);
                assertTrue("Explorer search field at least 48dp high", layout.getHeight() >= dp(48));
                assertEquals("Explorer search field has a history end icon",
                        TextInputLayout.END_ICON_CUSTOM, layout.getEndIconMode());
                assertNotNull("Explorer history end icon drawable present",
                        layout.getEndIconDrawable());
                View close = root.findViewById(R.id.lr_explorer_search_close);
                assertNotNull("Explorer search close button present", close);
                assertTrue("Explorer search close at least 48dp wide", close.getWidth() >= dp(48));
                assertTrue("Explorer search close at least 48dp high", close.getHeight() >= dp(48));
                assertEquals("Open search toggle describes closing",
                        context.getString(R.string.wp_lc_close_search),
                        String.valueOf(root.findViewById(R.id.lr_explorer_search_btn)
                                .getContentDescription()));
            });
            if (!useFont) {
                clickHistoryEndIcon(root, R.id.lr_explorer_search_input);
                View historyPopup = pollHistoryPopup("beta");
                clickHistoryEntry(historyPopup, "beta");
                instrumentation.runOnMainSync(() -> {
                    EditText input = root.findViewById(R.id.lr_explorer_search_input);
                    assertEquals("History selection fills the explorer search", "beta",
                            input.getText().toString());
                });
                await("Explorer history query did not filter the tree", () ->
                        tree.getAdapter() != null && tree.getAdapter().getItemCount() < baseline);
            }
            instrumentation.runOnMainSync(() -> {
                EditText input = root.findViewById(R.id.lr_explorer_search_input);
                input.setText("about");
            });
            await("Explorer search did not filter the tree", () ->
                    tree.getAdapter() != null && tree.getAdapter().getItemCount() < baseline
                            && explorer.getProjectFilesSnapshot()
                                    .containsAll(List.of("index.html", "about.html")));
            instrumentation.runOnMainSync(() ->
                    assertTrue("Explorer search toggle handled",
                            root.findViewById(R.id.lr_explorer_search_btn).performClick()));
            instrumentation.runOnMainSync(() -> {
                EditText input = root.findViewById(R.id.lr_explorer_search_input);
                assertEquals("Closing via toggle hides the search bar", View.GONE,
                        root.findViewById(R.id.lr_explorer_search_bar).getVisibility());
                assertEquals("Closing via toggle clears the query", "", input.getText().toString());
                assertEquals("Closed search toggle describes the hint",
                        context.getString(R.string.wp_lc_search_files_hint),
                        String.valueOf(root.findViewById(R.id.lr_explorer_search_btn)
                                .getContentDescription()));
                assertEquals("Cleared query restores the tree", baseline,
                        tree.getAdapter().getItemCount());
            });
            await("Explorer search history did not record the closed query", () ->
                    historyContains(SearchHistoryHelper.KEY_LIVE_EXPLORER_SEARCH, "about"));
            instrumentation.runOnMainSync(() ->
                    assertTrue("Explorer search toggle handled",
                            root.findViewById(R.id.lr_explorer_search_btn).performClick()));
            instrumentation.runOnMainSync(() -> {
                assertEquals("Reopened search bar visible", View.VISIBLE,
                        root.findViewById(R.id.lr_explorer_search_bar).getVisibility());
                assertTrue("Explorer search close handled",
                        root.findViewById(R.id.lr_explorer_search_close).performClick());
            });
            instrumentation.runOnMainSync(() -> {
                EditText input = root.findViewById(R.id.lr_explorer_search_input);
                assertEquals("Close button hides the search bar", View.GONE,
                        root.findViewById(R.id.lr_explorer_search_bar).getVisibility());
                assertEquals("Close button clears the query", "", input.getText().toString());
                assertEquals("Closed search toggle describes the hint",
                        context.getString(R.string.wp_lc_search_files_hint),
                        String.valueOf(root.findViewById(R.id.lr_explorer_search_btn)
                                .getContentDescription()));
            });
            finishHost();
        }
    }

    @Test public void editorSearchChromeRealLayoutAcrossFontStates() throws Exception {
        File projectRoot = new File(fixtureDirectory, "editor-search-project");
        assertTrue("Writable editor search fixture created",
                projectRoot.mkdirs() && projectRoot.canWrite());
        Files.write(new File(projectRoot, "index.html").toPath(),
                "<!doctype html><title>Editor search fixture</title>"
                        .getBytes(StandardCharsets.UTF_8));
        WebProject project = new WebProject("editor-search-fixture", "Editor search fixture",
                WebProjectType.FOLDER, projectRoot.getAbsolutePath());
        for (boolean useFont : new boolean[]{false, true}) {
            configureAppearance(BuiltInThemes.LIGHT_ID, useFont);
            host = (StorageManagerActivity) instrumentation.startActivitySync(new Intent(context,
                    StorageManagerActivity.class).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            await("Host did not become foreground", () -> !host.isDestroyed() && host.hasWindowFocus());
            // Seed history on the first font pass only; popup selection is exercised there.
            if (!useFont) {
                SearchHistoryHelper.push(context, SearchHistoryHelper.KEY_LIVE_EDITOR_SEARCH, "world");
            }
            WorkspaceStateManager state = new WorkspaceStateManager();
            AtomicReference<View> rootReference = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                state.resetForProject(project, projectRoot);
                assertFalse("Folder fixture is writable", state.isReadOnlyProject());
                View root = LayoutInflater.from(host).inflate(
                        R.layout.activity_web_live_reload, null, false);
                host.setContentView(root);
                root.findViewById(R.id.lr_editor_card).setVisibility(View.VISIBLE);
                rootReference.set(root);
            });
            View root = rootReference.get();
            await("Editor header did not lay out", () -> {
                View searchBtn = root.findViewById(R.id.lr_editor_search_btn);
                return root.isAttachedToWindow() && searchBtn != null
                        && searchBtn.isLaidOut() && searchBtn.getHeight() > 0
                        && !searchBtn.isLayoutRequested();
            });
            instrumentation.runOnMainSync(() ->
                    root.findViewById(R.id.lr_editor_fs_back).setVisibility(View.VISIBLE));
            await("Editor fullscreen-back did not lay out", () -> {
                View fsBack = root.findViewById(R.id.lr_editor_fs_back);
                return fsBack != null && fsBack.getVisibility() == View.VISIBLE
                        && fsBack.isLaidOut() && fsBack.getHeight() > 0
                        && !fsBack.isLayoutRequested();
            });
            // Size/structure first, before LiveCodeEditor construction, so they stand alone.
            instrumentation.runOnMainSync(() -> {
                int[] headerButtonIds = {R.id.lr_editor_search_btn, R.id.lr_editor_save_btn,
                        R.id.lr_editor_expand_btn, R.id.lr_editor_explorer_btn,
                        R.id.lr_editor_more_btn, R.id.lr_editor_fs_back};
                View header = null;
                for (int id : headerButtonIds) {
                    View button = root.findViewById(id);
                    assertNotNull("Editor header button present: " + id, button);
                    assertTrue("Editor header button at least 48dp wide: " + id,
                            button.getWidth() >= dp(48));
                    assertTrue("Editor header button at least 48dp high: " + id,
                            button.getHeight() >= dp(48));
                    header = (View) button.getParent();
                }
                assertNotNull("Editor header row present", header);
                assertTrue("Editor header row at least 48dp high", header.getHeight() >= dp(48));
                assertEquals("Editor search bar starts gone", View.GONE,
                        root.findViewById(R.id.lr_editor_search_bar).getVisibility());
                EditText input = root.findViewById(R.id.lr_editor_search_input);
                assertNotNull("Editor search input present", input);
                assertTrue("Editor search input is inside a TextInputLayout",
                        fieldLayoutOf(input) != null);
                TextInputLayout layout = fieldLayoutOf(input);
                assertEquals("Editor search field is outlined",
                        TextInputLayout.BOX_BACKGROUND_OUTLINE, layout.getBoxBackgroundMode());
                assertTrue("Editor search input is single line", input.isSingleLine());
                assertTrue("Editor search input uses the search IME action",
                        (input.getImeOptions() & EditorInfo.IME_ACTION_SEARCH) != 0);
            });
            AtomicReference<LiveCodeEditor> liveCodeEditorReference = new AtomicReference<>();
            instrumentation.runOnMainSync(() ->
                    liveCodeEditorReference.set(new LiveCodeEditor(root, state)));
            LiveCodeEditor liveCodeEditor = liveCodeEditorReference.get();
            // AppFont.applyTo runs in the LiveCodeEditor constructor, so the font
            // assertion can only run after construction (pass 2 would fail before it).
            instrumentation.runOnMainSync(() -> {
                EditText input = root.findViewById(R.id.lr_editor_search_input);
                assertNotNull("Editor search input present after construction", input);
                assertFont(input, "editor/search-input");
            });
            instrumentation.runOnMainSync(() ->
                    assertTrue("Editor search toggle handled",
                            root.findViewById(R.id.lr_editor_search_btn).performClick()));
            await("Editor search field did not lay out", () -> {
                View bar = root.findViewById(R.id.lr_editor_search_bar);
                EditText input = root.findViewById(R.id.lr_editor_search_input);
                View layout = fieldLayoutOf(input);
                return bar.getVisibility() == View.VISIBLE && layout.isLaidOut()
                        && layout.getHeight() > 0 && !layout.isLayoutRequested();
            });
            instrumentation.runOnMainSync(() -> {
                EditText input = root.findViewById(R.id.lr_editor_search_input);
                TextInputLayout layout = fieldLayoutOf(input);
                assertTrue("Editor search field at least 48dp high", layout.getHeight() >= dp(48));
                assertEquals("Editor search field has a history end icon",
                        TextInputLayout.END_ICON_CUSTOM, layout.getEndIconMode());
                assertNotNull("Editor history end icon drawable present",
                        layout.getEndIconDrawable());
                int[] searchButtonIds = {R.id.lr_editor_search_prev, R.id.lr_editor_search_next,
                        R.id.lr_editor_search_close};
                for (int id : searchButtonIds) {
                    View button = root.findViewById(id);
                    assertNotNull("Editor search button present: " + id, button);
                    assertTrue("Editor search button at least 48dp wide: " + id,
                            button.getWidth() >= dp(48));
                    assertTrue("Editor search button at least 48dp high: " + id,
                            button.getHeight() >= dp(48));
                }
                assertEquals("Open search toggle describes closing",
                        context.getString(R.string.wp_lc_close_search),
                        String.valueOf(root.findViewById(R.id.lr_editor_search_btn)
                                .getContentDescription()));
            });
            if (!useFont) {
                clickHistoryEndIcon(root, R.id.lr_editor_search_input);
                View historyPopup = pollHistoryPopup("world");
                clickHistoryEntry(historyPopup, "world");
                instrumentation.runOnMainSync(() -> {
                    EditText input = root.findViewById(R.id.lr_editor_search_input);
                    assertEquals("History selection fills the editor search", "world",
                            input.getText().toString());
                });
            }
            instrumentation.runOnMainSync(() -> {
                liveCodeEditor.getCodeEditor().setText("hello world hello");
                EditText input = root.findViewById(R.id.lr_editor_search_input);
                input.setText("hello");
            });
            await("Editor search did not acquire a query", () -> {
                try {
                    return liveCodeEditor.getCodeEditor().getSearcher().hasQuery();
                } catch (Exception ignored) {
                    return false;
                }
            });
            instrumentation.runOnMainSync(() ->
                    assertTrue("Editor search next handled",
                            root.findViewById(R.id.lr_editor_search_next).performClick()));
            instrumentation.runOnMainSync(() ->
                    assertTrue("Editor search previous handled",
                            root.findViewById(R.id.lr_editor_search_prev).performClick()));
            instrumentation.runOnMainSync(() ->
                    assertEquals("Search navigation keeps the bar visible", View.VISIBLE,
                            root.findViewById(R.id.lr_editor_search_bar).getVisibility()));
            instrumentation.runOnMainSync(() ->
                    assertTrue("Editor search close handled",
                            root.findViewById(R.id.lr_editor_search_close).performClick()));
            instrumentation.runOnMainSync(() -> {
                assertEquals("Close button hides the search bar", View.GONE,
                        root.findViewById(R.id.lr_editor_search_bar).getVisibility());
                assertEquals("Closed search toggle describes the hint",
                        context.getString(R.string.wp_lc_search_code_hint),
                        String.valueOf(root.findViewById(R.id.lr_editor_search_btn)
                                .getContentDescription()));
            });
            await("Editor search history did not record the closed query", () ->
                    historyContains(SearchHistoryHelper.KEY_LIVE_EDITOR_SEARCH, "hello"));
            instrumentation.runOnMainSync(() ->
                    assertTrue("Editor search toggle handled",
                            root.findViewById(R.id.lr_editor_search_btn).performClick()));
            instrumentation.runOnMainSync(() ->
                    assertEquals("Reopened search bar visible", View.VISIBLE,
                            root.findViewById(R.id.lr_editor_search_bar).getVisibility()));
            instrumentation.runOnMainSync(() ->
                    assertTrue("Editor search toggle handled",
                            root.findViewById(R.id.lr_editor_search_btn).performClick()));
            instrumentation.runOnMainSync(() -> {
                assertEquals("Toggle hides the search bar", View.GONE,
                        root.findViewById(R.id.lr_editor_search_bar).getVisibility());
                assertEquals("Closed search toggle describes the hint",
                        context.getString(R.string.wp_lc_search_code_hint),
                        String.valueOf(root.findViewById(R.id.lr_editor_search_btn)
                                .getContentDescription()));
            });
            finishHost();
        }
    }

    @Test public void editorChromeRowsRealLayoutTargetsAndBehavior() throws Exception {
        File projectRoot = new File(fixtureDirectory, "editor-chrome-project");
        assertTrue("Writable editor chrome fixture created",
                projectRoot.mkdirs() && projectRoot.canWrite());
        Files.write(new File(projectRoot, "index.html").toPath(),
                "<html>hello</html>".getBytes(StandardCharsets.UTF_8));
        Files.write(new File(projectRoot, "about.html").toPath(),
                "<html>about</html>".getBytes(StandardCharsets.UTF_8));
        WebProject project = new WebProject("editor-chrome-fixture", "Editor chrome fixture",
                WebProjectType.FOLDER, projectRoot.getAbsolutePath());
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        host = (StorageManagerActivity) instrumentation.startActivitySync(new Intent(context,
                StorageManagerActivity.class).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        await("Host did not become foreground", () -> !host.isDestroyed() && host.hasWindowFocus());
        WorkspaceStateManager state = new WorkspaceStateManager();
        AtomicBoolean newFileRequested = new AtomicBoolean();
        List<String> selectedTabs = new ArrayList<>();
        List<String> closedTabs = new ArrayList<>();
        AtomicReference<View> rootReference = new AtomicReference<>();
        AtomicReference<LiveCodeEditor> liveEditorReference = new AtomicReference<>();
        AtomicReference<String> firstTabPathReference = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            state.resetForProject(project, projectRoot);
            assertFalse("Folder fixture is writable", state.isReadOnlyProject());
            state.openTab("index.html", "<html>hello</html>", true);
            state.openTab("about.html", "<html>about</html>", false);
            View root = LayoutInflater.from(host).inflate(
                    R.layout.activity_web_live_reload, null, false);
            host.setContentView(root);
            root.findViewById(R.id.lr_editor_card).setVisibility(View.VISIBLE);
            LiveCodeEditor liveEditor = new LiveCodeEditor(root, state);
            liveEditor.setListener(new LiveCodeEditor.EditorEventsListener() {
                @Override public void onTabSelected(String relPath) { selectedTabs.add(relPath); }
                @Override public void onTabCloseRequested(String relPath) { closedTabs.add(relPath); }
                @Override public void onNewFileRequested() { newFileRequested.set(true); }
                @Override public void onContentEdited(String relPath, String newContent) { }
                @Override public void onCursorMoved(String relPath, int line1Based, int column0Based) { }
                @Override public void onSaveActiveRequested() { }
                @Override public void onSaveAllRequested() { }
                @Override public void onExpandToggleRequested() { }
                @Override public void onExplorerToggleRequested() { }
                @Override public void onSearchVisibilityChanged(boolean visible) { }
            });
            liveEditor.displayBuffer(state.getActiveBuffer());
            rootReference.set(root);
            liveEditorReference.set(liveEditor);
        });
        View root = rootReference.get();
        LiveCodeEditor liveEditor = liveEditorReference.get();
        RecyclerView tabs = root.findViewById(R.id.lr_editor_tabs);
        await("Editor tabs and symbol bar did not render", () -> {
            View symbolBar = root.findViewById(R.id.lr_symbol_bar);
            View firstTab = tabs.getChildCount() > 0 ? tabs.getChildAt(0) : null;
            return root.isAttachedToWindow()
                    && tabs.getAdapter() != null && tabs.getAdapter().getItemCount() == 2
                    && firstTab != null && firstTab.isShown() && firstTab.isLaidOut()
                    && symbolBar instanceof ViewGroup
                    && ((ViewGroup) symbolBar).getChildCount() >= 3;
        });
        instrumentation.runOnMainSync(() -> {
            firstTabPathReference.set(state.getOpenTabs().get(0));
            View addBtn = root.findViewById(R.id.lr_editor_add_file_btn);
            assertNotNull("Add-file button present", addBtn);
            View tabsRow = (View) addBtn.getParent();
            assertNotNull("Tabs row present", tabsRow);
            assertTrue("Tabs row at least 48dp high", tabsRow.getHeight() >= dp(48));
            assertTrue("Add-file button at least 48dp wide", addBtn.getWidth() >= dp(48));
            assertTrue("Add-file button at least 48dp high", addBtn.getHeight() >= dp(48));
            assertTrue("Tabs rendered", tabs.getChildCount() > 0);
            View firstTabItem = tabs.getChildAt(0);
            View tabRoot = firstTabItem.findViewById(R.id.tab_root);
            assertNotNull("Tab root present", tabRoot);
            assertTrue("Tab root at least 48dp high", tabRoot.getHeight() >= dp(48));
            View tabClose = firstTabItem.findViewById(R.id.tab_close);
            assertNotNull("Tab close present", tabClose);
            assertEquals("Tab close visible with two tabs", View.VISIBLE, tabClose.getVisibility());
            assertTrue("Tab close at least 48dp wide", tabClose.getWidth() >= dp(48));
            assertTrue("Tab close at least 48dp high", tabClose.getHeight() >= dp(48));
        });
        String firstTabPath = firstTabPathReference.get();
        assertEquals("First tab is index.html", "index.html", firstTabPath);
        instrumentation.runOnMainSync(() ->
                assertTrue("Add-file button handled",
                        root.findViewById(R.id.lr_editor_add_file_btn).performClick()));
        assertTrue("Add-file click records a new-file request", newFileRequested.get());
        instrumentation.runOnMainSync(() -> {
            assertTrue("Tabs rendered for close click", tabs.getChildCount() > 0);
            View tabClose = tabs.getChildAt(0).findViewById(R.id.tab_close);
            assertNotNull("Tab close present for click", tabClose);
            assertTrue("Tab close click handled", tabClose.performClick());
        });
        assertEquals("Close click records the first tab path", List.of(firstTabPath), closedTabs);
        instrumentation.runOnMainSync(() -> {
            assertTrue("Tabs rendered for select click", tabs.getChildCount() > 0);
            View tabRoot = tabs.getChildAt(0).findViewById(R.id.tab_root);
            assertNotNull("Tab root present for click", tabRoot);
            assertTrue("Tab root click handled", tabRoot.performClick());
        });
        assertNotNull("Tab selection recorded", firstTabPath);
        assertTrue("Tab click records the first tab selection",
                selectedTabs.contains(firstTabPath));
        AtomicInteger textLengthBeforeReference = new AtomicInteger(-1);
        instrumentation.runOnMainSync(() -> {
            View symbolScroll = root.findViewById(R.id.lr_symbol_scroll);
            assertNotNull("Symbol scroll present", symbolScroll);
            assertTrue("Symbol scroll at least 48dp high", symbolScroll.getHeight() >= dp(48));
            View symbolBar = root.findViewById(R.id.lr_symbol_bar);
            assertNotNull("Symbol bar present", symbolBar);
            assertTrue("Symbol bar has chips", ((ViewGroup) symbolBar).getChildCount() >= 3);
            View undoChip = ((ViewGroup) symbolBar).getChildAt(0);
            assertNotNull("Undo chip present", undoChip);
            assertTrue("Undo chip at least 48dp high", undoChip.getHeight() >= dp(48));
            textLengthBeforeReference.set(
                    liveEditor.getCodeEditor().getText().toString().length());
            View chip = ((ViewGroup) symbolBar).getChildAt(2);
            assertNotNull("First quick-symbol chip present", chip);
            assertTrue("Quick-symbol chip handled", chip.performClick());
        });
        int textLengthBefore = textLengthBeforeReference.get();
        assertTrue("Editor text captured before chip click", textLengthBefore >= 0);
        await("Quick-symbol chip did not insert two spaces", () ->
                liveEditor.getCodeEditor().getText().toString().length() == textLengthBefore + 2);
        instrumentation.runOnMainSync(() -> {
            View infoBtn = root.findViewById(R.id.lr_editor_info_btn);
            assertNotNull("Info button present", infoBtn);
            View footerRow = (View) infoBtn.getParent();
            assertNotNull("Footer row present", footerRow);
            assertTrue("Footer row at least 48dp high", footerRow.getHeight() >= dp(48));
            assertTrue("Info button at least 48dp wide", infoBtn.getWidth() >= dp(48));
            assertTrue("Info button at least 48dp high", infoBtn.getHeight() >= dp(48));
            toastTexts.clear();
            assertTrue("Info button handled", infoBtn.performClick());
        });
        checkToast(host.getString(R.string.wp_lc_workspace_help_msg));
        finishHost();
    }

    @Test public void studioDialogsPreserveBehaviorAcrossThemesAndFonts() throws Exception {
        hintPrefs = context.getSharedPreferences(EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE);
        hintsBefore = new HashMap<>(hintPrefs.getAll());
        assertTrue("Studio hint suppressed", hintPrefs.edit()
                .putBoolean(EditorLongPressHints.prefKey("web_preview_studio"), true).commit());
        for (String id : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID}) {
            for (boolean useFont : new boolean[]{false, true}) {
                configureAppearance(id, useFont);
                seedLibrary();
                byte[] librarySnapshot = Files.readAllBytes(libraryFile.toPath());
                host = (WebPreviewStudioActivity) instrumentation.startActivitySync(new Intent(context,
                        WebPreviewStudioActivity.class).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                await("Studio did not become foreground", () -> !host.isDestroyed() && host.hasWindowFocus());
                checkStudioImportDialogs();
                assertArrayEquals("Canceled imports leave the library unchanged", librarySnapshot,
                        Files.readAllBytes(libraryFile.toPath()));
                checkStudioRecentAndProjectMenu();
                assertArrayEquals("Canceled project rename leaves the library unchanged", librarySnapshot,
                        Files.readAllBytes(libraryFile.toPath()));
                finishHost();
            }
        }
    }

    @Test public void studioLibraryQueryRestoresAcrossRecreation() throws Exception {
        hintPrefs = context.getSharedPreferences(EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE);
        hintsBefore = new HashMap<>(hintPrefs.getAll());
        assertTrue("Studio hint suppressed", hintPrefs.edit()
                .putBoolean(EditorLongPressHints.prefKey("web_preview_studio"), true).commit());
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        seedLibrary();
        host = (WebPreviewStudioActivity) instrumentation.startActivitySync(new Intent(context,
                WebPreviewStudioActivity.class).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        await("Studio did not become foreground", () -> !host.isDestroyed() && host.hasWindowFocus());
        TextView searchInput = host.findViewById(R.id.wp_library_search);
        RecyclerView libraryList = host.findViewById(R.id.wp_library_list);
        TextView emptyView = host.findViewById(R.id.wp_library_empty);
        assertNotNull("Library search input present", searchInput);
        assertNotNull("Library list present", libraryList);
        assertNotNull("Library empty view present", emptyView);
        instrumentation.runOnMainSync(() -> searchInput.setText("beta"));
        await("Library did not filter to beta", () ->
                libraryList.getAdapter() != null && libraryList.getAdapter().getItemCount() == 1);
        // Bundle contract: the watcher-synced query field is saved explicitly.
        // Manual invoke is side-effect-free here (only writes the bundle).
        AtomicReference<String> savedQuery = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            Bundle bundle = new Bundle();
            try {
                Method save = WebPreviewStudioActivity.class.getDeclaredMethod(
                        "onSaveInstanceState", Bundle.class);
                save.setAccessible(true);
                save.invoke(host, bundle);
            } catch (Exception error) {
                throw new AssertionError("onSaveInstanceState invoke failed", error);
            }
            savedQuery.set(bundle.getString("studio_search_query"));
        });
        assertEquals("Saved-state bundle carries the library query", "beta", savedQuery.get());
        recreateStudioHost();
        await("Restored library query did not filter to beta", () -> {
            TextView input = host.findViewById(R.id.wp_library_search);
            RecyclerView list = host.findViewById(R.id.wp_library_list);
            TextView empty = host.findViewById(R.id.wp_library_empty);
            return input != null && list != null && empty != null && list.getAdapter() != null
                    && "beta".contentEquals(input.getText())
                    && list.getAdapter().getItemCount() == 1
                    && empty.getVisibility() == View.GONE;
        });
        instrumentation.runOnMainSync(() -> {
            TextView input = host.findViewById(R.id.wp_library_search);
            assertNotNull("Restored library search input present", input);
            input.setText("");
        });
        await("Cleared restored query did not restore the library", () -> {
            RecyclerView list = host.findViewById(R.id.wp_library_list);
            return list != null && list.getAdapter() != null
                    && list.getAdapter().getItemCount() == 3;
        });
        finishHost();
    }

    @Test public void jsConsoleDetailsPreserveBehaviorAcrossThemesAndFonts() throws Exception {
        // The first-run long-press hint dialog would steal window focus from
        // the console activity (same suppression as the Studio test).
        hintPrefs = context.getSharedPreferences(EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE);
        hintsBefore = new HashMap<>(hintPrefs.getAll());
        assertTrue("JS console hint suppressed", hintPrefs.edit()
                .putBoolean(EditorLongPressHints.prefKey("js_console"), true).commit());
        io.github.abdurazaaqmohammed.domain.viewer.web.ConsoleLogEntry entry = new io.github.abdurazaaqmohammed.domain.viewer.web.ConsoleLogEntry(7L, 1_700_000_000_000L,
                io.github.abdurazaaqmohammed.domain.viewer.web.ConsoleLogEntry.LogLevel.ERROR, "fixture failure",
                "https://example.invalid/app.js", 42,
                "Error: fixture failure\n    at fixture (app.js:42)", "", 500);
        String expected = "Level: ERROR\n"
                + "Time: " + new java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US)
                        .format(new Date(entry.timestampMs)) + "\n"
                + "Source: https://example.invalid/app.js:42\n"
                + "Status: 500\n"
                + "\nMessage:\nfixture failure"
                + "\n\nStack Trace:\nError: fixture failure\n    at fixture (app.js:42)";
        for (String id : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID}) {
            for (boolean useFont : new boolean[]{false, true}) {
                configureAppearance(id, useFont);
                host = (JavaScriptConsoleActivity) instrumentation.startActivitySync(new Intent(context,
                        JavaScriptConsoleActivity.class).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                // First WebView creation in the process can take ~35s on this
                // emulator ('Displayed +34s'), exceeding the shared 30s await.
                long foregroundDeadline = SystemClock.uptimeMillis() + 90_000;
                boolean foreground = false;
                while (SystemClock.uptimeMillis() < foregroundDeadline) {
                    AtomicBoolean ready = new AtomicBoolean();
                    instrumentation.runOnMainSync(() -> ready.set(
                            !host.isDestroyed() && host.hasWindowFocus()));
                    if (ready.get()) { foreground = true; break; }
                    Thread.sleep(50);
                }
                assertTrue("JS console did not become foreground", foreground);
                Runnable show = () -> {
                    try {
                        Method details = JavaScriptConsoleActivity.class.getDeclaredMethod(
                                "showEntryDetailsDialog", io.github.abdurazaaqmohammed.domain.viewer.web.ConsoleLogEntry.class);
                        details.setAccessible(true);
                        details.invoke(host, entry);
                    } catch (Exception error) {
                        throw new AssertionError("JS console details dialog failed", error);
                    }
                };
                String title = context.getString(R.string.wp_jc_details_title);
                View dialog = showDialog(title, show);
                instrumentation.runOnMainSync(() -> {
                    TextView message = dialog.findViewById(android.R.id.message);
                    assertNotNull("Details message present", message);
                    assertEquals("Complete details text", expected, message.getText().toString());
                    assertFont(message, title + "/message");
                    TextView copy = dialog.findViewById(android.R.id.button1);
                    assertEquals("Copy action label", host.getString(R.string.wp_jc_copy_details),
                            copy.getText().toString());
                });
                clickButton(dialog, android.R.id.button1);
                awaitDismissed(dialog);
                checkToast(host.getString(R.string.wp_jc_copied));
                String[] clipped = new String[1];
                instrumentation.runOnMainSync(() -> {
                    ClipboardManager clipboard = (ClipboardManager) host.getSystemService(
                            Context.CLIPBOARD_SERVICE);
                    ClipData clip = clipboard.getPrimaryClip();
                    assertNotNull("Copy wrote a clip", clip);
                    // The automation host rewrites clip labels ("host
                    // clipboard"); the copied text below is the contract.
                    clipped[0] = String.valueOf(clip.getItemAt(0).coerceToText(host));
                });
                assertEquals("Clipboard holds the complete details text", expected, clipped[0]);

                View acknowledged = showDialog(title, show);
                clickButton(acknowledged, android.R.id.button2);
                awaitDismissed(acknowledged);
                instrumentation.runOnMainSync(() -> {
                    ClipboardManager clipboard = (ClipboardManager) host.getSystemService(
                            Context.CLIPBOARD_SERVICE);
                    assertEquals("OK leaves the copied clip untouched", expected,
                            String.valueOf(clipboard.getPrimaryClip().getItemAt(0).coerceToText(host)));
                });
                finishHost();
            }
        }
    }

    @Test public void openingDialogPreserveBehaviorAcrossThemesAndFonts() throws Exception {
        ProjectStructureReport report = new ProjectStructureReport();
        report.displayTitle = "Fixture structure";
        report.rootPath = fixtureDirectory.getAbsolutePath();
        report.status = DetectionStatus.SUPPORTED;
        report.selectedEntry = ENTRIES.get(1);
        report.htmlCount = 2;
        report.entryPoints.add(new HtmlEntryPoint(ENTRIES.get(0), "Index", 0, true));
        report.entryPoints.add(new HtmlEntryPoint(ENTRIES.get(1), "About", 0, false));
        File target = new File(fixtureDirectory, "fixture-page.html");
        WebPreviewEligibilityChecker.EligibilityResult eligible =
                new WebPreviewEligibilityChecker.EligibilityResult(true,
                        FileTypeResolver.FileKind.HTML_FILE, report, false, 0);
        for (String id : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID}) {
            for (boolean useFont : new boolean[]{false, true}) {
                configureAppearance(id, useFont);
                seedLibrary();
                host = (StorageManagerActivity) instrumentation.startActivitySync(new Intent(context,
                        StorageManagerActivity.class).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                await("Host did not become foreground", () -> !host.isDestroyed() && host.hasWindowFocus());

                List<String> preview = new ArrayList<>();
                AtomicInteger standard = new AtomicInteger();
                instrumentation.runOnMainSync(() -> WebPreviewOpeningDialog.show(host, target,
                        WebPreviewEligibilityChecker.EligibilityResult.ineligible(
                                FileTypeResolver.FileKind.HTML_FILE),
                        preview::add, standard::incrementAndGet));
                assertEquals("Ineligible target falls back to standard open", 1, standard.get());
                assertTrue("Ineligible fallback never previews", preview.isEmpty());

                View primary = showOpeningDialog(target, eligible, preview::add, standard::incrementAndGet);
                instrumentation.runOnMainSync(() -> {
                    TextView title = primary.findViewById(R.id.wp_open_item_title);
                    assertEquals("Item title is the target name", target.getName(),
                            title.getText().toString());
                    assertFont(title, "opening/item-title");
                    TextView primaryTitle = primary.findViewById(R.id.wp_open_primary_title);
                    assertEquals("Primary choice for HTML files",
                            host.getString(R.string.wp_open_choice_preview_code),
                            primaryTitle.getText().toString());
                    assertFont(primaryTitle, "opening/primary-title");
                    TextView secondaryTitle = primary.findViewById(R.id.wp_open_secondary_title);
                    assertEquals("Secondary choice for HTML files",
                            host.getString(R.string.wp_open_choice_open_file),
                            secondaryTitle.getText().toString());
                    assertFont(secondaryTitle, "opening/secondary-title");
                    TextView cancel = primary.findViewById(R.id.wp_open_cancel_btn);
                    assertTrue("Cancel keeps a 48dp target", cancel.getHeight() >= dp(48));
                    assertFont(cancel, "opening/cancel");
                    assertTrue("Rendering selects nothing",
                            preview.isEmpty() && standard.get() == 1);
                });
                clickView(primary, R.id.wp_open_primary_card);
                awaitDismissed(primary);
                assertEquals("Preview delivers the report entry exactly once",
                        List.of(ENTRIES.get(1)), preview);
                assertEquals("Preview does not run standard open", 1, standard.get());

                preview.clear();
                View secondary = showOpeningDialog(target, eligible, preview::add, standard::incrementAndGet);
                clickView(secondary, R.id.wp_open_secondary_card);
                awaitDismissed(secondary);
                assertEquals("Standard card runs standard open once", 2, standard.get());
                assertTrue("Standard card never previews", preview.isEmpty());

                View canceled = showOpeningDialog(target, eligible, preview::add, standard::incrementAndGet);
                clickView(canceled, R.id.wp_open_cancel_btn);
                awaitDismissed(canceled);
                assertEquals("Cancel runs neither callback",
                        2, standard.get());
                assertTrue("Cancel never previews", preview.isEmpty());

                View info = showOpeningDialog(target, eligible, preview::add, standard::incrementAndGet);
                clickView(info, R.id.wp_open_info_btn);
                View structure = pollDialogByTitle(report.displayTitle, 15_000);
                assertNotNull("Info opens the structure dialog", structure);
                clickButton(structure, android.R.id.button1);
                awaitDismissed(info);
                assertEquals("Nested structure choice previews exactly once",
                        List.of(ENTRIES.get(1)), preview);
                assertEquals("Nested choice does not run standard open", 2, standard.get());
                finishHost();
            }
        }
    }

    private void clickView(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View view = dialog.findViewById(id);
            assertNotNull("View present: " + id, view);
            assertTrue("Click handled: " + id, view.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private View showOpeningDialog(File target,
                                   WebPreviewEligibilityChecker.EligibilityResult eligibility,
                                   Consumer<String> preview, Runnable standard) throws Exception {
        instrumentation.runOnMainSync(() -> WebPreviewOpeningDialog.show(
                host, target, eligibility, preview, standard));
        View found = null;
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView title = root.findViewById(R.id.wp_open_item_title);
                if (title != null && target.getName().contentEquals(title.getText())) {
                    found = root;
                    break;
                }
            }
            if (found != null) break;
            Thread.sleep(200);
        }
        assertNotNull("Opening dialog shown for " + target.getName(), found);
        return found;
    }

    private View pollDialogByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void checkStudioImportDialogs() throws Exception {
        Runnable addProject = () -> assertTrue("Studio Add handled",
                host.findViewById(R.id.btn_add_web_project).performClick());
        View canceled = showDialog(context.getString(R.string.wp_choose_import_method), addProject);
        instrumentation.runOnMainSync(() -> {
            ListView list = only(canceled, ListView.class);
            int[][] labels = {{R.string.wp_import_html_file, R.string.wp_import_html_file_desc},
                    {R.string.wp_import_folder, R.string.wp_import_folder_desc},
                    {R.string.wp_import_archive, R.string.wp_import_archive_desc}};
            assertEquals("Three import choices", labels.length, list.getCount());
            for (int i = 0; i < labels.length; i++) {
                TextView text = rowAt(list, i).findViewById(android.R.id.text1);
                assertEquals("Import label and description in order", host.getString(labels[i][0])
                        + "\n" + host.getString(labels[i][1]), text.getText().toString());
                assertFont(text, "studio/import/" + i);
            }
        });
        clickButton(canceled, android.R.id.button2);

        View imports = showDialog(context.getString(R.string.wp_choose_import_method), addProject);
        View folders = showDialog(context.getString(R.string.wp_import_folder), () -> {
            ListView list = only(imports, ListView.class);
            assertTrue("Folder import option handled", list.performItemClick(rowAt(list, 1), 1,
                    list.getAdapter().getItemId(1)));
        });
        awaitDismissed(imports);
        instrumentation.runOnMainSync(() -> {
            ListView list = only(folders, ListView.class);
            int[] labels = {R.string.wp_import_folder_saf, R.string.wp_import_folder_local};
            assertEquals("Two folder sources", labels.length, list.getCount());
            for (int i = 0; i < labels.length; i++) {
                TextView text = rowAt(list, i).findViewById(android.R.id.text1);
                assertEquals("Folder source in order", host.getString(labels[i]), text.getText().toString());
                assertFont(text, "studio/folder/" + i);
            }
        });
        clickButton(folders, android.R.id.button2);
    }

    private void checkStudioRecentAndProjectMenu() throws Exception {
        checkStudioPageChrome();
        RecyclerView recent = host.findViewById(R.id.recent_projects_list);
        await("Recent card did not bind", () -> recent.findViewHolderForAdapterPosition(0) != null);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Recent cards exclude unpreviewed projects", 2, recent.getAdapter().getItemCount());
            TextView label = only(recent.findViewHolderForAdapterPosition(0).itemView, TextView.class);
            assertEquals("Most recent project card label", beta.displayName + " · " + beta.safeEntryPath(),
                    label.getText().toString());
            assertFont(label, "studio/recent/card");
        });

        RecyclerView library = host.findViewById(R.id.wp_library_list);
        await("Library row did not bind", () -> library.findViewHolderForAdapterPosition(0) != null);
        AtomicReference<View> more = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            View row = library.findViewHolderForAdapterPosition(0).itemView;
            TextView name = row.findViewById(R.id.wp_item_title);
            assertEquals("Fixture project row", unpreviewed.displayName, name.getText().toString());
            View anchor = row.findViewById(R.id.wp_item_more);
            more.set(anchor);
            anchor.requestRectangleOnScreen(new Rect(0, 0, anchor.getWidth(), anchor.getHeight()), true);
        });
        await("Project More button did not become visible", () -> {
            Rect visible = new Rect();
            return more.get().getGlobalVisibleRect(visible) && visible.height() == more.get().getHeight();
        });
        instrumentation.runOnMainSync(() -> assertTrue("Project More handled", more.get().performClick()));
        AtomicReference<ListView> popup = new AtomicReference<>();
        await("Project action popup did not appear", () -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == host.getWindow().peekDecorView() || !root.isShown()) continue;
                for (ListView list : all(root, ListView.class)) {
                    if (list.isLaidOut() && list.getAdapter() != null && list.getCount() == 9
                            && list.getAdapter().getItem(0) instanceof MenuItem) {
                        popup.set(list);
                        return true;
                    }
                }
            }
            return false;
        });
        instrumentation.runOnMainSync(() -> {
            int[] labels = {R.string.wp_action_open_project_preview, R.string.tool_web_live_reload_title,
                    R.string.tool_web_responsive_title, R.string.tool_web_console_title,
                    R.string.wp_action_change_entry, R.string.wp_action_inspect_structure,
                    R.string.wp_action_rescan, R.string.wp_action_rename, R.string.wp_action_remove};
            ListView list = popup.get();
            for (int i = 0; i < labels.length; i++) {
                MenuItem item = (MenuItem) list.getAdapter().getItem(i);
                assertEquals("Project action label in order", host.getString(labels[i]), item.getTitle().toString());
                assertEquals("Stable project action ID", i + 1, item.getItemId());
            }
            list.setSelection(7);
        });
        await("Rename menu row did not lay out", () -> {
            View row = popup.get().getChildAt(7 - popup.get().getFirstVisiblePosition());
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        View rename = showDialog(context.getString(R.string.wp_action_rename), () -> {
            ListView list = popup.get();
            TextView label = rowAt(list, 7).findViewById(androidx.appcompat.R.id.title);
            assertEquals("Rendered Rename action", host.getString(R.string.wp_action_rename), label.getText().toString());
            assertTrue("Rename menu action handled", list.performItemClick(rowAt(list, 7), 7,
                    list.getAdapter().getItemId(7)));
        });
        awaitDismissed(popup.get());
        instrumentation.runOnMainSync(() -> assertEquals("Rename targets the clicked project",
                unpreviewed.displayName, only(rename, EditText.class).getText().toString()));
        clickButton(rename, android.R.id.button2);
    }

    private void checkStudioPageChrome() throws Exception {
        await("Studio chrome did not lay out", () -> {
            View add = host.findViewById(R.id.btn_add_web_project);
            View liveReload = host.findViewById(R.id.card_tool_live_reload);
            View responsive = host.findViewById(R.id.card_tool_responsive);
            View jsConsole = host.findViewById(R.id.card_tool_js_console);
            View projectPreview = host.findViewById(R.id.card_tool_project_preview);
            RecyclerView recentList = host.findViewById(R.id.recent_projects_list);
            RecyclerView libraryList = host.findViewById(R.id.wp_library_list);
            if (add == null || liveReload == null || responsive == null || jsConsole == null
                    || projectPreview == null || recentList == null || libraryList == null) {
                return false;
            }
            RecyclerView.ViewHolder recentHolder = recentList.findViewHolderForAdapterPosition(0);
            RecyclerView.ViewHolder libraryHolder = libraryList.findViewHolderForAdapterPosition(0);
            if (recentHolder == null || libraryHolder == null) return false;
            View more = libraryHolder.itemView.findViewById(R.id.wp_item_more);
            return add.isLaidOut() && add.getHeight() > 0
                    && liveReload.isLaidOut() && liveReload.getHeight() > 0
                    && responsive.isLaidOut() && responsive.getHeight() > 0
                    && jsConsole.isLaidOut() && jsConsole.getHeight() > 0
                    && projectPreview.isLaidOut() && projectPreview.getHeight() > 0
                    && recentHolder.itemView.isLaidOut() && recentHolder.itemView.getHeight() > 0
                    && libraryHolder.itemView.isLaidOut()
                    && more != null && more.isLaidOut() && more.getWidth() > 0 && more.getHeight() > 0;
        });
        instrumentation.runOnMainSync(() -> {
            MaterialToolbar toolbar = host.findViewById(R.id.wp_studio_toolbar);
            assertNotNull("Studio toolbar present", toolbar);
            assertEquals("Studio toolbar navigation description",
                    host.getString(androidx.appcompat.R.string.abc_action_bar_up_description),
                    String.valueOf(toolbar.getNavigationContentDescription()));
            int[] chromeIds = {R.id.btn_add_web_project, R.id.card_tool_live_reload,
                    R.id.card_tool_responsive, R.id.card_tool_js_console,
                    R.id.card_tool_project_preview};
            for (int id : chromeIds) {
                View chrome = host.findViewById(id);
                assertNotNull("Studio chrome present: " + id, chrome);
                assertTrue("Studio chrome laid out at least 48dp high: " + id,
                        chrome.isLaidOut() && chrome.getHeight() > 0 && chrome.getHeight() >= dp(48));
            }
            RecyclerView recent = host.findViewById(R.id.recent_projects_list);
            RecyclerView.ViewHolder recentHolder = recent.findViewHolderForAdapterPosition(0);
            assertNotNull("Recent holder bound for chrome check", recentHolder);
            assertTrue("Recent card keeps a 48dp target",
                    recentHolder.itemView.getHeight() >= dp(48));

            RecyclerView library = host.findViewById(R.id.wp_library_list);
            RecyclerView.ViewHolder libraryHolder = library.findViewHolderForAdapterPosition(0);
            assertNotNull("Library holder bound for chrome check", libraryHolder);
            View more = libraryHolder.itemView.findViewById(R.id.wp_item_more);
            assertNotNull("Library more button present", more);
            assertTrue("Library more button at least 48dp wide", more.getWidth() >= dp(48));
            assertTrue("Library more button at least 48dp high", more.getHeight() >= dp(48));
            assertEquals("Library more button description", context.getString(R.string.more),
                    String.valueOf(more.getContentDescription()));

            TextView searchInput = host.findViewById(R.id.wp_library_search);
            assertNotNull("Library search input present", searchInput);
            View searchLayout = searchInput;
            while (searchLayout != null && !(searchLayout instanceof TextInputLayout)) {
                Object parent = searchLayout.getParent();
                searchLayout = parent instanceof View ? (View) parent : null;
            }
            assertNotNull("Library search layout present", searchLayout);
            assertTrue("Library search layout at least 48dp high",
                    searchLayout.getHeight() >= dp(48));
            TextInputLayout fieldLayout = fieldLayoutOf(searchInput);
            assertNotNull("Library search field layout present", fieldLayout);
            assertEquals("Library search field has a history end icon",
                    TextInputLayout.END_ICON_CUSTOM, fieldLayout.getEndIconMode());
            assertNotNull("Library search history end icon drawable present",
                    fieldLayout.getEndIconDrawable());
            assertEquals("Library search field hint",
                    context.getString(R.string.wp_library_search_hint),
                    String.valueOf(fieldLayout.getHint()));
            assertNotNull("Library search start icon drawable present",
                    fieldLayout.getStartIconDrawable());
            assertFont(searchInput, "studio/search");
        });
        RecyclerView library = host.findViewById(R.id.wp_library_list);
        TextView empty = host.findViewById(R.id.wp_library_empty);
        TextView searchInput = host.findViewById(R.id.wp_library_search);
        // History loads on click, so seeding after attach() in onCreate works.
        // The default-prefs snapshot/restore in setUp/tearDown covers this key.
        instrumentation.runOnMainSync(() ->
                SearchHistoryHelper.push(context,
                        SearchHistoryHelper.KEY_STUDIO_LIBRARY_SEARCH, "beta"));
        clickHistoryEndIcon(host.getWindow().getDecorView(), R.id.wp_library_search);
        View historyPopup = pollHistoryPopup("beta");
        clickHistoryEntry(historyPopup, "beta");
        instrumentation.runOnMainSync(() -> {
            assertEquals("History selection fills the library search", "beta",
                    searchInput.getText().toString());
            assertEquals("History selection narrows library to beta", 1,
                    library.getAdapter().getItemCount());
        });
        instrumentation.runOnMainSync(() -> {
            searchInput.setText("beta");
            assertEquals("Search narrows library to beta", 1, library.getAdapter().getItemCount());
            assertEquals("Non-empty search result hides empty view", View.GONE, empty.getVisibility());
        });
        instrumentation.runOnMainSync(() -> {
            searchInput.setText("no-such-project");
            assertEquals("Search with no match empties library", 0, library.getAdapter().getItemCount());
            assertEquals("Empty search result shows empty view", View.VISIBLE, empty.getVisibility());
        });
        instrumentation.runOnMainSync(() -> {
            searchInput.setText("");
            assertEquals("Cleared search restores library", 3, library.getAdapter().getItemCount());
            assertEquals("Cleared search hides empty view", View.GONE, empty.getVisibility());
        });
        // Push-on-execute: the IME done action records the trimmed query. There
        // is no onEditorAction(EditorInfo) overload; the int overload dispatches
        // to the OnEditorActionListener first (verified in SDK TextView source).
        instrumentation.runOnMainSync(() -> {
            searchInput.setText("alpha");
            searchInput.onEditorAction(EditorInfo.IME_ACTION_DONE);
        });
        await("Studio library search history did not record the executed query", () ->
                historyContains(SearchHistoryHelper.KEY_STUDIO_LIBRARY_SEARCH, "alpha"));
        instrumentation.runOnMainSync(() -> {
            searchInput.setText("");
            assertEquals("Cleared search restores library after push check", 3,
                    library.getAdapter().getItemCount());
            assertEquals("Cleared search hides empty view after push check", View.GONE,
                    empty.getVisibility());
        });
    }

    private View attachExplorerRoot() {
        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout actions = new LinearLayout(host);
        int[] actionIds = {R.id.lr_explorer_back_btn, R.id.lr_explorer_expand_btn,
                R.id.lr_explorer_search_btn, R.id.lr_explorer_add_btn};
        for (int id : actionIds) {
            TextView action = new TextView(host);
            action.setId(id);
            if (id == R.id.lr_explorer_add_btn) action.setText(R.string.wp_lc_new_file);
            actions.addView(action, new LinearLayout.LayoutParams(0, dp(48), 1));
        }
        root.addView(actions);
        LinearLayout searchBar = new LinearLayout(host);
        searchBar.setId(R.id.lr_explorer_search_bar);
        searchBar.setVisibility(View.GONE);
        EditText search = new EditText(host);
        search.setId(R.id.lr_explorer_search_input);
        searchBar.addView(search, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        View closeSearch = new View(host);
        closeSearch.setId(R.id.lr_explorer_search_close);
        searchBar.addView(closeSearch);
        root.addView(searchBar);
        RecyclerView tree = new RecyclerView(host);
        tree.setId(R.id.lr_explorer_recycler);
        root.addView(tree, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        host.setContentView(root);
        return root;
    }

    private View openExplorerNewFileDialog(View root) throws Exception {
        return showDialog(context.getString(R.string.wp_lc_new_file), () ->
                assertTrue("Explorer add action handled", root.findViewById(R.id.lr_explorer_add_btn).performClick()));
    }

    private void checkExplorerNewFileDialogs(View root, WorkspaceStateManager state,
                                             File projectRoot, List<String> created) throws Exception {
        View valid = openExplorerNewFileDialog(root);
        instrumentation.runOnMainSync(() -> {
            TextInputLayout field = only(valid, TextInputLayout.class);
            assertEquals("Shared outlined new-file field", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                    field.getBoxBackgroundMode());
            assertEquals("Path field label", host.getString(R.string.wp_lc_new_file_hint),
                    String.valueOf(field.getHint()));
            EditText input = field.getEditText();
            assertNotNull("New-file input present", input);
            assertEquals("Path uses URI input", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI,
                    input.getInputType() & (InputType.TYPE_MASK_CLASS | InputType.TYPE_MASK_VARIATION));
            assertEquals("New path starts empty", "", input.getText().toString());
            assertFont(input, "explorer/new-file/input");
            input.setText("  ./pages\\new.html  ");
            assertTrue("Typing does not create a file", created.isEmpty());
        });
        clickButton(valid, android.R.id.button1);
        List<String> expected = List.of("pages/new.html");
        assertEquals("Valid path is normalized and delivered once", expected, created);

        for (String raw : new String[]{"   ", "../outside.html"}) {
            View invalid = openExplorerNewFileDialog(root);
            instrumentation.runOnMainSync(() -> only(invalid, EditText.class).setText(raw));
            clickButton(invalid, android.R.id.button1);
            assertEquals("Invalid path dismisses without a callback: " + raw, expected, created);
        }
        View canceled = openExplorerNewFileDialog(root);
        instrumentation.runOnMainSync(() -> only(canceled, EditText.class).setText("canceled.html"));
        clickButton(canceled, android.R.id.button2);
        assertEquals("Cancel has no create callback", expected, created);

        WebProject readOnly = new WebProject("explorer-readonly", "Read-only fixture",
                WebProjectType.SAF_TREE, projectRoot.getAbsolutePath());
        instrumentation.runOnMainSync(() -> {
            state.resetForProject(readOnly, projectRoot);
            assertTrue("SAF project is read-only", state.isReadOnlyProject());
            toastTexts.clear();
            assertTrue("Read-only add action handled", root.findViewById(R.id.lr_explorer_add_btn).performClick());
            for (View window : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(window) != host || !window.isShown()) continue;
                TextView title = window.findViewById(androidx.appcompat.R.id.alertTitle);
                assertFalse("Read-only project suppresses the new-file dialog", title != null
                        && host.getString(R.string.wp_lc_new_file).contentEquals(title.getText()));
            }
        });
        checkToast(host.getString(R.string.wp_lc_readonly_notice));
        assertEquals("Read-only project has no create callback", expected, created);
    }

    private void checkExplorerAssetDialog(RecyclerView tree, File asset) throws Exception {
        Runnable clickAsset = () -> {
            View row = explorerRow(tree, asset.getName());
            assertNotNull("Attached image row present", row);
            assertTrue("Image row click handled", row.performClick());
        };
        String title = context.getString(R.string.wp_lc_binary_asset_title);
        View copy = showDialog(title, clickAsset);
        instrumentation.runOnMainSync(() -> {
            TextView message = copy.findViewById(android.R.id.message);
            assertEquals("Asset path, MIME and size", host.getString(R.string.wp_lc_binary_asset_info,
                    asset.getName(), "image/png", Formatter.formatShortFileSize(host, asset.length())),
                    message.getText().toString());
            assertFont(message, "explorer/binary/message");
            TextView copyPath = copy.findViewById(android.R.id.button1);
            assertEquals("Copy relative path action", host.getString(R.string.wp_lc_copy_rel_path),
                    copyPath.getText().toString());
            TextView ok = copy.findViewById(android.R.id.button2);
            assertEquals("Asset OK action", host.getString(android.R.string.ok), ok.getText().toString());
            toastTexts.clear();
            assertFalse("Copy feedback absent before click", toastTexts.contains(asset.getName()));
        });
        clickButton(copy, android.R.id.button1);
        checkToast(asset.getName());
        View closed = showDialog(title, clickAsset);
        clickButton(closed, android.R.id.button2);
    }

    private static View explorerRow(RecyclerView tree, String name) {
        for (int i = 0; i < tree.getChildCount(); i++) {
            View row = tree.getChildAt(i);
            TextView label = row.findViewById(R.id.node_name);
            if (label != null && name.contentEquals(label.getText())) return row.findViewById(R.id.node_root);
        }
        return null;
    }

    private void checkToast(String text) throws InterruptedException {
        await("Toast did not appear: " + text, () -> toastTexts.contains(text));
        toastTexts.clear();
    }

    private void checkEntryChooser() throws Exception {
        List<String> selected = new ArrayList<>();
        View chooser = showDialog(context.getString(R.string.wp_select_entry_title), () ->
                WebPreviewUiHelper.showEntryPointChooser(host, ENTRIES, ENTRIES.get(1), selected::add));
        instrumentation.runOnMainSync(() -> {
            ListView list = only(chooser, ListView.class);
            assertEquals("Current entry is checked", 1, list.getCheckedItemPosition());
            assertEquals("All entries available", ENTRIES.size(), list.getCount());
            for (int i = 0; i < ENTRIES.size(); i++) {
                TextView text = rowAt(list, i).findViewById(android.R.id.text1);
                assertEquals("Entry label", ENTRIES.get(i), text.getText().toString());
                assertFont(text, "entry/" + i);
            }
        });
        clickItem(chooser, 2);
        instrumentation.runOnMainSync(() -> {
            assertEquals("Changed entry is checked", 2, only(chooser, ListView.class).getCheckedItemPosition());
            assertTrue("Selection waits for OK", selected.isEmpty());
            assertTrue("Choosing an entry keeps the dialog open", chooser.isShown());
        });
        clickButton(chooser, android.R.id.button1);
        assertEquals("OK commits exactly the changed entry", List.of(ENTRIES.get(2)), selected);

        selected.clear();
        View canceled = showDialog(context.getString(R.string.wp_select_entry_title), () ->
                WebPreviewUiHelper.showEntryPointChooser(host, ENTRIES, ENTRIES.get(1), selected::add));
        clickItem(canceled, 0);
        clickButton(canceled, android.R.id.button2);
        assertTrue("Cancel never calls the entry callback", selected.isEmpty());
    }

    private void checkProjectLists() throws Exception {
        List<String> selected = new ArrayList<>();
        Consumer<WebProject> onSelected = project -> selected.add(project.id);
        View switcher = showDialog(context.getString(R.string.wp_select_project), () ->
                WebPreviewUiHelper.showProjectSwitcher(host, onSelected));
        instrumentation.runOnMainSync(() -> {
            ListView list = only(switcher, ListView.class);
            WebProject[] expected = {unpreviewed, beta, alpha};
            assertEquals("Switcher includes all fixture projects", expected.length, list.getCount());
            for (int i = 0; i < expected.length; i++) {
                TextView text = rowAt(list, i).findViewById(android.R.id.text1);
                assertEquals("Project name and entry", expected[i].displayName + " ("
                        + expected[i].safeEntryPath() + ")", text.getText().toString());
                assertFont(text, "switcher/" + i);
            }
            assertTrue("Rendering does not select a project", selected.isEmpty());
        });
        clickItem(switcher, 1);
        awaitDismissed(switcher);
        assertEquals("Switcher returns the clicked project's ID", List.of(beta.id), selected);

        selected.clear();
        View recent = showDialog(context.getString(R.string.wp_lc_previous_projects), () ->
                WebPreviewUiHelper.showRecentProjectsDialog(host, alpha.id, onSelected));
        instrumentation.runOnMainSync(() -> {
            ListView list = only(recent, ListView.class);
            WebProject[] expected = {beta, alpha};
            assertEquals("Recent list excludes unpreviewed projects", expected.length, list.getCount());
            for (int i = 0; i < expected.length; i++) {
                View row = rowAt(list, i);
                TextView title = row.findViewById(android.R.id.text1);
                TextView subtitle = row.findViewById(android.R.id.text2);
                boolean active = expected[i].id.equals(alpha.id);
                assertEquals("Recent name and active badge", expected[i].displayName + (active
                        ? " · [" + host.getString(R.string.wp_lc_active_project_badge) + "]" : ""),
                        title.getText().toString());
                Typeface titleTypeface = title.getTypeface();
                assertEquals("Active project emphasis", active ? Typeface.BOLD : Typeface.NORMAL,
                        titleTypeface == null ? Typeface.NORMAL : titleTypeface.getStyle());
                assertEquals("Recent project location", expected[i].originalPath, subtitle.getText().toString());
                assertFont(title, "recent/" + i + "/title");
                assertFont(subtitle, "recent/" + i + "/subtitle");
            }
            assertTrue("Opening recents does not select a project", selected.isEmpty());
        });
        clickItem(recent, 1);
        awaitDismissed(recent);
        assertEquals("Recent list returns the clicked project's ID", List.of(alpha.id), selected);
    }

    private void checkArchiveSubProjectChooser() throws Exception {
        ProjectStructureReport rootReport = new ProjectStructureReport();
        rootReport.selectedEntry = "index.html";
        ProjectStructureReport subReport = new ProjectStructureReport();
        subReport.selectedEntry = "home.html";
        ArchiveProjectAnalyzer.ArchiveSubProject root = new ArchiveProjectAnalyzer.ArchiveSubProject(
                "", "Root fixture", rootReport);
        ArchiveProjectAnalyzer.ArchiveSubProject sub = new ArchiveProjectAnalyzer.ArchiveSubProject(
                "site-b/", "site-b", subReport);
        List<ArchiveProjectAnalyzer.ArchiveSubProject> subs = List.of(root, sub);
        List<ArchiveProjectAnalyzer.ArchiveSubProject> selected = new ArrayList<>();
        Runnable show = () -> {
            try {
                Method chooser = WebPreviewActionHandler.class.getDeclaredMethod(
                        "showArchiveSubProjectChooser", Activity.class, List.class, Consumer.class);
                chooser.setAccessible(true);
                chooser.invoke(null, host, subs, (Consumer<ArchiveProjectAnalyzer.ArchiveSubProject>) selected::add);
            } catch (Exception error) {
                throw new AssertionError("Archive sub-project chooser failed", error);
            }
        };
        String title = context.getString(R.string.wp_archive_multi_project_title);
        View dialog = showDialog(title, show);
        instrumentation.runOnMainSync(() -> {
            ListView list = only(dialog, ListView.class);
            assertEquals("Archive chooser lists every sub-project", subs.size(), list.getCount());
            String[] expected = {"/ (index.html)", "site-b/ (home.html)"};
            for (int i = 0; i < expected.length; i++) {
                TextView text = rowAt(list, i).findViewById(android.R.id.text1);
                assertEquals("Archive chooser label " + i, expected[i], text.getText().toString());
                assertFont(text, "archive-subproject/" + i);
            }
            assertTrue("Rendering the chooser selects nothing", selected.isEmpty());
        });
        clickItem(dialog, 1);
        awaitDismissed(dialog);
        assertEquals("Chooser returns the clicked sub-project object", List.of(sub), selected);

        selected.clear();
        View canceled = showDialog(title, show);
        clickButton(canceled, android.R.id.button2);
        assertTrue("Cancel never calls the chooser callback", selected.isEmpty());
    }

    private void checkRename() throws Exception {
        List<String> renamed = new ArrayList<>();
        Runnable onRenamed = () -> renamed.add(WebPreviewManager.library(host).findById(alpha.id).displayName);
        View rename = showDialog(context.getString(R.string.wp_action_rename), () ->
                WebPreviewUiHelper.showRenameDialog(host, alpha, onRenamed));
        instrumentation.runOnMainSync(() -> {
            TextInputLayout field = only(rename, TextInputLayout.class);
            assertEquals("Shared outlined rename field", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                    field.getBoxBackgroundMode());
            EditText input = field.getEditText();
            assertNotNull("Rename input present", input);
            assertEquals("Existing name prefilled", alpha.displayName, input.getText().toString());
            assertEquals("Cursor starts at end", alpha.displayName.length(), input.getSelectionStart());
            assertEquals("No initial selection", input.getSelectionStart(), input.getSelectionEnd());
            assertFont(input, "rename/input");
            input.setText("   Renamed fixture   ");
        });
        assertEquals("Editing alone does not persist", alpha.displayName,
                WebPreviewManager.library(context).findById(alpha.id).displayName);
        assertTrue("Editing alone has no callback", renamed.isEmpty());
        clickButton(rename, android.R.id.button1);
        assertEquals("Callback observes the trimmed persisted name", List.of("Renamed fixture"), renamed);
        WebProject persisted = WebPreviewManager.library(context).findById(alpha.id);
        assertEquals("Fresh library reads saved name", "Renamed fixture", persisted.displayName);

        View empty = showDialog(context.getString(R.string.wp_action_rename), () ->
                WebPreviewUiHelper.showRenameDialog(host, persisted, onRenamed));
        instrumentation.runOnMainSync(() -> only(empty, EditText.class).setText("   "));
        clickButton(empty, android.R.id.button1);
        assertEquals("Empty name does not rename", "Renamed fixture",
                WebPreviewManager.library(context).findById(alpha.id).displayName);

        View canceled = showDialog(context.getString(R.string.wp_action_rename), () ->
                WebPreviewUiHelper.showRenameDialog(host, persisted, onRenamed));
        instrumentation.runOnMainSync(() -> only(canceled, EditText.class).setText("Canceled rename"));
        clickButton(canceled, android.R.id.button2);
        assertEquals("Cancel does not rename", "Renamed fixture",
                WebPreviewManager.library(context).findById(alpha.id).displayName);
        assertEquals("Empty and canceled edits have no callback", List.of("Renamed fixture"), renamed);
    }

    private void checkStructure() throws Exception {
        ProjectStructureReport report = new ProjectStructureReport();
        report.displayTitle = "Fixture structure";
        report.rootPath = alpha.originalPath;
        report.status = DetectionStatus.PARTIALLY_SUPPORTED;
        report.selectedEntry = ENTRIES.get(1);
        report.htmlCount = 2;
        report.cssCount = 1;
        report.entryPoints.add(new HtmlEntryPoint(ENTRIES.get(0), "Index", 0, true));
        report.entryPoints.add(new HtmlEntryPoint(ENTRIES.get(1), "About", 0, false));
        report.missingDependencies.add("assets/missing.css");
        List<String> opened = new ArrayList<>();
        View structure = showDialog(report.displayTitle, () ->
                WebPreviewUiHelper.showProjectStructureDialog(host, report, opened::add));
        instrumentation.runOnMainSync(() -> {
            List<TextView> selectable = new ArrayList<>();
            for (TextView text : all(structure, TextView.class)) {
                if (text.isTextSelectable()) selectable.add(text);
            }
            assertEquals("One selectable report body", 1, selectable.size());
            TextView body = selectable.get(0);
            String text = body.getText().toString();
            assertTrue("Body includes project root", text.contains(report.rootPath));
            assertTrue("Body includes status", text.contains(host.getString(R.string.wp_status_partial)));
            assertTrue("Body includes file counts", text.contains(host.getString(
                    R.string.wp_struct_counts, 2, 1, 0, 0, 0)));
            assertTrue("Body marks the selected entry", text.contains(ENTRIES.get(1) + " ★"));
            assertTrue("Body includes missing dependencies", text.contains("assets/missing.css"));
            assertFont(body, "structure/body");
            TextView open = structure.findViewById(android.R.id.button1);
            assertEquals("Open preview action", host.getString(R.string.wp_action_open_preview),
                    open.getText().toString());
        });
        clickButton(structure, android.R.id.button1);
        assertEquals("Open preview returns the selected entry", List.of(ENTRIES.get(1)), opened);

        // Each independent gate must suppress the open action.
        report.status = DetectionStatus.UNSUPPORTED;
        checkNoOpenAction(report, opened::add);
        report.status = DetectionStatus.SUPPORTED;
        report.selectedEntry = "";
        checkNoOpenAction(report, opened::add);
        report.selectedEntry = ENTRIES.get(1);
        checkNoOpenAction(report, null);
        assertEquals("Closing reports never invokes open", List.of(ENTRIES.get(1)), opened);
    }

    private void checkNoOpenAction(ProjectStructureReport report, Consumer<String> callback) throws Exception {
        View dialog = showDialog(report.displayTitle, () ->
                WebPreviewUiHelper.showProjectStructureDialog(host, report, callback));
        instrumentation.runOnMainSync(() -> {
            View open = dialog.findViewById(android.R.id.button1);
            assertTrue("Open action absent without all prerequisites", open == null || !open.isShown());
        });
        clickButton(dialog, android.R.id.button2);
    }

    private void checkExternalCancellation() throws Exception {
        Uri uri = Uri.parse("https://example.invalid/web-preview-dialog-test");
        IntentFilter filter = new IntentFilter(Intent.ACTION_VIEW);
        filter.addDataScheme("https");
        // Block any accidental navigation as well as counting it; no external app should start.
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(filter, null, true);
        try {
            View external = showDialog(context.getString(R.string.wp_external_link_title), () ->
                    WebPreviewUiHelper.confirmExternalNavigation(host, uri));
            instrumentation.runOnMainSync(() -> {
                TextView message = external.findViewById(android.R.id.message);
                assertEquals("External destination disclosed", host.getString(
                        R.string.wp_external_link_msg, uri.toString()), message.getText().toString());
                assertFont(message, "external/message");
                TextView open = external.findViewById(android.R.id.button1);
                assertEquals("External action label", host.getString(R.string.wp_open_external),
                        open.getText().toString());
            });
            clickButton(external, android.R.id.button2);
            instrumentation.waitForIdleSync();
            assertEquals("Cancel sends no external intent", 0, monitor.getHits());
            await("Host lost focus after cancel", () -> host.hasWindowFocus());
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    private void seedLibrary() {
        alpha = project("alpha", 100, 200);
        beta = project("beta", 300, 400);
        unpreviewed = project("unpreviewed", 900, 0);
        WebPreviewLibrary library = WebPreviewManager.library(context);
        library.addOrUpdate(alpha);
        library.addOrUpdate(beta);
        library.addOrUpdate(unpreviewed);
        assertEquals("Fixture library persisted", 3, WebPreviewManager.library(context).getAllProjects().size());
    }

    private WebProject project(String name, long imported, long previewed) {
        WebProject project = new WebProject("dialog-" + name, name + " fixture", WebProjectType.FOLDER,
                new File(fixtureDirectory, name).getAbsolutePath());
        project.importTimestamp = imported;
        project.lastPreviewedTimestamp = previewed;
        project.entryPointRelativePath = ENTRIES.get(1);
        return project;
    }

    private void configureAppearance(String id, boolean useFont) throws Exception {
        finishHost();
        theme = id;
        customFont = useFont;
        SharedPreferences.Editor edit = prefs.edit().putString(ThemeRegistry.PREF_KEY, id)
                .remove(ThemeRegistry.ACCENT_PREF_KEY).remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY)
                .putBoolean("startup_request_root", false).putBoolean("root_file_ops", false)
                .putString("working_mode", "non_root");
        if (useFont) edit.putString(AppFont.PREF_KEY, fontFile.getAbsolutePath());
        else edit.remove(AppFont.PREF_KEY);
        assertTrue("Appearance preferences saved", edit.commit());
        instrumentation.runOnMainSync(() -> {
            AppFont.invalidate();
            ThemeRegistry.reload(context);
            selectedFont = AppFont.typeface(context);
            if (useFont) {
                assertNotNull("Bundled font loaded", selectedFont);
                assertFalse("Bundled font differs from default", Typeface.DEFAULT.equals(selectedFont));
            } else assertNull("Default font has no override", selectedFont);
        });
    }

    private View showDialog(String title, Runnable show) throws Exception {
        instrumentation.runOnMainSync(show);
        AtomicReference<View> found = new AtomicReference<>();
        await("Dialog did not lay out with 48dp actions: " + title, () -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root.isLayoutRequested() || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || !title.contentEquals(candidate.getText())) continue;
                for (int buttonId : BUTTON_IDS) {
                    View button = root.findViewById(buttonId);
                    if (button != null && button.isShown() && button.getHeight() < dp(48)) return false;
                }
                found.set(root);
                return true;
            }
            return false;
        });
        View dialog = found.get();
        instrumentation.runOnMainSync(() -> {
            assertEquals("Requested built-in theme applied", theme, ThemeRegistry.appliedBaseId(host));
            assertEquals("Requested night configuration", BuiltInThemes.LIGHT_ID.equals(theme)
                            ? Configuration.UI_MODE_NIGHT_NO : Configuration.UI_MODE_NIGHT_YES,
                    host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
            if (BuiltInThemes.BLACK_ID.equals(theme)) {
                assertEquals("Black dialog surface", Color.BLACK, MaterialColors.getColor(dialog,
                        com.google.android.material.R.attr.colorSurface, Color.WHITE));
            }
            assertFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), title + "/title");
            for (int buttonId : BUTTON_IDS) {
                TextView button = dialog.findViewById(buttonId);
                if (button != null && button.isShown()) assertFont(button, title + "/" + buttonId);
            }
        });
        return dialog;
    }

    private void assertFont(TextView text, String role) {
        assertNotNull("Text present: " + role, text);
        Typeface actualTypeface = text.getTypeface();
        String key = theme + "/" + role;
        if (!customFont) {
            // Android may represent an unstyled system font with a null typeface.
            defaultStyles.put(key, actualTypeface == null ? Typeface.NORMAL : actualTypeface.getStyle());
        } else {
            assertNotNull("Custom typeface present: " + role, actualTypeface);
            Integer style = defaultStyles.get(key);
            assertNotNull("Default emphasis captured: " + key, style);
            assertEquals("Emphasis preserved: " + key, style.intValue(), actualTypeface.getStyle());
            assertEquals("Bundled app font: " + key,
                    Typeface.create(selectedFont, style), actualTypeface);
        }
    }

    private void clickItem(View dialog, int position) {
        instrumentation.runOnMainSync(() -> {
            ListView list = only(dialog, ListView.class);
            assertTrue("List click handled", list.performItemClick(rowAt(list, position), position,
                    list.getAdapter().getItemId(position)));
        });
    }

    private static View rowAt(ListView list, int position) {
        View row = list.getChildAt(position - list.getFirstVisiblePosition());
        assertNotNull("Rendered list row " + position, row);
        return row;
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Action present", button);
            assertTrue("Action visible and at least 48dp", button.isShown() && button.getHeight() >= dp(48));
            assertTrue("Action handled", button.performClick());
        });
        awaitDismissed(dialog);
    }

    private void awaitDismissed(View dialog) throws InterruptedException {
        await("Dialog did not dismiss", () -> !dialog.isAttachedToWindow() || !dialog.isShown());
    }

    private void recreateStudioHost() {
        BaseActivity previous = host;
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                WebPreviewStudioActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(() -> host.recreate());
            Activity restored = monitor.waitForActivityWithTimeout(10_000);
            assertNotNull("Studio recreated", restored);
            host = (WebPreviewStudioActivity) restored;
            instrumentation.waitForIdleSync();
            assertTrue("Previous studio instance destroyed", previous.isDestroyed());
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    private void finishHost() throws InterruptedException {
        BaseActivity closing = host;
        if (closing == null) return;
        if (!closing.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (ownerActivity(root) != closing || root == closing.getWindow().peekDecorView()) continue;
                    try {
                        Field field = root.getClass().getDeclaredField("mWindow");
                        field.setAccessible(true);
                        if (!(field.get(root) instanceof Window window)) continue;
                        Window.Callback callback = window.getCallback();
                        while (callback instanceof WindowCallbackWrapper wrapper) callback = wrapper.getWrapped();
                        if (callback instanceof Dialog dialog) dialog.dismiss();
                    } catch (ReflectiveOperationException | RuntimeException ignored) { }
                }
                closing.finishAndRemoveTask();
            });
            await("Host did not finish destroying", closing::isDestroyed);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private static Activity ownerActivity(View root) {
        Context current = root.getContext();
        while (current instanceof ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return current instanceof Activity activity ? activity : null;
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private void await(String description, BooleanSupplier condition) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicBoolean ready = new AtomicBoolean();
            instrumentation.runOnMainSync(() -> ready.set(condition.getAsBoolean()));
            if (ready.get()) return;
            Thread.sleep(50);
        }
        throw new AssertionError(description);
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> views = new ArrayList<>();
        if (type.isInstance(root)) views.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) views.addAll(all(group.getChildAt(i), type));
        }
        return views;
    }

    private void clickHistoryEndIcon(View root, int inputId) {
        instrumentation.runOnMainSync(() -> {
            EditText input = root.findViewById(inputId);
            assertNotNull("Search input present for history end icon", input);
            TextInputLayout layout = fieldLayoutOf(input);
            assertNotNull("Search input inside a TextInputLayout", layout);
            View endIcon = findByContentDescription(layout, context.getString(R.string.history));
            assertNotNull("Search history end icon present", endIcon);
            assertTrue("Search history end icon handled", endIcon.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private View pollHistoryPopup(String query) throws InterruptedException {
        AtomicReference<View> found = new AtomicReference<>();
        await("Search history popup did not show " + query, () -> {
            if (host == null) return false;
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == host.getWindow().peekDecorView() || !root.isShown()) continue;
                for (TextView text : all(root, TextView.class)) {
                    if (query.contentEquals(text.getText())) {
                        found.set(root);
                        return true;
                    }
                }
            }
            return false;
        });
        return found.get();
    }

    private void clickHistoryEntry(View popupRoot, String query) {
        instrumentation.runOnMainSync(() -> {
            ListView list = only(popupRoot, ListView.class);
            assertNotNull("History list adapter present", list.getAdapter());
            int position = -1;
            for (int i = 0; i < list.getCount(); i++) {
                Object item = list.getAdapter().getItem(i);
                if (item instanceof SearchHistoryStore.Item history
                        && query.equals(history.query)) {
                    position = i;
                    break;
                }
            }
            assertTrue("Seeded history entry present: " + query, position >= 0);
            View row = rowAt(list, position);
            assertTrue("History entry click handled", list.performItemClick(row, position,
                    list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
    }

    private boolean historyContains(String key, String query) {
        for (SearchHistoryStore.Item item : ServiceLocator.get().searchHistoryStore().load(key)) {
            if (query.equals(item.query)) return true;
        }
        return false;
    }

    private static View findByContentDescription(View root, String description) {
        if (root == null || description == null) return null;
        CharSequence actual = root.getContentDescription();
        if (actual != null && description.contentEquals(actual)) return root;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByContentDescription(group.getChildAt(i), description);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextInputLayout fieldLayoutOf(View input) {
        View parent = input;
        while (parent != null && !(parent instanceof TextInputLayout)) {
            parent = (View) parent.getParent();
        }
        return (TextInputLayout) parent;
    }

    private static <T extends View> T only(View root, Class<T> type) {
        List<T> views = all(root, type);
        assertEquals("One " + type.getSimpleName(), 1, views.size());
        return views.get(0);
    }

    private static void deleteTree(File directory) throws Exception {
        if (directory == null || !directory.exists()) return;
        try (Stream<Path> paths = Files.walk(directory.toPath())) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new)) Files.delete(path);
        }
        assertFalse("Fixture directory removed", directory.exists());
    }

    private static void restorePreferences(SharedPreferences preferences, Map<String, ?> snapshot) {
        if (snapshot == null) return;
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            String key = entry.getKey();
            if (value instanceof String text) edit.putString(key, text);
            else if (value instanceof Boolean flag) edit.putBoolean(key, flag);
            else if (value instanceof Integer number) edit.putInt(key, number);
            else if (value instanceof Long number) edit.putLong(key, number);
            else if (value instanceof Float number) edit.putFloat(key, number);
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add((String) item);
                edit.putStringSet(key, strings);
            }
        }
        assertTrue("Original preferences restored", edit.commit());
    }
}
