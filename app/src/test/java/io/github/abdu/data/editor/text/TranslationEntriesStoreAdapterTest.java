package io.github.abdu.data.editor.text;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import io.github.abdu.data.editor.text.TranslationEntriesStoreAdapter;

public class TranslationEntriesStoreAdapterTest {
    @Test public void acceptsExactlyLimitThenRejectsSingleByte() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        OutputStream bounded = TranslationEntriesStoreAdapter.boundedOutput(bytes, 3);
        bounded.write(new byte[]{1, 2, 3});
        assertEquals(3, bytes.size());
        try {
            bounded.write(4);
            fail("Expected import size limit");
        } catch (IOException expected) {
            assertEquals(3, bytes.size());
        }
    }

    @Test public void rejectsOverflowChunkBeforeWritingIt() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        OutputStream bounded = TranslationEntriesStoreAdapter.boundedOutput(bytes, 3);
        bounded.write(1);
        try {
            bounded.write(new byte[]{2, 3, 4}, 0, 3);
            fail("Expected import size limit");
        } catch (IOException expected) {
            assertEquals(1, bytes.size());
        }
    }
}
