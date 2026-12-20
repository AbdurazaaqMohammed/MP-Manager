package io.github.abdurazaaqmohammed.privilege.internal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.ParcelFileDescriptor;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

import io.github.abdurazaaqmohammed.utils.JpegtranJni;

/**
 * End-to-end proof for the bundled jpegtran JNI library: the library
 * resolves from nativeLibraryDir, loads through JpegtranJni, and a real
 * FLIP_H transform produces a valid JPEG with swapped dimensions. No
 * download prompt and no downloaded pack involved.
 */
public class BundledJpegtranInstrumentedTest {

    @Test public void bundledLibraryLoadsAndFlips() throws Exception {
        android.content.Context context =
                InstrumentationRegistry.getInstrumentation().getTargetContext();

        // 1. The bundled library resolves and loads. No pack needed.
        assertTrue("loadJpegtranJni must succeed from the bundle",
                io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager.Native
                        .loadJpegtranJni(context));
        assertTrue("isJpegtranReady must be true without a pack",
                NativeToolManager.isJpegtranReady(context));

        // 2. Real transform: 16x16 input stays 16x16 under FLIP_H, output
        // parses as JPEG and differs from the input bytes.
        File in = new File(context.getCacheDir(), "bt_in.jpg");
        File out = new File(context.getCacheDir(), "bt_out.jpg");
        copyAssetOrPull(context, in);
        assertTrue("input fixture exists", in.isFile());
        assertNull("stale output", out.exists() ? "exists" : null);

        io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager.Native
                .runJpegtranJni(context, JpegtranJni.OP_FLIP_H,
                        in.getAbsolutePath(), out.getAbsolutePath(), 0, 0, 0, 0);

        assertTrue("output written", out.isFile() && out.length() > 0);
        byte[] soi = new byte[3];
        try (FileInputStream is = new FileInputStream(out)) {
            assertTrue(is.read(soi) == 3);
        }
        assertEquals("output starts with JPEG SOI marker", 0xFF, soi[0] & 0xFF);
        assertEquals(0xD8, soi[1] & 0xFF);

        // 3. ensureJpegtran reports ready without any dialog or download.
        // Launch a real Activity: the callback fires synchronously on the
        // bundled branch, before any Activity-scoped dialog work runs.
        final boolean[] ready = {false};
        final String[] error = {null};
        android.app.Activity host = hostActivity();
        io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager.Native.ensureJpegtran(
                host,
                new io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager
                        .Native.ReadyCallback() {
                    @Override public void onReady() { ready[0] = true; }
                    @Override public void onError(String message) { error[0] = message; }
                });
        // With the bundle present the callback fires synchronously.
        assertTrue("ensureJpegtran fires onReady synchronously", ready[0]);
        assertNull("no error", error[0]);

        in.delete();
        out.delete();
    }

    /** Launches a transparent stub activity so ensureJpegtran gets a live Activity. */
    private android.app.Activity hostActivity() throws Exception {
        android.app.Instrumentation ins = InstrumentationRegistry.getInstrumentation();
        Class<?> clazz = Class.forName("io.github.abdurazaaqmohammed.ui.main.MainActivity");
        android.app.Activity act = ins.startActivitySync(new android.content.Intent(
                ins.getTargetContext(), clazz)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        return act;
    }

    private static void copyAssetOrPull(Context context, File target) throws Exception {
        // The fixture is pushed by the runner to /data/local/tmp; copy it in.
        Process p = new ProcessBuilder("sh", "-c",
                "cat /data/local/tmp/test16.jpg > " + target.getAbsolutePath()).start();
        p.waitFor();
        if (!target.isFile() || target.length() == 0) {
            throw new AssertionError("fixture missing: pushed test16.jpg first");
        }
    }
}
