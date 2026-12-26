package io.github.abdurazaaqmohammed.feature.translation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;
import androidx.preference.PreferenceManager;

import com.google.android.material.color.MaterialColors;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.TranslationModeActivity;

/**
 * TranslationMode page chrome (Wave E, guarded modder tree, page only):
 * list-row minimum height and app-font row text, plus the bottom-bar
 * targets/labels already fixed at 48dp in the layout XML.
 * <p>
 * Row state colors resolve theme tokens (pending translations via
 * `diffAdded`, the untranslated dash via `colorOnSurfaceVariant`).
 * Selection-mode chrome, large-font behavior beyond the 1.3
 * row/bottom checks here, and real TalkBack acceptance remain open.
 */
@SdkSuppress(minSdkVersion = 29)
public class TranslationPageChromeInstrumentedTest {

    private static final String[] VALUES = {
            "Apple", "Banana", "Cherry", "Delta", "Eagle", "Forest", "Garden",
            "Harbor", "Island", "Jungle", "Kitten", "Lemon", "Mango", "Nectar",
            "Ocean", "Penguin", "Quilt", "River", "Sunset", "Tiger", "Umber",
            "Violet", "Walnut", "Xenon", "Yellow", "Zebra", "Anchor", "Breeze",
            "Cinder", "Dune"
    };

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedPreferences hintPrefs;
    private boolean hintHad;
    private boolean hintBefore;
    private SharedPreferences translationPrefs;
    private boolean filterHad;
    private boolean filterBefore;
    private boolean lastFilterHad;
    private String lastFilterBefore;
    private String savedFontScale;
    private TranslationModeActivity host;
    private File fixtureDir;
    private File fixtureFile;
    private File fontFile;
    private String fixtureJson;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        try {
            savedFontScale = shellRead("settings get system font_scale");
        } catch (Exception ignored) {
            savedFontScale = "1.0";
        }
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fixtureDir = new File(context.getFilesDir(), "translation-pagechrome-fixture");
        fixtureFile = new File(fixtureDir, "strings.json");
        fontFile = new File(context.getFilesDir(), "translation-pagechrome-font.ttf");
        fixtureJson = buildFixtureJson();
        if (fontFile.exists()) fontFile.delete();
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath());
        }
        // BaseActivity may redirect to the All-files-access settings page
        // without this grant, detaching any chrome shown from it.
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        // Suppress the post-load long-press hint dialog so it cannot mask the
        // page chrome; restore the previous value in tearDown.
        hintPrefs = context.getSharedPreferences(
                EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE);
        String hintKey = EditorLongPressHints.prefKey("translation_mode");
        hintHad = hintPrefs.contains(hintKey);
        hintBefore = hintPrefs.getBoolean(hintKey, false);
        instrumentation.runOnMainSync(() -> assertTrue(hintPrefs.edit()
                .putBoolean(hintKey, true).commit()));
        // Ensure the noise filter defaults on; restore both keys afterwards.
        translationPrefs = context.getSharedPreferences("translation_prefs", Context.MODE_PRIVATE);
        filterHad = translationPrefs.contains("translation_filter_non_translatable");
        filterBefore = translationPrefs.getBoolean("translation_filter_non_translatable", true);
        lastFilterHad = translationPrefs.contains("translation_last_filter");
        lastFilterBefore = translationPrefs.getString("translation_last_filter", null);
        instrumentation.runOnMainSync(() -> assertTrue(translationPrefs.edit()
                .remove("translation_filter_non_translatable")
                .remove("translation_last_filter").commit()));
        resetFixture();
    }

    @After public void tearDown() throws Exception {
        closeHost();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (hintPrefs != null) {
            String hintKey = EditorLongPressHints.prefKey("translation_mode");
            SharedPreferences.Editor edit = hintPrefs.edit();
            if (hintHad) edit.putBoolean(hintKey, hintBefore);
            else edit.remove(hintKey);
            edit.commit();
        }
        if (translationPrefs != null) {
            SharedPreferences.Editor edit = translationPrefs.edit();
            if (filterHad) edit.putBoolean("translation_filter_non_translatable", filterBefore);
            else edit.remove("translation_filter_non_translatable");
            if (lastFilterHad) edit.putString("translation_last_filter", lastFilterBefore);
            else edit.remove("translation_last_filter");
            edit.commit();
        }
        deleteTree(fixtureDir);
        if (fontFile != null) fontFile.delete();
    }

    @Test public void pageChromeAcrossThemes() throws Exception {
        byte[] fixtureBefore = Files.readAllBytes(fixtureFile.toPath());
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme);
            int n = pollLoaded();
            assertEquals("Loaded count", 30, n);
            pollSubtitleExact("0/30", 15_000);

            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                CharSequence subtitle = host.getSupportActionBar() == null ? null
                        : host.getSupportActionBar().getSubtitle();
                assertEquals("Toolbar subtitle", "0/30",
                        subtitle == null ? null : subtitle.toString().trim());
                TextView[] titleSubtitle = findToolbarTitleAndSubtitle(host);
                assertNotNull("Toolbar title view", titleSubtitle[0]);
                assertNotNull("Toolbar subtitle view", titleSubtitle[1]);
                assertAppFont(titleSubtitle[0], "toolbar title");
                assertAppFont(titleSubtitle[1], "toolbar subtitle");
            });

            pollBottomButton48(R.id.btn_select_all);
            pollBottomButton48(R.id.btn_invert);
            pollBottomButton48(R.id.btn_translate);
            pollBottomButton48(R.id.btn_jump);
            pollBottomButton48(R.id.btn_untranslated);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Select-all content description",
                        host.getString(R.string.translation_select_all),
                        String.valueOf(bottomButton(R.id.btn_select_all)
                                .getContentDescription()));
                assertEquals("Invert content description",
                        host.getString(R.string.translation_invert),
                        String.valueOf(bottomButton(R.id.btn_invert)
                                .getContentDescription()));
                assertEquals("Auto-translate content description",
                        host.getString(R.string.translation_auto),
                        String.valueOf(bottomButton(R.id.btn_translate)
                                .getContentDescription()));
                assertEquals("Jump content description",
                        host.getString(R.string.translation_jump),
                        String.valueOf(bottomButton(R.id.btn_jump)
                                .getContentDescription()));
                assertEquals("Untranslated content description",
                        host.getString(R.string.translation_show_untranslated),
                        String.valueOf(bottomButton(R.id.btn_untranslated)
                                .getContentDescription()));
            });

            pollRow48(0);
            RecyclerView.ViewHolder holder = rowAt(0);
            String[] capturedOriginal = {null};
            instrumentation.runOnMainSync(() -> {
                TextView original = holder.itemView.findViewById(R.id.string_original);
                TextView translation = holder.itemView.findViewById(R.id.string_translation);
                assertNotNull("Row original present", original);
                assertNotNull("Row translation present", translation);
                capturedOriginal[0] = original.getText() == null ? null
                        : original.getText().toString();
                assertEquals("Row translation dash", "\u2014",
                        translation.getText() == null ? null
                                : translation.getText().toString());
                assertAppFont(original, "row original");
                assertAppFont(translation, "row translation");
            });
            assertEquals("First row original captured from holder", VALUES[0],
                    capturedOriginal[0]);
            closeHost();
            assertTrue("Fixture JSON bytes unchanged for " + theme,
                    Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
        }
        assertTrue("Fixture JSON bytes unchanged after all themes",
                Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
    }

    @Test public void rowStateColorsResolveThemeTokens() throws Exception {
        openHost(BuiltInThemes.DARK_ID);
        assertEquals("Loaded count", 30, pollLoaded());
        pollRow48(0);
        RecyclerView.ViewHolder holder = rowAt(0);
        int[] dashColor = {-1};
        int[] expectedHint = {-1};
        int[] expectedModified = {-1};
        instrumentation.runOnMainSync(() -> {
            TextView translation =
                    holder.itemView.findViewById(R.id.string_translation);
            assertNotNull("Row translation present", translation);
            assertEquals("Row translation dash", "\u2014",
                    translation.getText().toString());
            dashColor[0] = translation.getCurrentTextColor();
            expectedHint[0] = MaterialColors.getColor(holder.itemView.getContext(),
                    com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF9E9E9E);
            expectedModified[0] = MaterialColors.getColor(holder.itemView.getContext(),
                    R.attr.diffAdded, 0xFF2E7D32);
        });
        assertEquals("Dash row uses the colorOnSurfaceVariant token",
                expectedHint[0], dashColor[0]);
        assertNotEquals("Dash row no longer uses the gray hint literal under dark",
                0xFF9E9E9E, dashColor[0]);

        Field adapterField = TranslationModeActivity.class.getDeclaredField("adapter");
        adapterField.setAccessible(true);
        Object adapter = adapterField.get(host);
        assertNotNull("Adapter present", adapter);
        Method setTranslation = adapter.getClass().getMethod(
                "setTranslation", String.class, String.class);
        instrumentation.runOnMainSync(() -> {
            try {
                setTranslation.invoke(adapter, VALUES[0], "probe-pending");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        instrumentation.waitForIdleSync();

        long deadline = SystemClock.uptimeMillis() + 15_000;
        String[] seenText = {null};
        int[] pendingColor = {-1};
        while (SystemClock.uptimeMillis() < deadline) {
            RecyclerView.ViewHolder rebound = rowAt(0);
            instrumentation.runOnMainSync(() -> {
                TextView translation =
                        rebound.itemView.findViewById(R.id.string_translation);
                seenText[0] = translation.getText() == null ? null
                        : translation.getText().toString();
                pendingColor[0] = translation.getCurrentTextColor();
            });
            if ("probe-pending".contentEquals(seenText[0])) break;
            Thread.sleep(150);
        }
        assertEquals("Pending translation shown in row", "probe-pending", seenText[0]);
        assertEquals("Pending row uses the diffAdded token",
                expectedModified[0], pendingColor[0]);
        closeHost();
    }

    @Test public void largeFontRowsAndRecreationScroll() throws Exception {
        shellRead("settings put system font_scale 1.3");
        try {
            awaitFontScale(1.3f);
            openHost(BuiltInThemes.DARK_ID);
            int n = pollLoaded();
            assertEquals("Loaded count at large font", 30, n);
            pollSubtitleExact("0/30", 15_000);

            pollRow48(0);
            pollBottomButton48(R.id.btn_select_all);
            pollBottomButton48(R.id.btn_invert);
            pollBottomButton48(R.id.btn_translate);
            pollBottomButton48(R.id.btn_jump);
            pollBottomButton48(R.id.btn_untranslated);

            instrumentation.runOnMainSync(() -> {
                RecyclerView list = host.findViewById(R.id.translation_list);
                assertNotNull("Translation list present", list);
                list.scrollToPosition(25);
            });
            instrumentation.waitForIdleSync();
            int settledFirst = pollFirstVisibleCapture(25, 15_000);
            assertTrue("List scrolled at large font (firstVisible moved off 0)",
                    settledFirst > 0);

            // Recreate manually while still at font scale 1.3 (same-config
            // recreation, single instance). Do not restore font_scale here:
            // a shell font-scale change triggers a config-change recreation
            // that races this manual recreate() and can leave host pointing
            // at an intermediate destroyed instance stuck on "Loading".
            // The saved scale is restored in finally/tearDown, after close.
            Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                    TranslationModeActivity.class.getName(), null, false);
            try {
                final TranslationModeActivity current = host;
                instrumentation.runOnMainSync(current::recreate);
                android.app.Activity restored =
                        instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
                assertNotNull("Host recreated", restored);
                assertTrue("Restored host type",
                        restored instanceof TranslationModeActivity);
                host = (TranslationModeActivity) restored;
                // Belt-and-suspenders for any stray recreation: never leave
                // host pointing at a destroyed instance.
                int attempts = 0;
                while (host.isDestroyed() && attempts < 3) {
                    attempts++;
                    restored = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
                    assertNotNull("Host recreated (attempt " + attempts + ")", restored);
                    assertTrue("Restored host type",
                            restored instanceof TranslationModeActivity);
                    host = (TranslationModeActivity) restored;
                }
            } finally {
                instrumentation.removeMonitor(monitor);
            }
            instrumentation.waitForIdleSync();
            int restoredCount = pollLoaded();
            assertEquals("Loaded count after recreation", 30, restoredCount);
            pollFirstVisible(settledFirst, 15_000);
            instrumentation.runOnMainSync(() -> {
                TextView[] titleSubtitle = findToolbarTitleAndSubtitle(host);
                assertNotNull("Toolbar title view after recreation", titleSubtitle[0]);
                assertAppFont(titleSubtitle[0], "toolbar title after recreation");
            });
            closeHost();
        } finally {
            try {
                shellRead("settings put system font_scale " + fontScaleRestore());
                Thread.sleep(300);
            } catch (Exception ignored) {
            }
        }
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (TranslationModeActivity) instrumentation.startActivitySync(new Intent(context,
                TranslationModeActivity.class)
                .putExtra(TranslationModeActivity.EXTRA_JSON_FILE,
                        fixtureFile.getAbsolutePath())
                .putExtra(TranslationModeActivity.EXTRA_JSON_TITLE, "Fixture")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private View bottomButton(int resId) {
        View button = host.findViewById(resId);
        assertNotNull("Bottom button present: " + resId, button);
        return button;
    }

    private RecyclerView.ViewHolder rowAt(int position) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        RecyclerView.ViewHolder[] found = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                found[0] = null;
                RecyclerView list = host.findViewById(R.id.translation_list);
                if (list != null) {
                    found[0] = list.findViewHolderForAdapterPosition(position);
                }
            });
            if (found[0] != null) return found[0];
            Thread.sleep(100);
        }
        fail("Timed out waiting for row holder at " + position);
        return null;
    }

    private int pollLoaded() throws Exception {
        Pattern pattern = Pattern.compile("^0/(\\d+)$");
        long deadline = SystemClock.uptimeMillis() + 30_000;
        int[] found = {-1};
        String[] last = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                found[0] = -1;
                CharSequence subtitle = null;
                if (host != null && host.getSupportActionBar() != null) {
                    subtitle = host.getSupportActionBar().getSubtitle();
                }
                last[0] = subtitle == null ? null : subtitle.toString().trim();
                if (last[0] != null) {
                    Matcher matcher = pattern.matcher(last[0]);
                    if (matcher.matches()) found[0] = Integer.parseInt(matcher.group(1));
                }
            });
            if (found[0] > 0) return found[0];
            Thread.sleep(200);
        }
        fail("Timed out waiting for loaded subtitle 0/N; last=" + last[0]);
        return -1;
    }

    private void pollSubtitleExact(String expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String[] last = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                CharSequence subtitle = null;
                if (host != null && host.getSupportActionBar() != null) {
                    subtitle = host.getSupportActionBar().getSubtitle();
                }
                last[0] = subtitle == null ? null : subtitle.toString().trim();
            });
            if (expected.equals(last[0])) return;
            Thread.sleep(200);
        }
        fail("Timed out waiting for subtitle " + expected + "; last=" + last[0]);
    }

    private void pollBottomButton48(int resId) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] tall = {false};
        int[] lastHeight = {-1};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                View button = host == null ? null : host.findViewById(resId);
                lastHeight[0] = button == null ? -1 : button.getHeight();
                tall[0] = button != null && button.getHeight() >= dp(48);
            });
            if (tall[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Bottom button keeps a 48dp target: " + resId
                + " (last height " + lastHeight[0] + ")", tall[0]);
    }

    private void pollRow48(int position) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] tall = {false};
        int[] lastHeight = {-1};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                tall[0] = false;
                lastHeight[0] = -1;
                RecyclerView list = host == null ? null
                        : host.findViewById(R.id.translation_list);
                if (list != null) {
                    RecyclerView.ViewHolder holder =
                            list.findViewHolderForAdapterPosition(position);
                    if (holder != null) {
                        lastHeight[0] = holder.itemView.getHeight();
                        tall[0] = holder.itemView.getHeight() >= dp(48);
                    }
                }
            });
            if (tall[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Row keeps a 48dp target at " + position
                + " (last height " + lastHeight[0] + ")", tall[0]);
    }

    private int pollFirstVisibleCapture(int targetPos, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        int[] first = {-1};
        int[] last = {-1};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                first[0] = -1;
                last[0] = -1;
                RecyclerView list = host.findViewById(R.id.translation_list);
                if (list != null
                        && list.getLayoutManager() instanceof LinearLayoutManager manager) {
                    first[0] = manager.findFirstVisibleItemPosition();
                    last[0] = manager.findLastVisibleItemPosition();
                }
            });
            if (first[0] > 0 && first[0] <= targetPos && last[0] >= targetPos) {
                return first[0];
            }
            Thread.sleep(100);
        }
        fail("Timed out waiting for visible spread to contain " + targetPos
                + "; first=" + first[0] + ", last=" + last[0]);
        return -1;
    }

    private void pollFirstVisible(int expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        int[] actual = {-1};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                actual[0] = -1;
                RecyclerView list = host == null ? null
                        : host.findViewById(R.id.translation_list);
                if (list != null
                        && list.getLayoutManager() instanceof LinearLayoutManager manager) {
                    actual[0] = manager.findFirstVisibleItemPosition();
                }
            });
            if (actual[0] == expected) return;
            Thread.sleep(100);
        }
        assertEquals("First visible position", expected, actual[0]);
    }

    private void awaitFontScale(float expected) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        float scale = 0f;
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.waitForIdleSync();
            scale = context.getResources().getConfiguration().fontScale;
            if (Math.abs(scale - expected) <= 0.01f) return;
            Thread.sleep(50);
        }
        assertEquals("System delivered the requested font scale", expected, scale, 0.01f);
    }

    private String fontScaleRestore() {
        return (savedFontScale == null || savedFontScale.isEmpty()
                || "null".equals(savedFontScale)) ? "1.0" : savedFontScale;
    }

    private void assertAppFont(TextView view, String role) {
        Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        Typeface actual = view.getTypeface();
        int style = actual == null ? Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    /**
     * Title/subtitle TextViews of the first toolbar in the decor subtree
     * (RecyclerView descent skipped), identified by direct-child text match
     * against the toolbar's own title/subtitle. Returns {title, subtitle},
     * either of which may be null. Call on the main thread.
     */
    private TextView[] findToolbarTitleAndSubtitle(TranslationModeActivity host) {
        View decor = host.getWindow() == null ? null : host.getWindow().getDecorView();
        Toolbar toolbar = findFirstToolbar(decor);
        TextView[] found = {null, null};
        if (toolbar == null) return found;
        for (int i = 0; i < toolbar.getChildCount(); i++) {
            View child = toolbar.getChildAt(i);
            if (!(child instanceof TextView textView)) continue;
            if (found[0] == null && TextUtils.equals(toolbar.getTitle(), textView.getText())) {
                found[0] = textView;
            } else if (found[1] == null
                    && TextUtils.equals(toolbar.getSubtitle(), textView.getText())) {
                found[1] = textView;
            }
        }
        return found;
    }

    private Toolbar findFirstToolbar(View view) {
        if (view == null || view instanceof RecyclerView) return null;
        if (view instanceof Toolbar toolbar) return toolbar;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                Toolbar found = findFirstToolbar(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private void resetFixture() throws Exception {
        if (!fixtureDir.isDirectory()) Files.createDirectories(fixtureDir.toPath());
        Files.write(fixtureFile.toPath(), fixtureJson.getBytes(StandardCharsets.UTF_8));
    }

    private static String buildFixtureJson() {
        StringBuilder json = new StringBuilder("{");
        for (int i = 0; i < VALUES.length; i++) {
            if (i > 0) json.append(',');
            json.append("\"k");
            if (i + 1 < 10) json.append('0');
            json.append(i + 1).append("\":\"").append(VALUES[i]).append('"');
        }
        return json.append('}').toString();
    }

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(all(group.getChildAt(i), type));
            }
        }
        return result;
    }

    private static void deleteTree(File directory) {
        if (directory == null || !directory.exists()) return;
        File[] children = directory.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        directory.delete();
    }

    private String shellRead(String command) throws Exception {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            int read;
            StringBuilder out = new StringBuilder();
            while ((read = input.read(buffer)) != -1) out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            return out.toString().trim();
        }
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean flag) edit.putBoolean(entry.getKey(), flag);
            else if (value instanceof Integer number) edit.putInt(entry.getKey(), number);
            else if (value instanceof Long number) edit.putLong(entry.getKey(), number);
            else if (value instanceof Float number) edit.putFloat(entry.getKey(), number);
            else if (value instanceof String text) edit.putString(entry.getKey(), text);
            else if (value instanceof java.util.Set<?> set) {
                java.util.Set<String> strings = new java.util.HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
