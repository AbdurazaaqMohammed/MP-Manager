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

import io.github.abdurazaaqmohammed.domain.apk.tools.ToastToolTextPort;

/** Guards the toast tool text port contract.
 *  The impl needs an Android Context. The JVM cannot execute Context methods.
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
    public void implMapsEachPortMethodToItsLoggerResourceVerbatim() throws IOException {
        String src = read(repoRoot().resolve(
                "app/src/main/java/io/github/abdurazaaqmohammed/data/apk/tools/ToastToolTextPortImpl.java"));
        String[] expected = {
                "appContext.getString(R.string.logger_patching, entryName)",
                "appContext.getString(R.string.logger_saved_to, fileName)",
                "appContext.getString(R.string.logger_injected_toast, classDescriptor)",
                "appContext.getString(R.string.logger_removed_toast, smaliFileName)",
                "appContext.getString(R.string.logger_modified_dex, count)",
                "appContext.getString(R.string.logger_target_dex, count)",
        };
        for (String expression : expected) {
            assertEquals(expression, 1, count(src, expression));
        }
        assertEquals("no other resource lookups in the impl", 6, count(src, "R.string."));
    }

    @Test
    public void formatsProduceTheDocumentedTextForCalleeLocalInputs() throws IOException {
        ToastToolTextPort port = portFromResources(stringResources());
        assertEquals("Patching classes.dex …", port.patching("classes.dex"));
        assertEquals("Saved to: MPManager_toast.apk", port.savedTo("MPManager_toast.apk"));
        assertEquals("Injected toast into Lcom/example/app/MainActivity;",
                port.injectedToast("Lcom/example/app/MainActivity;"));
        assertEquals("Removed Toast calls from MainActivity.smali",
                port.removedToast("MainActivity.smali"));
        assertEquals("Modified 3 dex file(s)", port.modifiedDex(3));
        assertEquals("Target classes are in 2 dex file(s)", port.targetDex(2));
    }

    /** Fake port in the house style: android getString(resId, args) equals String.format. */
    private static ToastToolTextPort portFromResources(Map<String, String> resources) {
        return new ToastToolTextPort() {
            @Override public String patching(String entryName) {
                return String.format(resources.get("logger_patching"), entryName);
            }
            @Override public String savedTo(String fileName) {
                return String.format(resources.get("logger_saved_to"), fileName);
            }
            @Override public String injectedToast(String classDescriptor) {
                return String.format(resources.get("logger_injected_toast"), classDescriptor);
            }
            @Override public String removedToast(String smaliFileName) {
                return String.format(resources.get("logger_removed_toast"), smaliFileName);
            }
            @Override public String modifiedDex(int count) {
                return String.format(resources.get("logger_modified_dex"), count);
            }
            @Override public String targetDex(int count) {
                return String.format(resources.get("logger_target_dex"), count);
            }
        };
    }

    private static Map<String, String> stringResources() throws IOException {
        String xml = read(repoRoot().resolve("app/src/main/res/values/strings.xml"));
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
            if (p.resolve("app/src/main/res/values/strings.xml").toFile().exists()) return p;
        }
        throw new IllegalStateException("repo root with app/src/main/res not found from " + dir);
    }

    private static String read(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    private static int count(String text, String needle) {
        int found = 0;
        int index = 0;
        while ((index = text.indexOf(needle, index)) != -1) {
            found++;
            index += needle.length();
        }
        return found;
    }
}
