package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.os.SystemClock;

import androidx.test.platform.app.InstrumentationRegistry;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Small executable ELF fixture and main-thread access for the Native RE regressions. */
public final class NativeReTestSupport {
    public static final Instrumentation INSTRUMENTATION = InstrumentationRegistry.getInstrumentation();

    private NativeReTestSupport() {}

    public static File workspace() throws Exception {
        Context context = INSTRUMENTATION.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        File dir = File.createTempFile("native-re-regression-", "", context.getCacheDir());
        assertTrue(dir.delete());
        assertTrue(dir.mkdir());
        return dir;
    }

    public static File elf(File dir, String name, long entry) throws Exception {
        ByteBuffer b = ByteBuffer.allocate(0x1c0).order(ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[]{0x7f, 'E', 'L', 'F', 2, 1, 1});
        b.putShort(16, (short) 3);
        b.putShort(18, (short) 0xb7);
        b.putInt(20, 1);
        b.putLong(24, entry);
        b.putLong(32, 0x40);
        b.putLong(40, 0x100);
        b.putShort(52, (short) 64);
        b.putShort(54, (short) 56);
        b.putShort(56, (short) 1);
        b.putShort(58, (short) 64);
        b.putShort(60, (short) 3);
        b.putShort(62, (short) 1);
        // One RX load segment containing AArch64 nop; ret.
        b.putInt(0x40, 1);
        b.putInt(0x44, 5);
        b.putLong(0x48, 0x80);
        b.putLong(0x50, 0x1000);
        b.putLong(0x58, 0x1000);
        b.putLong(0x60, 8);
        b.putLong(0x68, 8);
        b.putLong(0x70, 4);
        b.putInt(0x80, 0xd503201f);
        b.putInt(0x84, 0xd65f03c0);
        byte[] names = "\0.shstrtab\0.text\0".getBytes(StandardCharsets.US_ASCII);
        b.position(0x90);
        b.put(names);
        b.putInt(0x140, 1);
        b.putInt(0x144, 3);
        b.putLong(0x158, 0x90);
        b.putLong(0x160, names.length);
        b.putLong(0x170, 1);
        b.putInt(0x180, 11);
        b.putInt(0x184, 1);
        b.putLong(0x188, 6);
        b.putLong(0x190, 0x1000);
        b.putLong(0x198, 0x80);
        b.putLong(0x1a0, 8);
        b.putLong(0x1b0, 4);
        File file = new File(dir, name);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(b.array());
        }
        return file;
    }

    public static Object field(Object owner, String name) {
        try {
            Field field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(owner);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    static Object invoke(Object owner, String name, Class<?>[] types, Object... arguments) {
        try {
            Method method = owner.getClass().getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method.invoke(owner, arguments);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    public static void awaitMain(String label, BooleanSupplier condition) {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        boolean[] matched = {false};
        while (!matched[0] && SystemClock.uptimeMillis() < deadline) {
            INSTRUMENTATION.runOnMainSync(() -> matched[0] = condition.getAsBoolean());
            if (!matched[0]) SystemClock.sleep(20);
        }
        assertTrue(label, matched[0]);
    }

    @SuppressWarnings("unchecked")
    public static <T extends Activity> T recreate(T activity) {
        Instrumentation.ActivityMonitor monitor = INSTRUMENTATION.addMonitor(
                activity.getClass().getName(), null, false);
        try {
            INSTRUMENTATION.runOnMainSync(activity::recreate);
            Activity restored = monitor.waitForActivityWithTimeout(10_000);
            assertNotNull(activity.getClass().getSimpleName() + " recreated", restored);
            assertTrue("New activity instance", restored != activity);
            INSTRUMENTATION.waitForIdleSync();
            return (T) restored;
        } finally {
            INSTRUMENTATION.removeMonitor(monitor);
        }
    }

    public static void delete(File file) {
        if (file == null) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) delete(child);
        file.delete();
    }
}
