package io.github.abdurazaaqmohammed.data.apk.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdu.domain.apk.tools.ToastToolTextPort;
import io.github.abdu.domain.apk.tools.ToastToolTexts;
import io.github.abdu.data.apk.tools.ToastToolTextPortImpl;
import io.github.abdu.ui.main.MainActivity;

/** Guards the toast tool text port contract.
 *  The data impl consumes the ToastToolTexts record and never reads resources.
 *  The composition root resolves the record values from the string resources.
 *  These tests pin the resource text, the impl mapping, and the six formats. */
public class ToastToolTextPortImplTest {

    private static final Pattern STRING_DEF =
            Pattern.compile("<string name=\"([A-Za-z0-9_]+)\">([^<]*)</string>");
    private static final Pattern PLACEHOLDER = Pattern.compile("%\\d+\\$[sd]");

    /** Callee-local inputs mirror ToastInjectorUtil.java:89,108,131,311,332,336,383. */
    private static final Map<String, String> EXPECTED_TEMPLATES = new HashMap<>();
    static {
        EXPECTED_TEMPLATES.put("logger_patching", "Patching %1$s …");
        EXPECTED_TEMPLATES.put("logger_saved_to", "Saved to: %1$s");
        EXPECTED_TEMPLATES.put("logger_injected_toast", "Injected toast into %1$s");
        EXPECTED_TEMPLATES.put("logger_removed_toast", "Removed Toast calls from %1$s");
        EXPECTED_TEMPLATES.put("logger_modified_dex", "Modified %1$d dex file(s)");
        EXPECTED_TEMPLATES.put("logger_target_dex", "Target classes are in %1$d dex file(s)");
    }

    @Test
    public void portHasExactlySixAndroidFreeFormatMethods() {
        Method[] methods = ToastToolTextPort.class.getDeclaredMethods();
        Map<String, Class<?>> expected = new HashMap<>();
        expected.put("patching", String.class);
        expected.put("savedTo", String.class);
        expected.put("injectedToast", String.class);
        expected.put("removedToast", String.class);
        expected.put("modifiedDex", int.class);
        expected.put("targetDex", int.class);
        assertEquals(6, methods.length);
        for (Method m : methods) {
            assertEquals(expected.remove(m.getName()), m.getParameterTypes()[0]);
            assertEquals(1, m.getParameterTypes().length);
            assertEquals(String.class, m.getReturnType());
            assertFalse(m.getName().startsWith("android."));
            for (Class<?> type : m.getParameterTypes()) {
                assertFalse(type.getName().startsWith("android."));
            }
        }
        assertTrue("every port method must map to one format", expected.isEmpty());
    }

    @Test
    public void stringsXmlDefinesTheSixLoggerTemplatesExactly() throws IOException {
        Map<String, String> resources = stringResources();
        for (Map.Entry<String, String> entry : EXPECTED_TEMPLATES.entrySet()) {
            assertEquals(entry.getKey(), entry.getValue(), resources.get(entry.getKey()));
            Matcher matcher = PLACEHOLDER.matcher(entry.getValue());
            assertTrue("one positional placeholder per template", matcher.find());
            assertFalse("exactly one placeholder per template", matcher.find());
        }
    }

    @Test
    public void implFormatsEachPortMethodFromItsTextsRecordEntry() {
        // Record values come from res/values/strings.xml (pinned by
        // stringsXmlDefinesTheSixLoggerTemplatesExactly). null Context:
        // the impl stores it and never calls it.
        ToastToolTexts texts = new ToastToolTexts(
                EXPECTED_TEMPLATES.get("logger_patching"),
                EXPECTED_TEMPLATES.get("logger_saved_to"),
                EXPECTED_TEMPLATES.get("logger_injected_toast"),
                EXPECTED_TEMPLATES.get("logger_removed_toast"),
                EXPECTED_TEMPLATES.get("logger_modified_dex"),
                EXPECTED_TEMPLATES.get("logger_target_dex"));
        ToastToolTextPort port = new ToastToolTextPortImpl(null, texts);
        assertEquals("Patching classes.dex …", port.patching("classes.dex"));
        assertEquals("Saved to: MPManager_toast.apk", port.savedTo("MPManager_toast.apk"));
        assertEquals("Injected toast into Lcom/example/app/MainActivity;",
                port.injectedToast("Lcom/example/app/MainActivity;"));
        assertEquals("Removed Toast calls from MainActivity.smali",
                port.removedToast("MainActivity.smali"));
        assertEquals("Modified 3 dex file(s)", port.modifiedDex(3));
        assertEquals("Target classes are in 2 dex file(s)", port.targetDex(2));
    }

    @Test
    public void slBindingResolvesAllSixLoggerResourcesAtTheCompositionRoot() throws IOException {
        String sl = read(repoRoot().resolve(
                "app/src/main/java/io/github/abdurazaaqmohammed/app/ServiceLocator.java"));
        String binding = null;
        for (String line : sl.split("\n")) {
            if (line.contains("ToastToolTextPortImpl(") && line.contains("ToastToolTexts(")) {
                binding = line;
                break;
            }
        }
        assertTrue("SL binding line for ToastToolTextPortImpl not found", binding != null);
        for (String name : EXPECTED_TEMPLATES.keySet()) {
            assertTrue("missing R.string." + name + " in the SL binding",
                    binding.contains("R.string." + name));
        }
    }

    private static Map<String, String> stringResources() throws IOException {
        String xml = read(repoRoot().resolve("mp-ui/src/main/res/values/strings.xml"));
        Map<String, String> out = new HashMap<>();
        Matcher matcher = STRING_DEF.matcher(xml);
        while (matcher.find()) out.put(matcher.group(1), matcher.group(2));
        for (String name : EXPECTED_TEMPLATES.keySet()) {
            assertTrue("missing string resource " + name, out.containsKey(name));
        }
        return out;
    }

    private static Path repoRoot() {
        Path dir = Paths.get(System.getProperty("user.dir")).toAbsolutePath();
        for (Path p = dir; p != null; p = p.getParent()) {
            if (p.resolve("settings.gradle").toFile().isFile()) return p;
        }
        throw new IllegalStateException("repo root with app/src/main/res not found from " + dir);
    }

    private static String read(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }
}
