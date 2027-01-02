package io.github.abdu.ui.common.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.textfield.TextInputLayout;
import com.google.gson.JsonObject;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.plugins.themes.LocalThemes;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePackContracts;
import io.github.abdu.plugins.themes.ThemePacks;
import io.github.abdu.ui.common.views.ColorWheelView;
import io.github.abdu.ui.main.LauncherIcons;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemePackPaletteTestActivity;

/** Real imports, color OK/Reset, asynchronous editor Save, and the reopened saved draft. */
@SdkSuppress(minSdkVersion = 29)
public class ThemeEditorPersistenceInstrumentedTest {
    private static final String TAG = "ThemePersistenceTest";
    private static final String SCRIM = "wallpaper_scrim";
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Set<String> themeIds = new LinkedHashSet<>();
    private Context context;
    private String previousTheme;
    private String previousLauncher;
    private ThemePackPaletteTestActivity activity;
    private LocalThemes.Draft draft;
    private View editorRoot;
    private View colorRoot;
    private View scrimChip;

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Run only with the isolated editorRegressionBuild",
                context.getPackageName().endsWith(".editorregression"));
        phase("setUp");
        previousTheme = ThemeRegistry.getCurrentId(context);
        previousLauncher = LauncherIcons.selection(context);
        ThemePacks.deactivate(context);
        instrumentation.runOnMainSync(() ->
                ThemeRegistry.setCurrentId(context, BuiltInThemes.LIGHT_ID));
    }

    @After public void tearDown() {
        if (context == null || !context.getPackageName().endsWith(".editorregression")) return;
        phase("tearDown: close windows");
        instrumentation.runOnMainSync(() -> {
            cancelIfAttached(colorRoot);
            cancelIfAttached(editorRoot);
            if (activity != null) activity.finish();
        });
        phase("tearDown: delete fixtures");
        LocalThemes.discard(draft);
        if (draft != null && draft.key != null) themeIds.add("local." + draft.key);
        for (String id : themeIds) LocalThemes.delete(context, id);
        ThemePacks.deactivate(context);
        instrumentation.runOnMainSync(() -> {
            if (previousTheme != null) ThemeRegistry.setCurrentId(context, previousTheme);
            LauncherIcons.setSelection(context, previousLauncher);
        });
        phase("tearDown: complete");
    }

    @Test public void importedScrimEditsAndResetSurviveEditorSaveReopen() throws Exception {
        JsonObject document = new JsonObject();
        document.addProperty("format", 1);
        document.addProperty("type", "mp-manager-theme");
        document.addProperty("name", "Imported scrim regression");
        document.addProperty("dark", true);
        document.addProperty("accent", "#FFAABBCC");
        document.addProperty("scrim", "#B3123456");
        document.addProperty("wallpaperScope", "all");
        document.addProperty("launcherId", "violet");
        JsonObject colors = new JsonObject();
        int index = 1;
        for (String token : ThemePackContracts.COLOR_TOKENS) {
            colors.addProperty(token, hex(0xFF102000 + index++));
        }
        // The document's scrim field keeps its established precedence over this token.
        colors.addProperty(SCRIM, "#55112233");
        document.add("colors", colors);
        JsonObject syntax = new JsonObject();
        for (String category : ThemePackContracts.EDITOR_SYNTAX_CATEGORIES) {
            syntax.addProperty(category, hex(0xFF304000 + index++));
        }
        document.add("editorSyntax", syntax);
        JsonObject images = new JsonObject();
        String png = pngBase64();
        images.addProperty("wallpaper", png);
        images.addProperty("folder_dark", png);
        document.add("images", images);

        LocalThemes.ImportResult imported = importDocument(document.toString()
                .getBytes(StandardCharsets.UTF_8));
        assertEquals(Integer.valueOf(0xB3123456), imported.theme.scrim);
        assertEquals(imported.theme.scrim, imported.theme.colors.get(SCRIM));
        assertEquals(ThemePackContracts.COLOR_TOKENS.length, imported.theme.colors.size());
        assertEquals(ThemePackContracts.EDITOR_SYNTAX_CATEGORIES.length,
                imported.theme.editorSyntax.size());
        exerciseScrim(LocalThemes.draftFrom(context, imported.theme.id));
        assertNull("Editor Save does not activate an imported local theme", ThemePacks.active(context));
        phase("imported: complete");
    }

    @Test public void providerScrimEditsAndResetSurviveEditorSaveReopen() throws Exception {
        phase("provider: discover and import");
        ThemePacks.Entry sample = null;
        for (ThemePacks.Entry entry : ThemePacks.discover(context)) {
            if ("com.example.mpthemesample".equals(entry.packageName)) sample = entry;
        }
        assertNotNull("Install samples/theme-sample before running this test", sample);
        assertTrue("Import the actual provider row and artwork", ThemePacks.importAndSelect(context, sample));
        phase("provider: imported");
        ThemePacks.Snapshot provider = ThemePacks.active(context);
        assertNotNull(provider);
        assertNotNull("Regression requires a nonnull provider scrim field", provider.scrim);
        assertEquals(provider.scrim, provider.colors.get(SCRIM));
        assertNotNull(provider.wallpaper);
        assertTrue(provider.iconFiles.containsKey("folder_dark"));

        exerciseScrim(LocalThemes.draftFromSnapshot(context, provider));

        ThemePacks.invalidateCachedSnapshot();
        ThemePacks.Snapshot stillSelected = ThemePacks.active(context);
        assertNotNull(stillSelected);
        assertEquals("Saving the local copy keeps the provider selected", provider.packageName,
                stillSelected.packageName);
        assertTrue("Editing a copy preserves the provider snapshot", provider.sameState(stillSelected));
        assertEquals(provider.revision, stillSelected.revision);
        phase("provider: complete");
    }

    private void exerciseScrim(LocalThemes.Draft source) throws Exception {
        draft = source;
        assertNotNull("Start with the field that used to overwrite editor changes", draft.scrim);
        assertEquals(draft.scrim, draft.colors.get(SCRIM));
        Map<String, Integer> colors = new LinkedHashMap<>(draft.colors);
        Map<String, Integer> syntax = new LinkedHashMap<>(draft.editorSyntax);
        showEditor();

        openScrim();
        assertHex(hex(draft.scrim));
        setHex("#80334455");
        assertEquals("Pending hex leaves the draft untouched", colors, draft.colors);
        assertEquals(colors.get(SCRIM), draft.scrim);
        resolveColor(android.R.id.button2);
        assertEquals("Cancel preserves the scrim field", colors.get(SCRIM), draft.scrim);

        openScrim();
        setHex("#80334455");
        resolveColor(android.R.id.button1);
        colors.put(SCRIM, 0x80334455);
        assertEquals("OK synchronizes the field used by LocalThemes.save", colors.get(SCRIM), draft.scrim);
        assertEquals(colors, draft.colors);
        LocalThemes.LocalTheme edited = saveAndReopen();
        assertSaved(edited, colors, syntax);
        assertRoundTrip(edited, colors, syntax);

        openScrim();
        assertHex("#80334455");
        setHex("#00000000");
        resolveColor(android.R.id.button1);
        colors.put(SCRIM, 0);
        LocalThemes.LocalTheme transparent = saveAndReopen();
        assertSaved(transparent, colors, syntax);
        assertEquals("An explicit transparent scrim is distinct from Reset", Integer.valueOf(0),
                transparent.scrim);
        assertEquals(edited.wallpaper, transparent.wallpaper);
        assertEquals(edited.preview, transparent.preview);
        assertEquals(edited.iconFiles, transparent.iconFiles);

        openScrim();
        assertHex("#00000000");
        setHex("#FFABCDEF");
        resolveColor(android.R.id.button3);
        colors.remove(SCRIM);
        LocalThemes.LocalTheme reset = saveAndReopen();
        assertSaved(reset, colors, syntax);
        assertNull("Reset clears the saved field as well as the token", reset.scrim);
        assertFalse(reset.colors.containsKey(SCRIM));
        assertEquals(edited.wallpaper, reset.wallpaper);
        assertEquals(edited.preview, reset.preview);
        assertEquals(edited.iconFiles, reset.iconFiles);
        assertRoundTrip(reset, colors, syntax);

        openScrim();
        assertHex("#FF6750A4");
        instrumentation.runOnMainSync(() -> assertEquals("Reopened Reset stays unset",
                View.GONE, colorRoot.findViewById(android.R.id.button3).getVisibility()));
        resolveColor(android.R.id.button2);
    }

    private void assertSaved(LocalThemes.LocalTheme saved, Map<String, Integer> colors,
                             Map<String, Integer> syntax) {
        assertEquals(colors.get(SCRIM), saved.scrim);
        assertEquals("Every other color token survives", colors, saved.colors);
        assertEquals("Syntax categories stay independent", syntax, saved.editorSyntax);
        assertEquals(draft.name, saved.name);
        assertEquals(Boolean.valueOf(draft.dark), saved.dark);
        assertEquals(draft.accent, saved.accent);
        assertEquals(draft.wallpaperScope, saved.wallpaperScope);
        assertEquals(draft.launcherId, saved.launcherId);
        assertNotNull("Saving scrim keeps wallpaper artwork", saved.wallpaper);
        assertTrue(saved.wallpaper.isFile());
        assertEquals(draft.hasPreview(), saved.preview != null);
        if (saved.preview != null) assertTrue(saved.preview.isFile());
        assertEquals(draft.retainedIconKeys(), saved.iconFiles.keySet());
        assertNotNull("Variant artwork survives", saved.iconFiles.get("folder_dark"));
        assertTrue(saved.iconFiles.get("folder_dark").isFile());
        LocalThemes.Draft reopened = LocalThemes.draftFrom(context, saved.id);
        assertEquals(colors.get(SCRIM), reopened.scrim);
        assertEquals(colors, reopened.colors);
        assertEquals(syntax, reopened.editorSyntax);
    }

    private void assertRoundTrip(LocalThemes.LocalTheme saved, Map<String, Integer> colors,
                                 Map<String, Integer> syntax) {
        phase("document: export " + saved.id);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(LocalThemes.exportTheme(context, saved, output));
        LocalThemes.ImportResult imported = importDocument(output.toByteArray());
        assertSaved(imported.theme, colors, syntax);
        assertEquals(saved.iconFiles.keySet(), imported.theme.iconFiles.keySet());
    }

    private LocalThemes.ImportResult importDocument(byte[] document) {
        phase("document: import " + document.length + " bytes");
        LocalThemes.ImportResult result = LocalThemes.importTheme(context,
                new ByteArrayInputStream(document));
        assertNotNull("Import failed: " + result.error, result.theme);
        themeIds.add(result.theme.id);
        assertFalse(result.rejected);
        phase("document: imported " + result.theme.id);
        return result;
    }

    private void showEditor() throws Exception {
        // This host applies the real theme without inflating the unrelated gallery controls.
        phase("host: launch");
        activity = (ThemePackPaletteTestActivity) instrumentation.startActivitySync(
                new Intent(context, ThemePackPaletteTestActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        View[] hostRoot = {null};
        instrumentation.runOnMainSync(() -> hostRoot[0] = activity.getWindow().getDecorView());
        awaitWindowReady(hostRoot[0], "host");
        phase("editor: show");
        Method show = ThemeEditorDialog.class.getDeclaredMethod("showEditor", AppCompatActivity.class,
                ExternalSettingLauncher.class, LauncherIconChoices.class, Runnable.class, LocalThemes.Draft.class);
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(null, activity, null, null, null, draft);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        bindEditor();
    }

    private void bindEditor() {
        editorRoot = awaitWindow(false);
        instrumentation.runOnMainSync(() -> {
            TextView caption = findText(editorRoot, activity.getString(R.string.theme_editor_color_scrim));
            assertNotNull("Editor exposes the wallpaper scrim chip", caption);
            scrimChip = (View) caption.getParent();
        });
        phase("editor: ready");
    }

    private void openScrim() {
        phase("scrim: open");
        instrumentation.runOnMainSync(() -> assertTrue(scrimChip.performClick()));
        colorRoot = awaitWindow(true);
        phase("scrim: ready");
    }

    private void setHex(String value) {
        phase("scrim: enter " + value);
        instrumentation.runOnMainSync(() -> find(colorRoot, TextInputLayout.class)
                .getEditText().setText(value));
    }

    private void assertHex(String value) {
        instrumentation.runOnMainSync(() -> assertEquals(value,
                String.valueOf(find(colorRoot, TextInputLayout.class).getEditText().getText())));
    }

    private void resolveColor(int action) {
        phase("scrim: resolve action " + action);
        View resolved = colorRoot;
        instrumentation.runOnMainSync(() -> assertTrue(resolved.findViewById(action).performClick()));
        awaitDetached(resolved);
        colorRoot = null;
        awaitWindowReady(editorRoot, "editor after scrim action");
        phase("scrim: resolved");
    }

    private LocalThemes.LocalTheme saveAndReopen() {
        phase("editor: save");
        View previous = editorRoot;
        instrumentation.runOnMainSync(() ->
                assertTrue(previous.findViewById(android.R.id.button1).performClick()));
        awaitDetached(previous);
        assertNotNull("Editor Save assigns a local key", draft.key);
        String id = "local." + draft.key;
        themeIds.add(id);
        bindEditor();
        LocalThemes.LocalTheme saved = LocalThemes.read(context, id);
        assertNotNull("Read the actual committed snapshot", saved);
        phase("editor: reopened " + id + " revision " + saved.revision);
        return saved;
    }

    private View awaitWindow(boolean color) {
        View[] found = {null};
        long deadline = SystemClock.uptimeMillis() + 10000;
        while (found[0] == null && SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (!root.isShown() || root.findViewById(android.R.id.button1) == null) continue;
                    if (color ? find(root, ColorWheelView.class) != null
                            : findText(root, activity.getString(R.string.theme_editor_save)) != null) {
                        found[0] = root;
                    }
                }
            });
            if (found[0] == null) SystemClock.sleep(20);
        }
        assertNotNull("Expected theme editor window", found[0]);
        awaitWindowReady(found[0], color ? "scrim" : "editor");
        return found[0];
    }

    private void awaitWindowReady(View root, String name) {
        boolean[] ready = {false};
        long deadline = SystemClock.uptimeMillis() + 10000;
        while (!ready[0] && SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> ready[0] = root.isAttachedToWindow()
                    && root.isShown() && root.isLaidOut() && root.hasWindowFocus());
            if (!ready[0]) SystemClock.sleep(20);
        }
        assertTrue(name + " window has layout and focus", ready[0]);
    }

    private void awaitDetached(View root) {
        boolean[] attached = {true};
        long deadline = SystemClock.uptimeMillis() + 10000;
        while (attached[0] && SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (attached[0]) SystemClock.sleep(20);
        }
        assertFalse("Resolved editor window closes", attached[0]);
    }

    private static void phase(String message) {
        Log.i(TAG, SystemClock.uptimeMillis() + " " + message);
    }

    private static void cancelIfAttached(View root) {
        if (root != null && root.isAttachedToWindow()) root.findViewById(android.R.id.button2).performClick();
    }

    private static String hex(int color) {
        return String.format(Locale.ROOT, "#%08X", color);
    }

    private static String pngBase64() {
        Bitmap bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(0xFF119955);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
        bitmap.recycle();
        return Base64.getEncoder().encodeToString(output.toByteArray());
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

    private static TextView findText(View view, String text) {
        if (view instanceof TextView label && text.contentEquals(label.getText())) return label;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }
}
