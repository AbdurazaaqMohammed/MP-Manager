package io.github.abdurazaaqmohammed.ui.editor.bytecode;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.bytecode.ClassAccessEditActivity;
import io.github.abdurazaaqmohammed.ui.editor.bytecode.ClassAnnotationEditActivity;

/**
 * Wave E #234/#237: access-flag and annotation dialogs use shared Material
 * fields, bounded scroll bodies, app-font chrome and 48dp targets. Covers
 * visibility exclusivity, cancel without writes, and saving flags and scalar
 * values on a class fixture. Recreation, eager member-row rendering, and
 * large-font/TalkBack behavior remain open. ClassArchiveWriteBackInstrumentedTest
 * separately covers annotation-save result relay to the archive-backed viewer.
 */
@SdkSuppress(minSdkVersion = 29)
public class ClassEditorDialogsInstrumentedTest {

    private static final String CLASS_LABEL_ROW = "label = \"alpha\"";
    private static final int[] METHOD_FLAG_LABELS = {
            R.string.jasm_flag_public,
            R.string.jasm_flag_private,
            R.string.jasm_flag_protected,
            R.string.jasm_flag_final,
            R.string.jasm_flag_synchronized,
            R.string.jasm_flag_bridge,
            R.string.jasm_flag_varargs,
            R.string.jasm_flag_strict,
            R.string.jasm_flag_synthetic
    };

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private Activity host;
    private File fixture;
    private File fontFile;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Keep fixtures out of cacheDir, which other editor hosts may clear.
        fixture = new File(context.getFilesDir(), "class-editor-dialog-fixture.class");
        fontFile = new File(context.getFilesDir(), "class-editor-dialog-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> {
            assertTrue(prefs.edit().putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
            AppFont.invalidate();
        });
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
        if (fixture != null) {
            Files.deleteIfExists(fixture.toPath());
            Files.deleteIfExists(new File(fixture + ".bak").toPath());
        }
        if (fontFile != null) Files.deleteIfExists(fontFile.toPath());
    }

    @Test public void accessFlagsChromeAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            resetFixture();
            byte[] before = Files.readAllBytes(fixture.toPath());
            openAccessEditor(theme);
            TextView methodRow = pollRow("run", 15_000);
            View dialog = openRow(methodRow);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme, ThemeRegistry.appliedBaseId(host));
                assertTrue("Method row keeps a 48dp target", methodRow.getHeight() >= dp(48));
                List<MaterialCheckBox> checks = all(dialog, MaterialCheckBox.class);
                assertEquals("All method flags shown", METHOD_FLAG_LABELS.length, checks.size());
                for (int i = 0; i < METHOD_FLAG_LABELS.length; i++) {
                    MaterialCheckBox check = checks.get(i);
                    assertEquals("Method flag order", host.getString(METHOD_FLAG_LABELS[i]),
                            check.getText().toString());
                    assertEquals("Only public initially checked", i == 0, check.isChecked());
                    assertAppFont(check, "checkbox " + check.getText());
                    assertTrue("Checkbox keeps a 48dp target", check.getHeight() >= dp(48));
                }
                assertChrome(dialog, R.string.jasm_access_note);
                checkByText(dialog, R.string.jasm_flag_private).setChecked(true);
                assertFalse("Private excludes public",
                        checkByText(dialog, R.string.jasm_flag_public).isChecked());
                assertTrue("Private selected",
                        checkByText(dialog, R.string.jasm_flag_private).isChecked());
            });
            assertButton48(dialog, android.R.id.button1);
            assertButton48(dialog, android.R.id.button2);
            clickButton(dialog, android.R.id.button2);
            awaitDetached(dialog);
            assertArrayEquals("Cancel leaves class bytes unchanged", before,
                    Files.readAllBytes(fixture.toPath()));
            closeHost();
        }
    }

    @Test public void accessFlagsSaveAndAnnotationDialog() throws Exception {
        openAccessEditor(BuiltInThemes.DARK_ID);
        View accessDialog = openRow(pollRow("run", 15_000));
        instrumentation.runOnMainSync(() -> {
            checkByText(accessDialog, R.string.jasm_flag_private).setChecked(true);
            checkByText(accessDialog, R.string.jasm_flag_final).setChecked(true);
        });
        clickButton(accessDialog, android.R.id.button1);
        awaitDetached(accessDialog);
        pollMethodAccess(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, 15_000);
        // The refreshed row also waits for the save callback and reload to finish.
        pollRow("private final", 15_000);
        closeHost();

        byte[] afterAccess = Files.readAllBytes(fixture.toPath());
        openAnnotationEditor(BuiltInThemes.DARK_ID);
        TextView labelRow = pollRow(CLASS_LABEL_ROW, 15_000);
        View annotationDialog = openRow(labelRow, "label", false);
        instrumentation.runOnMainSync(() -> {
            assertTrue("Annotation row keeps a 48dp target", labelRow.getHeight() >= dp(48));
            TextInputLayout field = fieldByHint(annotationDialog, "label");
            assertEquals("Annotation field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                    field.getBoxBackgroundMode());
            EditText input = field.getEditText();
            assertNotNull("Annotation input present", input);
            assertEquals("String keeps quoted editor format", "\"alpha\"",
                    input.getText().toString());
            assertEquals("Annotation input remains single line", 1, input.getMaxLines());
            assertEquals("Scalar values use text input", InputType.TYPE_CLASS_TEXT,
                    input.getInputType());
            assertAppFont(input, "annotation input");
            assertChrome(annotationDialog, R.string.jasm_annotations_note);
        });
        assertButton48(annotationDialog, android.R.id.button1);
        assertButton48(annotationDialog, android.R.id.button2);
        clickButton(annotationDialog, android.R.id.button2);
        awaitDetached(annotationDialog);
        assertArrayEquals("Annotation cancel leaves saved flags and values unchanged", afterAccess,
                Files.readAllBytes(fixture.toPath()));

        View reopened = openRow(pollRow(CLASS_LABEL_ROW, 15_000), "label", false);
        instrumentation.runOnMainSync(() ->
                fieldByHint(reopened, "label").getEditText().setText("\"omega\""));
        clickButton(reopened, android.R.id.button1);
        awaitDetached(reopened);
        pollAnnotationLabel("omega", 15_000);
        String classBytes = new String(Files.readAllBytes(fixture.toPath()),
                StandardCharsets.ISO_8859_1);
        assertTrue("Saved class bytes contain the new label", classBytes.contains("omega"));
        assertFalse("Saved class bytes do not contain a quoted old value",
                classBytes.contains("\"alpha\""));
        pollRow("label = \"omega\"", 15_000);
    }

    private void openAccessEditor(String theme) {
        openEditor(theme, ClassAccessEditActivity.intent(context, fixture, "EditorFixture"));
    }

    private void openAnnotationEditor(String theme) {
        openEditor(theme, ClassAnnotationEditActivity.intent(context, fixture, "EditorFixture"));
    }

    private void openEditor(String theme, Intent intent) {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = instrumentation.startActivitySync(intent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private TextView pollRow(String substring, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        TextView[] found = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                for (TextView row : all(host.findViewById(android.R.id.content), TextView.class)) {
                    if (row.isClickable() && row.isLaidOut() && row.getText() != null
                            && row.getText().toString().contains(substring)) {
                        found[0] = row;
                        break;
                    }
                }
            });
            if (found[0] != null) return found[0];
            Thread.sleep(100);
        }
        throw new AssertionError("Editor row missing: " + substring);
    }

    private View openRow(TextView row) throws InterruptedException {
        String[] title = {null};
        instrumentation.runOnMainSync(() -> title[0] = row.getText().toString());
        return openRow(row, title[0], true);
    }

    private View openRow(TextView row, String title, boolean exact) throws InterruptedException {
        instrumentation.runOnMainSync(() -> assertTrue("Editor row click handled", row.performClick()));
        View dialog = pollByTitle(title, exact, 15_000);
        assertNotNull("Editor dialog shown: " + title, dialog);
        return dialog;
    }

    private View pollByTitle(String title, boolean exact, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        View[] found = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                            || root == host.getWindow().peekDecorView()) continue;
                    TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                    if (candidate != null && candidate.getText() != null
                            && (exact ? title.contentEquals(candidate.getText())
                            : candidate.getText().toString().contains(title))) {
                        found[0] = root;
                        break;
                    }
                }
            });
            if (found[0] != null) return found[0];
            Thread.sleep(100);
        }
        return null;
    }

    private void assertChrome(View dialog, int messageRes) {
        TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        TextView message = dialog.findViewById(android.R.id.message);
        assertNotNull("Dialog title present", title);
        assertNotNull("Dialog note present", message);
        assertEquals("Dialog note preserved", host.getString(messageRes), message.getText().toString());
        assertAppFont(title, "dialog title");
        assertAppFont(message, "dialog message");
        TextView positive = dialog.findViewById(android.R.id.button1);
        TextView negative = dialog.findViewById(android.R.id.button2);
        assertNotNull("OK button present", positive);
        assertNotNull("Cancel button present", negative);
        assertAppFont(positive, "OK button");
        assertAppFont(negative, "Cancel button");
    }

    private void clickButton(View dialog, int id) {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertButton48(View dialog, int id) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] tall = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                View button = dialog.findViewById(id);
                tall[0] = button != null && button.getHeight() >= dp(48);
            });
            if (tall[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Action keeps a 48dp target: " + id, tall[0]);
    }

    private void awaitDetached(View root) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        assertFalse("Dialog dismissed", attached[0]);
    }

    private TextInputLayout fieldByHint(View root, String hint) {
        for (TextInputLayout field : all(root, TextInputLayout.class)) {
            if (field.getHint() != null && hint.contentEquals(field.getHint())) return field;
        }
        throw new AssertionError("Field missing: " + hint);
    }

    private MaterialCheckBox checkByText(View root, int labelRes) {
        String label = host.getString(labelRes);
        for (MaterialCheckBox check : all(root, MaterialCheckBox.class)) {
            if (label.contentEquals(check.getText())) return check;
        }
        throw new AssertionError("Checkbox missing: " + label);
    }

    private void assertAppFont(TextView view, String role) {
        Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        Typeface actual = view.getTypeface();
        int style = actual == null ? Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role, Typeface.create(font, style), actual);
    }

    private void resetFixture() throws Exception {
        Files.write(fixture.toPath(), fixtureClass());
        Files.deleteIfExists(new File(fixture + ".bak").toPath());
    }

    private static byte[] fixtureClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                "fixtures/EditorFixture", null, "java/lang/Object", null);
        annotate(writer.visitAnnotation("Lfixtures/Demo;", true), "alpha", 7);
        FieldVisitor field = writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_VOLATILE,
                "counter", "I", null, null);
        annotate(field.visitAnnotation("Lfixtures/Demo;", true), "f", 3);
        field.visitEnd();
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "run", "()V", null, null);
        annotate(method.visitAnnotation("Lfixtures/Demo;", true), "m", 9);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void annotate(AnnotationVisitor annotation, String label, int count) {
        annotation.visit("label", label);
        annotation.visit("count", count);
        annotation.visitEnd();
    }

    private void pollMethodAccess(int expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (methodAccess(Files.readAllBytes(fixture.toPath())) == expected) return;
            Thread.sleep(100);
        }
        assertEquals("Method access saved (public removed, private and final set)", expected,
                methodAccess(Files.readAllBytes(fixture.toPath())));
    }

    private static int methodAccess(byte[] bytes) {
        int[] found = {-1};
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor,
                    String signature, String[] exceptions) {
                if ("run".equals(name) && "()V".equals(descriptor)) found[0] = access;
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return found[0];
    }

    private void pollAnnotationLabel(String expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (expected.equals(annotationLabel(Files.readAllBytes(fixture.toPath())))) return;
            Thread.sleep(100);
        }
        assertEquals("Class annotation label saved", expected,
                annotationLabel(Files.readAllBytes(fixture.toPath())));
    }

    private static String annotationLabel(byte[] bytes) {
        String[] found = {null};
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                if (!"Lfixtures/Demo;".equals(descriptor)) return null;
                return new AnnotationVisitor(Opcodes.ASM9) {
                    @Override
                    public void visit(String name, Object value) {
                        if ("label".equals(name)) found[0] = String.valueOf(value);
                    }
                };
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return found[0];
    }

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof Activity activity) return activity;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof Activity activity ? activity : null;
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

    private String shellRead(String command) throws Exception {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            int read;
            StringBuilder out = new StringBuilder();
            while ((read = input.read(buffer)) != -1) {
                out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            }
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
