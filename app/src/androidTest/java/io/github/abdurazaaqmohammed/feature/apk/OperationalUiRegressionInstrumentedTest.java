package io.github.abdurazaaqmohammed.feature.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSpecs;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkResObfuscateResult;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * Fixed page-operation and page-layout regression checks.
 *
 * Every test drives real screens and domain ports through user-visible entry points,
 * asserting operational outcomes (files written, packages read, round-trips, errors
 * surfaced) and page-UI skeleton rules (controls in expected screen regions, menu order,
 * non-overlapping rows, widgets inside dialog bounds). No reflection on private members.
 */
@SdkSuppress(minSdkVersion = 29)
public class OperationalUiRegressionInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private final List<Activity> openedActivities = new ArrayList<>();
    private File fixtureDir;
    private File fixtureApk;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shell("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(AppFont::invalidate);

        fixtureDir = new File(context.getExternalFilesDir(null), "ui-operational-regression");
        deleteTree(fixtureDir);
        if (!fixtureDir.exists() && !fixtureDir.mkdirs()) throw new IllegalStateException("mkdirs failed");
        fixtureApk = new File(fixtureDir, "fixture.apk");
        try (InputStream in = instrumentation.getContext().getAssets().open("aapt2-fixture.apk");
             FileOutputStream out = new FileOutputStream(fixtureApk)) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        }
        assertTrue(fixtureApk.isFile());
    }

    @After public void tearDown() throws Exception {
        // Finish activities first so their owned dialogs close without clicking positive buttons.
        for (Activity activity : openedActivities) {
            if (activity != null && !activity.isDestroyed()) {
                instrumentation.runOnMainSync(activity::finish);
            }
        }
        openedActivities.clear();
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
        }
        instrumentation.waitForIdleSync();
        closeAllDialogs();
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        deleteTree(fixtureDir);
    }

    // ------------------------------------------------------------------
    // 1. Main file page skeleton stays in expected screen regions
    // ------------------------------------------------------------------
    @Test public void mainPageToolbarAndBottomBarSkeleton() throws Exception {
        launchMain();
        View root = pollActivityRoot(host, 15_000, "MainActivity content root");
        Rect path = rectOf(root.findViewById(R.id.currentFolderPath), "currentFolderPath");
        View hamburger = root.findViewById(R.id.hamburgerMenu);
        View more = root.findViewById(R.id.moreOptionsMenu);
        Rect add = rectOf(root.findViewById(R.id.addButton), "addButton");
        Rect up = rectOf(root.findViewById(R.id.upButton), "upButton");

        assertTrue("Path label sits in the top toolbar band, got top=" + path.top,
                path.top >= 0 && path.centerY() < dp(160));
        if (hamburger != null) {
            Rect hb = rectOf(hamburger, "hamburgerMenu");
            assertTrue("Hamburger menu sits left of folder path", hb.right <= path.left + dp(8));
        }
        if (more != null) {
            Rect mr = rectOf(more, "moreOptionsMenu");
            assertTrue("More menu button sits right of folder path", mr.left >= path.right - dp(8));
        }
        assertTrue("Bottom toolbar buttons stay in bottom 25% of screen, got centerY=" + add.centerY(),
                add.centerY() > rectOf(root, "root").height() * 0.75f);
        assertTrue("Add button sits left of Up button", add.centerX() < up.centerX());
        assertTrue("Bottom buttons do not overlap", add.right <= up.left + 2);
    }

    // ------------------------------------------------------------------
    // 2. APK info -> More menu order -> AAPT2 dialog -> Profiles flow
    // ------------------------------------------------------------------
    @Test public void apkInfoMoreAapt2AndProfilesFlowWithLayoutChecks() throws Exception {
        launchMain();
        ApkInfoDialogs dialogs = new ApkInfoDialogs(host, new io.github.abdurazaaqmohammed.ui.common.util.DialogUtil(host), new UIHelper(host), true, null, null, null);
        instrumentation.runOnMainSync(() -> dialogs.showApkInfoDialog(fixtureApk, fixtureApk.getName()));

        View infoRoot = pollDialogWithLabel("More", 30_000, "APK info dialog");
        TextView moreLabel = findTextViewExact(infoRoot, "More");
        assertNotNull("More button visible in APK info dialog", moreLabel);
        View moreAction = clickableOrSelf(moreLabel);
        Rect mr = rectOf(moreAction, "More button");
        Rect wr = rectOf(infoRoot, "APK info window");
        assertTrue("More button inside dialog window horizontally",
                mr.left >= wr.left - 4 && mr.right <= wr.right + 4);
        assertTrue("More button has touchable height", mr.height() >= dp(36));

        click(moreAction);
        View moreMenuRoot = pollDialogWithLabel("Sign APK", 20_000, "APK More menu dialog");
        Rect mmr = rectOf(moreMenuRoot, "More menu window");
        String[] expectedPrefix = {"Sign APK", "Optimize APK", "Optimize resources (AAPT2)", "Decompile"};
        int previousBottom = -1;
        for (String label : expectedPrefix) {
            TextView labelView = findTextViewExact(moreMenuRoot, label);
            assertNotNull("Expected More menu item visible: " + label, labelView);
            Rect r = rectOf(labelView, label);
            assertTrue("More menu item '" + label + "' sits inside dialog bounds",
                    r.left >= mmr.left - 8 && r.right <= mmr.right + 8);
            assertTrue("More menu items do not overlap: " + label + " top=" + r.top + " prevBottom=" + previousBottom,
                    r.top >= previousBottom - dp(4));
            previousBottom = r.bottom;
        }
        TextView signView = findTextViewExact(moreMenuRoot, "Sign APK");
        TextView aapt2Label = findTextViewExact(moreMenuRoot, "Optimize resources (AAPT2)");
        assertTrue("Sign APK appears above Optimize resources (AAPT2) in menu order",
                rectOf(signView, "Sign APK").top < rectOf(aapt2Label, "AAPT2").top);

        click(clickableOrSelf(aapt2Label));
        View aapt2Root = pollForFieldRoot(R.id.aapt2_manage_profiles, 40_000, "AAPT2 config dialog");
        for (View root : currentWindowRoots()) {
            assertNullText(root, "Operation failed");
        }
        View manageBtn = aapt2Root.findViewById(R.id.aapt2_manage_profiles);
        assertNotNull(manageBtn);
        Rect mgRect = rectOf(manageBtn, "Manage profiles button");
        assertTrue("Manage profiles button width positive", mgRect.width() > 0 && mgRect.height() >= dp(36));

        click(manageBtn);
        View mgr = pollByTitle(context.getString(R.string.aapt2_profile_manage), 15_000, "Manage profiles dialog");
        View okBtn = mgr.findViewById(android.R.id.button1);
        View addBtn = mgr.findViewById(android.R.id.button3);
        assertNotNull("Profile manager OK button present", okBtn);
        assertNotNull("Profile manager Add button present", addBtn);
        click(okBtn);
    }

    // ------------------------------------------------------------------
    // 3. Decompile options dialog widgets stay inside bounds, non-overlapping
    // ------------------------------------------------------------------
    @Test public void decompileDialogWidgetsStayInsideWindowBounds() throws Exception {
        launchMain();
        ApkInfoDialogs dialogs = new ApkInfoDialogs(host, new io.github.abdurazaaqmohammed.ui.common.util.DialogUtil(host), new UIHelper(host), true, null, null, null);
        instrumentation.runOnMainSync(() -> dialogs.showDecompileOptionsDialog(fixtureApk, fixtureApk.getName()));

        View decompileRoot = pollDialogWithCheckbox(30_000);
        Rect win = rectOf(decompileRoot, "Decompile window");
        List<View> checks = new ArrayList<>();
        collectMatching(decompileRoot, v -> v instanceof CompoundButton && v.isShown(), checks);
        assertTrue("Decompile dialog exposes option checkboxes", checks.size() >= 3);
        for (int i = 0; i < checks.size(); i++) {
            Rect r = rectOf(checks.get(i), "checkbox");
            assertTrue("Checkbox stays within dialog horizontal bounds: " + r + " vs " + win,
                    r.left >= win.left - 8 && r.right <= win.right + 8);
            for (int j = i + 1; j < checks.size(); j++) {
                Rect r2 = rectOf(checks.get(j), "checkbox");
                if (Rect.intersects(r, r2)) {
                    // Allow identical bounds only when views are the same instance; distinct siblings must not overlap.
                    assertTrue("Checkbox options must not overlap: " + r + " vs " + r2, false);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 4. Editor open -> type -> save writes disk and creates .bak backup
    // ------------------------------------------------------------------
    @Test public void editorOpenTypeSaveWritesDiskAndBackup() throws Exception {
        launchMain();
        String original = "public class FlowSample {\n}\n";
        File javaFile = new File(fixtureDir, "FlowSample.java");
        Files.writeString(javaFile.toPath(), original, StandardCharsets.UTF_8);

        Intent intent = new Intent(context, TextEditorActivity.class)
                .putExtra("path", javaFile.getAbsolutePath())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        TextEditorActivity activity = (TextEditorActivity) instrumentation.startActivitySync(intent);
        openedActivities.add(activity);

        // Dismiss first-run long-press onboarding tip if shown.
        long tipDeadline = SystemClock.uptimeMillis() + 5_000;
        while (SystemClock.uptimeMillis() < tipDeadline) {
            View tip = findDialogWithLabel("Don't show again");
            if (tip != null) {
                View skip = findTextViewExact(tip, "Don't show again");
                if (skip != null) click(clickableOrSelf(skip));
                View ok = tip.findViewById(android.R.id.button1);
                if (ok != null) click(ok);
                break;
            }
            Thread.sleep(250);
        }

        View editorView = pollViewByClassName(activity, "io.github.rosemoe.sora.widget.CodeEditor",
                30_000, "CodeEditor surface");
        pollUntil(() -> {
            CharSequence cs = readEditorText(editorView);
            return cs != null && cs.toString().contains("FlowSample");
        }, 30_000, "Editor loads file text into CodeEditor");

        Rect er = rectOf(editorView, "CodeEditor");
        assertTrue("Editor code area occupies main body width", er.width() > dp(240));
        assertTrue("Editor code area extends well into body", er.height() > dp(300));

        runOnMain(() -> {
            io.github.rosemoe.sora.text.Content content = ((io.github.rosemoe.sora.widget.CodeEditor) editorView).getText();
            content.replace(content.length(), content.length(), "\n// flowSavedToken987\n");
        });
        instrumentation.waitForIdleSync();

        View saveButton = pollViewWhere(activity.getWindow().getDecorView(), v -> {
            CharSequence cd = v.getContentDescription();
            return v.isShown() && cd != null && "Save".contentEquals(cd);
        }, 15_000, "Editor Save action button");
        click(saveButton);

        pollUntilFileContains(javaFile, "flowSavedToken987", 15_000);
        File bak = new File(javaFile.getPath() + ".bak");
        assertTrue("Saving existing file writes .bak backup", bak.isFile());
        assertEquals(original, Files.readString(bak.toPath(), StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------------
    // 5. Domain port operational flows: APK info, AAPT2 specs, ResGuard round-trip
    // ------------------------------------------------------------------
    @Test public void domainPortsApkSpecsAndResGuardRoundTripAndConflictRule() throws Exception {
        // ApkInfoQuery domain interface (no concrete Impl touched).
        String pkg = ServiceLocator.get().apkToolsInfoQuery().packageNameOf(fixtureApk.getAbsolutePath());
        assertEquals("com.example.aaptfixture", pkg);
        assertTrue(ServiceLocator.get().apkToolsInfoQuery().entryCount(fixtureApk) >= 3);

        // AAPT2 spec discovery domain interface: real scan results on fixture APK.
        ApkOptSpecs specs = ServiceLocator.get().apkOptAapt2Specs().scan(fixtureApk);
        assertNotNull(specs);
        assertTrue("Fixture has hdpi density", specs.getDensities().contains("hdpi"));
        assertTrue("Fixture has xhdpi density", specs.getDensities().contains("xhdpi"));
        assertTrue("Fixture has arm64-v8a ABI", specs.getAbis().contains("arm64-v8a"));
        assertEquals("hdpi", ServiceLocator.get().apkOptAapt2Specs().densityBucket(240));

        // ResGuard domain interface: obfuscate -> mapping + obfuscated APK -> restore round-trip.
        File obfApk = new File(fixtureDir, "obf.apk");
        java.util.List<String> obfLogs = new ArrayList<>();
        ApkResObfuscateResult obf = ServiceLocator.get().apkToolsResGuard().obfuscateResources(
                fixtureApk, obfApk, null, null, null, true, false,
                new OperationProgress() {
                    @Override public void onMessage(String message) { obfLogs.add(message); }
                });
        assertTrue("Obfuscated APK exists", obf.outputFile().isFile());
        assertTrue("Mapping file exists", obf.mappingFile().isFile());
        assertFalse("Progress/status messages emitted to caller", obfLogs.isEmpty());

        File restoredApk = new File(fixtureDir, "restored.apk");
        java.util.List<String> resLogs = new ArrayList<>();
        int restored = ServiceLocator.get().apkToolsResGuard().restoreResources(
                obf.outputFile(), restoredApk, obf.mappingFile(), true, false,
                new OperationProgress() {
                    @Override public void onMessage(String message) { resLogs.add(message); }
                });
        assertTrue("Restore produced an APK", restoredApk.isFile());
        assertFalse("Restore progress/log messages emitted", resLogs.isEmpty());
        assertEquals("Restored APK keeps original package name", "com.example.aaptfixture",
                ServiceLocator.get().apkToolsInfoQuery().packageNameOf(restoredApk.getAbsolutePath()));

        // Conflict guard: force=false must refuse existing output and leave existing bytes untouched.
        byte[] sentinel = "DO_NOT_OVERWRITE_ME".getBytes(StandardCharsets.UTF_8);
        File existingOut = new File(fixtureDir, "existing.apk");
        Files.write(existingOut.toPath(), sentinel);
        boolean refused = false;
        try {
            ServiceLocator.get().apkToolsResGuard().obfuscateResources(
                    fixtureApk, existingOut, null, null, null, true, false, null);
        } catch (java.io.IOException expected) {
            refused = true;
        }
        assertTrue("force=false with existing target must fail with IOException", refused);
        assertTrue("Existing target bytes preserved after refused commit",
                java.util.Arrays.equals(sentinel, Files.readAllBytes(existingOut.toPath())));
    }

    // ------------------------------------------------------------------
    // Helpers (WindowInspector + real View geometry; all View access on main)
    // ------------------------------------------------------------------
    private interface SupplierFn<T> { T get(); }

    private <T> T onMain(SupplierFn<T> fn) throws Exception {
        final Object[] holder = new Object[1];
        final Throwable[] err = new Throwable[1];
        instrumentation.runOnMainSync(() -> {
            try { holder[0] = fn.get(); } catch (Throwable t) { err[0] = t; }
        });
        if (err[0] != null) throw new AssertionError(err[0]);
        @SuppressWarnings("unchecked")
        T out = (T) holder[0];
        return out;
    }

    private void runOnMain(Runnable r) throws Exception {
        onMain(() -> { r.run(); return null; });
    }

    private View pollActivityRoot(Activity activity, long timeoutMs, String label) throws Exception {
        return poll(() -> {
            View root = activity.getWindow().peekDecorView();
            return root != null && root.isShown() && root.isLaidOut() ? root : null;
        }, timeoutMs, label);
    }

    private View pollForFieldRoot(int viewId, long timeoutMs, String label) throws Exception {
        return poll(() -> {
            for (View root : currentWindowRoots()) {
                if (!root.isShown()) continue;
                View found = root.findViewById(viewId);
                if (found != null && found.isShown()) {
                    return root;
                }
            }
            return null;
        }, timeoutMs, label);
    }

    private View pollDialogWithLabel(String label, long timeoutMs, String what) throws Exception {
        return poll(() -> findDialogWithLabel(label), timeoutMs, what);
    }

    private View pollDialogWithCheckbox(long timeoutMs) throws Exception {
        return poll(() -> {
            for (View root : currentWindowRoots()) {
                if (!root.isShown() || root == host.getWindow().peekDecorView()) continue;
                List<View> checks = new ArrayList<>();
                collectMatching(root, v -> v instanceof CompoundButton && v.isShown(), checks);
                if (checks.size() >= 3) return root;
            }
            return null;
        }, timeoutMs, "Decompile dialog with options");
    }

    private View findDialogWithLabel(String label) {
        for (View root : currentWindowRoots()) {
            if (!root.isShown() || root == (host != null ? host.getWindow().peekDecorView() : null)) continue;
            if (findTextViewExact(root, label) != null) return root;
        }
        return null;
    }

    private View pollByTitle(String title, long timeoutMs, String what) throws Exception {
        return poll(() -> {
            for (View root : currentWindowRoots()) {
                if (!root.isShown() || root == host.getWindow().peekDecorView()) continue;
                TextView t = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (t != null && t.getText() != null && title.contentEquals(t.getText())) return root;
            }
            return null;
        }, timeoutMs, what);
    }

    private View pollViewByClassName(Activity activity, String className, long timeoutMs, String what) throws Exception {
        return poll(() -> {
            List<View> list = new ArrayList<>();
            collectMatching(activity.getWindow().peekDecorView(),
                    v -> v instanceof io.github.rosemoe.sora.widget.CodeEditor && v.isShown(), list);
            return list.isEmpty() ? null : list.get(0);
        }, timeoutMs, what);
    }

    private View pollViewWhere(View start, java.util.function.Predicate<View> pred, long timeoutMs, String what) throws Exception {
        return poll(() -> {
            List<View> list = new ArrayList<>();
            collectMatching(start, pred::test, list);
            for (View v : list) if (v.isShown()) return v;
            return null;
        }, timeoutMs, what);
    }

    private CharSequence readEditorText(View editorView) {
        try {
            return ((io.github.rosemoe.sora.widget.CodeEditor) editorView).getText();
        } catch (Exception e) {
            return null;
        }
    }

    private View poll(SupplierFn<View> supplier, long timeoutMs, String what) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            View found = onMain(supplier::get);
            if (found != null) return found;
            Thread.sleep(150);
        }
        fail("Timed out waiting for " + what + " after " + timeoutMs + "ms");
        return null;
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, long timeoutMs, String what) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            Boolean ok = onMain(condition::getAsBoolean);
            if (Boolean.TRUE.equals(ok)) return;
            Thread.sleep(150);
        }
        fail("Condition not met: " + what);
    }

    private void pollUntilFileContains(File file, String needle, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (file.isFile()) {
                String s = Files.readString(file.toPath(), StandardCharsets.UTF_8);
                if (s.contains(needle)) return;
            }
            Thread.sleep(200);
        }
        fail("File content did not contain '" + needle + "' within timeout");
    }

    private List<View> currentWindowRoots() {
        List<View> list = new ArrayList<>(WindowInspector.getGlobalWindowViews());
        return list;
    }

    private static void collectMatching(View view, java.util.function.Predicate<View> pred, List<View> out) {
        if (view == null) return;
        if (pred.test(view)) out.add(view);
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) collectMatching(vg.getChildAt(i), pred, out);
        }
    }

    private static TextView findTextViewExact(View root, String text) {
        List<View> list = new ArrayList<>();
        collectMatching(root, v -> v instanceof TextView tv && tv.getText() != null
                && text.contentEquals(tv.getText()), list);
        return list.isEmpty() ? null : (TextView) list.get(0);
    }

    private static void assertNullText(View root, String text) {
        assertTrue("Unexpected error label '" + text + "' on screen", findTextViewExact(root, text) == null);
    }

    private static View clickableOrSelf(View v) {
        View cur = v;
        while (cur != null && !cur.isClickable()) {
            if (cur.getParent() instanceof View) cur = (View) cur.getParent();
            else break;
        }
        return cur != null ? cur : v;
    }

    private void click(View v) throws Exception {
        assertNotNull("View to click must exist", v);
        runOnMain(() -> {
            if (!v.isClickable()) {
                View p = clickableOrSelf(v);
                p.performClick();
            } else {
                v.performClick();
            }
        });
        instrumentation.waitForIdleSync();
        Thread.sleep(300);
    }

    private static int topOf(View v) {
        return rectStatic(v).top;
    }

    private static Rect rectStatic(View v) {
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        return new Rect(loc[0], loc[1], loc[0] + v.getWidth(), loc[1] + v.getHeight());
    }

    private Rect rectOf(View v, String what) throws Exception {
        assertNotNull(what + " view present", v);
        Rect r = onMain(() -> rectStatic(v));
        assertTrue(what + " laid out with non-zero size", r.width() > 0 && r.height() > 0);
        return r;
    }

    private float centerYFraction(View root) throws Exception {
        Rect r = rectOf(root, "activity root");
        return r.centerY() / (float) Math.max(1, r.height());
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private void launchMain() throws Exception {
        if (host != null && !host.isDestroyed()) return;
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        openedActivities.add(host);
    }

    private void closeAllDialogs() {
        for (int round = 0; round < 6; round++) {
            try {
                boolean clicked = onMain(() -> {
                    boolean any = false;
                    for (View root : currentWindowRoots()) {
                        if (!root.isShown() || (host != null && root == host.getWindow().peekDecorView())) continue;
                        // Only click negative/cancel buttons (never positive action buttons) on leftover dialogs.
                        View btn = root.findViewById(android.R.id.button2);
                        if (btn != null && btn.isShown()) {
                            btn.performClick();
                            any = true;
                        }
                    }
                    return any;
                });
                if (!Boolean.TRUE.equals(clicked)) break;
                instrumentation.waitForIdleSync();
                Thread.sleep(200);
            } catch (Exception ignored) {
                break;
            }
        }
    }

    private String shell(String command) throws Exception {
        try (android.os.ParcelFileDescriptor pfd = instrumentation.getUiAutomation().executeShellCommand(command);
             InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd)) {
            byte[] b = new byte[1024];
            int n;
            StringBuilder sb = new StringBuilder();
            while ((n = in.read(b)) != -1) sb.append(new String(b, 0, n, StandardCharsets.UTF_8));
            return sb.toString().trim();
        }
    }

    private static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteTree(k);
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    private static void restore(SharedPreferences prefs, Map<String, ?> snapshot) {
        SharedPreferences.Editor e = prefs.edit().clear();
        for (Map.Entry<String, ?> en : snapshot.entrySet()) {
            Object val = en.getValue();
            if (val instanceof Boolean b) e.putBoolean(en.getKey(), b);
            else if (val instanceof Integer i) e.putInt(en.getKey(), i);
            else if (val instanceof Long l) e.putLong(en.getKey(), l);
            else if (val instanceof Float fl) e.putFloat(en.getKey(), fl);
            else if (val instanceof String s) e.putString(en.getKey(), s);
        }
        e.commit();
    }
}
