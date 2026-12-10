package io.github.abdurazaaqmohammed.testkit;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;

public class ByteFixturesTest {

    @Test
    public void rampIsDeterministicAndSeedDependent() {
        assertArrayEquals(new byte[]{5, 6, 7, 8}, ByteFixtures.ramp(4, 5));
        assertArrayEquals(ByteFixtures.ramp(1024, 9), ByteFixtures.ramp(1024, 9));
        assertNotEquals(Arrays.hashCode(ByteFixtures.ramp(1024, 9)),
                Arrays.hashCode(ByteFixtures.ramp(1024, 10)));
    }

    @Test
    public void pseudoRandomRepeatsForTheSameSeed() {
        assertArrayEquals(ByteFixtures.pseudoRandom(512, 42), ByteFixtures.pseudoRandom(512, 42));
        assertNotEquals(Arrays.hashCode(ByteFixtures.pseudoRandom(512, 42)),
                Arrays.hashCode(ByteFixtures.pseudoRandom(512, 43)));
    }

    @Test
    public void repeatAndConcatKeepOrder() {
        byte[] unit = {1, 2, 3};
        assertArrayEquals(new byte[]{1, 2, 3, 1, 2}, ByteFixtures.repeat(unit, 5));
        assertArrayEquals(new byte[]{1, 2, 9, 3, 4},
                ByteFixtures.concat(new byte[]{1, 2}, new byte[]{9}, new byte[]{3, 4}));
    }

    @Test
    public void insertSplitsSourceAtPosition() {
        byte[] source = ByteFixtures.utf8("hello world");
        assertArrayEquals(ByteFixtures.utf8("hello big world"),
                ByteFixtures.insert(source, 6, ByteFixtures.utf8("big ")));
    }

    @Test
    public void invalidArgumentsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> ByteFixtures.ramp(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> ByteFixtures.repeat(new byte[0], 3));
        assertThrows(IllegalArgumentException.class,
                () -> ByteFixtures.insert(new byte[2], 3, new byte[1]));
    }

    @Test
    public void utf8RoundTrips() {
        String text = "manifest \u00e9\u4e16\u754c";
        assertEquals(text, new String(ByteFixtures.utf8(text), StandardCharsets.UTF_8));
    }
}
