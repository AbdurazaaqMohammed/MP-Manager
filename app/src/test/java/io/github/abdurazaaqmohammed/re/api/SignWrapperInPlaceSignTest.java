package io.github.abdurazaaqmohammed.re.api;

import io.github.abdurazaaqmohammed.re.api.SignWrapper;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;

public class SignWrapperInPlaceSignTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private static byte[] bytes(long size) {
        byte[] data = new byte[(int) size];
        for (int i = 0; i < data.length; i++) data[i] = (byte) i;
        return data;
    }

    @Test
    public void successSwapsSignedOutputIntoPlace() throws Exception {
        File dir = temp.newFolder();
        File original = new File(dir, "app.apk");
        File signed = new File(dir, "app.apk.tmp");
        java.nio.file.Files.write(original.toPath(), bytes(2048));
        java.nio.file.Files.write(signed.toPath(), bytes(1024));

        SignWrapper.finishInPlaceSign(original, signed);

        assertTrue("original path must now hold the signed output",
                original.isFile() && original.length() == 1024);
        assertFalse("temp must be gone", signed.exists());
        assertFalse("backup must be cleaned up",
                new File(dir, "app.apk.signbak").exists());
    }

    @Test
    public void failedSwapKeepsTheOriginal() throws Exception {
        File dir = temp.newFolder();
        File original = new File(dir, "app.apk");
        // a missing output makes File.renameTo return false on every platform,
        // which drives the method into the restore path
        File signed = new File(dir, "app.apk.tmp");
        java.nio.file.Files.write(original.toPath(), bytes(2048));

        try {
            SignWrapper.finishInPlaceSign(original, signed);
            fail("expected IOException");
        } catch (IOException expected) {
        }
        assertTrue("original must survive a failed swap",
                original.isFile() && original.length() == 2048);
        assertFalse("backup must be restored away",
                new File(dir, "app.apk.signbak").exists());
    }
}
