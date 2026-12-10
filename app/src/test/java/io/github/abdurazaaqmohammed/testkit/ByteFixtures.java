package io.github.abdurazaaqmohammed.testkit;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;

/**
 * Deterministic binary payloads for codec, archive and diff fixtures.
 *
 * <p>All generators are seeded: a failing test reproduces byte-for-byte when
 * rerun. Avoids {@code Math.random()} and time-dependent data in fixture
 * files.
 */
public final class ByteFixtures {

    private ByteFixtures() {
    }

    /**
     * Fills {@code length} bytes with a repeating 8-bit ramp shifted by
     * {@code seed}. Cheap to eyeball in a hex dump and changes predictably
     * when the seed changes.
     */
    public static byte[] ramp(int length, int seed) {
        if (length < 0) throw new IllegalArgumentException("Negative length: " + length);
        byte[] data = new byte[length];
        for (int i = 0; i < length; i++) data[i] = (byte) (seed + i);
        return data;
    }

    /** {@code length} pseudo-random bytes from a fixed seed. */
    public static byte[] pseudoRandom(int length, long seed) {
        if (length < 0) throw new IllegalArgumentException("Negative length: " + length);
        byte[] data = new byte[length];
        new Random(seed).nextBytes(data);
        return data;
    }

    /** Repeats {@code unit} until at least {@code length} bytes exist, then truncates. */
    public static byte[] repeat(byte[] unit, int length) {
        if (unit.length == 0) throw new IllegalArgumentException("Empty repeat unit");
        if (length < 0) throw new IllegalArgumentException("Negative length: " + length);
        byte[] data = new byte[length];
        for (int i = 0; i < length; i++) data[i] = unit[i % unit.length];
        return data;
    }

    /** UTF-8 text as bytes; keeps fixture code free of charset noise. */
    public static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /** Concatenates arrays in order without copying twice. */
    public static byte[] concat(byte[]... parts) {
        int total = 0;
        for (byte[] part : parts) total += part.length;
        byte[] data = new byte[total];
        int offset = 0;
        for (byte[] part : parts) {
            System.arraycopy(part, 0, data, offset, part.length);
            offset += part.length;
        }
        return data;
    }

    /**
     * Inserts {@code insert} into {@code source} at {@code position}.
     * Useful for diff fixtures that model a mid-file insertion.
     */
    public static byte[] insert(byte[] source, int position, byte[] insert) {
        if (position < 0 || position > source.length)
            throw new IllegalArgumentException("Insertion point out of range: " + position);
        return concat(Arrays.copyOfRange(source, 0, position), insert,
                Arrays.copyOfRange(source, position, source.length));
    }
}
