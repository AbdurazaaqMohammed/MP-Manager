package io.github.abdurazaaqmohammed.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.util.Exceptions;

public class ExceptionsTest {

    @Test
    public void briefMessageReturnsNormalMessageAsIs() {
        assertEquals("boom", Exceptions.briefMessage(new RuntimeException("boom")));
    }

    @Test
    public void briefMessageReturnsToStringForNullMessage() {
        Throwable t = new RuntimeException();
        assertEquals(t.toString(), Exceptions.briefMessage(t));
    }

    @Test
    public void briefMessageReturnsToStringForBlankMessage() {
        Throwable whitespace = new RuntimeException("   ");
        assertEquals(whitespace.toString(), Exceptions.briefMessage(whitespace));
        Throwable empty = new RuntimeException("");
        assertEquals(empty.toString(), Exceptions.briefMessage(empty));
    }

    @Test
    public void briefMessageReturnsEmptyStringForNullThrowable() {
        assertEquals("", Exceptions.briefMessage(null));
    }
}
