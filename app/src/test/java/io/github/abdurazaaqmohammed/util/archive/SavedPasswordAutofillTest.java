package io.github.abdurazaaqmohammed.util.archive;

import org.junit.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import io.github.abdu.util.archive.ArchiveUtil;
import io.github.abdu.util.archive.SavedPasswordAutofill;

public class SavedPasswordAutofillTest {

    @Test
    public void returnsFirstWorkingPasswordAndStops() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        char[] winner = SavedPasswordAutofill.trySaved(List.of("wrong-1", "right", "wrong-2"),
                password -> {
                    attempts.incrementAndGet();
                    if (!new String(password).equals("right")) throw wrongPassword();
                });
        assertArrayEquals("right".toCharArray(), winner);
        assertEquals(2, attempts.get());
    }

    @Test
    public void skipsBlankCandidatesWithoutCountingThem() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        char[] winner = SavedPasswordAutofill.trySaved(List.of("", "right"), password -> {
            attempts.incrementAndGet();
            if (!new String(password).equals("right")) throw wrongPassword();
        });
        assertArrayEquals("right".toCharArray(), winner);
        assertEquals(1, attempts.get());
    }

    @Test
    public void nonPasswordFailurePropagatesImmediately() {
        IllegalStateException failure = new IllegalStateException("disk gone");
        AtomicInteger attempts = new AtomicInteger();
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> SavedPasswordAutofill.trySaved(List.of("one", "two"), password -> {
                    attempts.incrementAndGet();
                    throw failure;
                }));
        assertSame(failure, thrown);
        assertEquals(1, attempts.get());
    }

    @Test
    public void honoursTheAttemptLimit() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        char[] winner = SavedPasswordAutofill.trySaved(
                List.of("a", "b", "c", "right"), 3, password -> {
                    attempts.incrementAndGet();
                    if (!new String(password).equals("right")) throw wrongPassword();
                });
        assertNull(winner);
        assertEquals(3, attempts.get());
    }

    @Test
    public void emptyInputsReturnNull() throws Exception {
        assertNull(SavedPasswordAutofill.trySaved(null, password -> { }));
        assertNull(SavedPasswordAutofill.trySaved(List.of(), password -> { }));
        assertNull(SavedPasswordAutofill.trySaved(List.of("", ""), password -> { }));
    }

    @Test
    public void negativeLimitIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> SavedPasswordAutofill.trySaved(List.of("a"), -1, password -> { }));
    }

    private static ArchiveUtil.ArchivePasswordException wrongPassword() {
        return new ArchiveUtil.ArchivePasswordException(true, "wrong password");
    }
}
