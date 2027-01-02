package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import io.github.abdu.domain.apk.ArscHeapGuard;

public class ArscHeapGuardTest {

    @Test
    public void heap_thresholds() throws IOException {
        assertEquals(false, ArscHeapGuard.canLoadFullTable(0));
        assertEquals(false, ArscHeapGuard.canLoadFullTable(-1));
        assertEquals(true, ArscHeapGuard.canLoadFullTable(1024));
        ArscHeapGuard.ensureLoadable(1024);
        try {
            ArscHeapGuard.ensureLoadable(0);
            fail("expected IOException");
        } catch (IOException expected) {
        }
    }

    @Test
    public void table_bytes_plain_file() throws IOException {
        File temp = File.createTempFile("testarsc", ".arsc");
        try {
            try (OutputStream out = new FileOutputStream(temp)) {
                out.write("0123456789".getBytes("UTF-8"));
            }
            assertEquals(10, ArscHeapGuard.tableBytes(temp));
        } finally {
            temp.delete();
        }
        try {
            ArscHeapGuard.tableBytes(new File("/nonexistent/definitely-absent.arsc"));
            fail("expected IOException");
        } catch (IOException expected) {
        }
    }
}