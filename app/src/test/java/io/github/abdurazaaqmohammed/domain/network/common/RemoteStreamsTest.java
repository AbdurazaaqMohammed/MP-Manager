package io.github.abdurazaaqmohammed.domain.network.common;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.domain.network.common.RemoteStreams;

/** NET3 bake case 14: copy keeps cancellation and clean pass-through. */
public class RemoteStreamsTest {

    @Test public void cancelledTransferStopsBeforeReadingMoreData() throws Exception {
        final int[] reads = {0};
        InputStream source = new InputStream() {
            @Override public int read() {
                reads[0]++;
                if (reads[0] == 2) Thread.currentThread().interrupt();
                return 7;
            }

            @Override public int read(byte[] buffer, int offset, int length) {
                reads[0]++;
                if (reads[0] == 2) Thread.currentThread().interrupt();
                buffer[offset] = 7;
                return 1;
            }
        };
        ByteArrayOutputStream destination = new ByteArrayOutputStream();
        try {
            RemoteStreams.copy(source, destination);
            fail("An interrupted thread must abort the transfer instead of streaming more data");
        } catch (InterruptedIOException expected) {
            assertTrue(expected.getMessage().contains("cancelled"));
            assertEquals(1, destination.size()); // chunk 1 written, then stopped
            assertEquals(2, reads[0]);           // no further read happened
        } finally {
            Thread.interrupted(); // clear the flag so JUnit's thread is reusable
        }
    }

    @Test public void cleanStreamIsPassedThroughUntouched() throws Exception {
        byte[] payload = "hello".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream destination = new ByteArrayOutputStream();
        RemoteStreams.copy(new ByteArrayInputStream(payload), destination);
        assertArrayEquals(payload, destination.toByteArray());
    }
}