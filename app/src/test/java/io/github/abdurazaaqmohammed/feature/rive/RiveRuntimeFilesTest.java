package io.github.abdurazaaqmohammed.feature.rive;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.feature.rive.RiveRuntimeFiles;

public class RiveRuntimeFilesTest {

    @Test
    public void pinsMatchRiveAndroidAar() {
        assertEquals("11.17.2", RiveRuntimeFiles.VERSION);
        assertEquals("https://repo1.maven.org/maven2/app/rive/rive-android/"
                + "11.17.2/rive-android-11.17.2.aar", RiveRuntimeFiles.AAR_URL);
        assertEquals("f50bd4b7a5279b00189742fcdf2ad610d081c93f5294182b640f9b3f7c65abfd",
                RiveRuntimeFiles.AAR_SHA256);
        assertEquals(14026408L, RiveRuntimeFiles.AAR_SIZE);
    }

    @Test
    public void supportedAbisHaveEntryAndShaForAllFour() {
        assertEquals(4, RiveRuntimeFiles.ABIS.length);
        assertEquals(4, RiveRuntimeFiles.LIB_SHA256.size());
        for (String abi : new String[]{"arm64-v8a", "armeabi-v7a", "x86", "x86_64"}) {
            assertTrue(abi, RiveRuntimeFiles.isSupportedAbi(abi));
            assertEquals("jni/" + abi + "/librive-android.so",
                    RiveRuntimeFiles.aarEntryForAbi(abi));
            String sha = RiveRuntimeFiles.sha256ForAbi(abi);
            assertNotNull(abi, sha);
            assertEquals(abi, 64, sha.length());
        }
        assertEquals("b75eb26c59bf65d78b697c1ae9f8543dd373e4a208f826ca7852ea44db0e742a",
                RiveRuntimeFiles.sha256ForAbi("arm64-v8a"));
        assertEquals("759f8808a18fd675af2588ed1d3555233606075fd65d0c92c44ff4cc7c0aa85a",
                RiveRuntimeFiles.sha256ForAbi("x86_64"));
    }

    @Test
    public void unknownAbiIsRejected() {
        assertFalse(RiveRuntimeFiles.isSupportedAbi("riscv64"));
        assertFalse(RiveRuntimeFiles.isSupportedAbi(""));
        assertFalse(RiveRuntimeFiles.isSupportedAbi(null));
        assertNull(RiveRuntimeFiles.aarEntryForAbi("riscv64"));
        assertNull(RiveRuntimeFiles.aarEntryForAbi(null));
        assertNull(RiveRuntimeFiles.sha256ForAbi("riscv64"));
        assertNull(RiveRuntimeFiles.chooseAbi(new String[]{"riscv64"}));
        assertNull(RiveRuntimeFiles.chooseAbi(null));
    }

    @Test
    public void chooseAbiPrefersFirstSupportedInDeviceOrder() {
        assertEquals("x86_64", RiveRuntimeFiles.chooseAbi(
                new String[]{"riscv64", "x86_64", "arm64-v8a"}));
        assertEquals("arm64-v8a", RiveRuntimeFiles.chooseAbi(
                new String[]{"arm64-v8a", "x86_64"}));
    }

    @Test
    public void verifyBytesMatchesKnownSha256() {
        // SHA-256("abc") - independent of the implementation under test.
        String expected =
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        byte[] data = {'a', 'b', 'c'};
        assertEquals(expected, RiveRuntimeFiles.sha256Hex(data));
        assertTrue(RiveRuntimeFiles.verifyBytes(data, expected));
        assertFalse(RiveRuntimeFiles.verifyBytes(data,
                "0000000000000000000000000000000000000000000000000000000000000000"));
        assertFalse(RiveRuntimeFiles.verifyBytes(null, expected));
        assertFalse(RiveRuntimeFiles.verifyBytes(data, null));
    }
}
