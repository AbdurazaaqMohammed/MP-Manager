package io.github.abdurazaaqmohammed.re;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Map;
import io.github.abdu.re.NativeReFiles;

public class NativeReFilesTest {

    @Test
    public void pinsMatchHostedNativeReZips() {
        assertEquals("https://github.com/AbdurazaaqMohammed/MP-Manager/releases/download/"
                + "native-tools-v1/native-re-arm64-v8a.zip",
                NativeReFiles.zipUrlForAbi("arm64-v8a"));
        assertEquals("da5cce97b61d98eb43d45900611dc9b14dcbab6b282ee95bf8a0bf16923c9f6d",
                NativeReFiles.zipSha256ForAbi("arm64-v8a"));
        assertEquals(2319196L, NativeReFiles.zipSizeForAbi("arm64-v8a"));

        assertEquals("69f7db421f74fbb9a0c78cbefab2712ec81d08de48de2e9c4a225943b8d331c7",
                NativeReFiles.zipSha256ForAbi("armeabi-v7a"));
        assertEquals(558036L, NativeReFiles.zipSizeForAbi("armeabi-v7a"));

        assertEquals("7340cc6c98c60628f0cf0e2a5f04f932ce5cd3ccf5f9ea90dd64e1f4fb187a60",
                NativeReFiles.zipSha256ForAbi("x86"));
        assertEquals(579632L, NativeReFiles.zipSizeForAbi("x86"));

        assertEquals("e57d10828bb143d347ff46c4a31b73c5c4eb2a417a351411be40ff80ea1bfbc6",
                NativeReFiles.zipSha256ForAbi("x86_64"));
        assertEquals(2378467L, NativeReFiles.zipSizeForAbi("x86_64"));

        assertEquals("https://github.com/AbdurazaaqMohammed/MP-Manager/releases/download/"
                + "native-tools-v1/native-re-x86.zip", NativeReFiles.zipUrlForAbi("x86"));
    }

    @Test
    public void capstoneShasPinnedForAllFourAbis() {
        assertEquals("9ac6ea01925a27a3dece1fb7087cd170707be8843ee49f848d5b15d96348fd32",
                NativeReFiles.capstoneSha256ForAbi("arm64-v8a"));
        assertEquals("21aa39f2f71bbf1484629d746f93140c55ee905f1bb645667eacd8c41ef887f0",
                NativeReFiles.capstoneSha256ForAbi("armeabi-v7a"));
        assertEquals("b2a62e503c5b719d31ee2589bfe82238c6af017a9b726bfd6b0fa69330125286",
                NativeReFiles.capstoneSha256ForAbi("x86"));
        assertEquals("4df56efe0a161137bf2ec782701ad8069ac524f05400ae72ebb9bb2fbdb0c25d",
                NativeReFiles.capstoneSha256ForAbi("x86_64"));
    }

    @Test
    public void ghidraEntriesOnlyOn64BitAbis() {
        assertTrue(NativeReFiles.supportsGhidra("arm64-v8a"));
        assertTrue(NativeReFiles.supportsGhidra("x86_64"));
        assertFalse(NativeReFiles.supportsGhidra("armeabi-v7a"));
        assertFalse(NativeReFiles.supportsGhidra("x86"));

        assertEquals("78dddcf7411dc6ca8f9174bf82e2a5322e11cdbaab931db9212ffb63c59a3225",
                NativeReFiles.ghidraSha256ForAbi("arm64-v8a"));
        assertEquals("21d37fe776b6196402701320c27a7f34888ccba122ad3dc94cda73853f34ed2a",
                NativeReFiles.ghidraSha256ForAbi("x86_64"));
        assertNull(NativeReFiles.ghidraSha256ForAbi("armeabi-v7a"));
        assertNull(NativeReFiles.ghidraSha256ForAbi("x86"));

        for (String abi : new String[]{"arm64-v8a", "x86_64"}) {
            Map<String, String> entries = NativeReFiles.expectedEntries(abi);
            assertNotNull(abi, entries);
            assertEquals(abi, 6, entries.size());
            assertEquals(NativeReFiles.capstoneSha256ForAbi(abi),
                    entries.get("libmp_capstone_jni.so"));
            assertEquals(NativeReFiles.ghidraSha256ForAbi(abi),
                    entries.get("libmp_ghidra.so"));
            for (String spec : NativeReFiles.SPEC_FILES) {
                assertEquals(abi + " " + spec, NativeReFiles.specSha256ForFile(spec),
                        entries.get("ghidra/" + spec));
            }
        }

        for (String abi : new String[]{"armeabi-v7a", "x86"}) {
            Map<String, String> entries = NativeReFiles.expectedEntries(abi);
            assertNotNull(abi, entries);
            assertEquals(abi, 1, entries.size());
            assertEquals(NativeReFiles.capstoneSha256ForAbi(abi),
                    entries.get("libmp_capstone_jni.so"));
            assertFalse(entries.containsKey("libmp_ghidra.so"));
        }
    }

    @Test
    public void specShaMapIsComplete() {
        assertEquals(4, NativeReFiles.SPEC_FILES.length);
        assertEquals(4, NativeReFiles.SPEC_SHA256.size());
        assertEquals("c629661d03e935e9b143bc52168775304b4b6c2e751d7496a80e9f6651598053",
                NativeReFiles.specSha256ForFile("AARCH64.cspec"));
        assertEquals("772dcc907edd8752b90d18f79d0e4d70d70dba6351ea3fe9ce16255819efb177",
                NativeReFiles.specSha256ForFile("AARCH64.ldefs"));
        assertEquals("0aa7e7007413856a94e881c87b0b6c9f5a9b939497545b80add13a9fc9d0b0e8",
                NativeReFiles.specSha256ForFile("AARCH64.pspec"));
        assertEquals("0e02c76ad321a45b9f3c30b0c4bee3821ae15be3428dd4e6278c1da6a367b307",
                NativeReFiles.specSha256ForFile("AARCH64.sla"));
        assertNull(NativeReFiles.specSha256ForFile("AARCH64.other"));
        assertNull(NativeReFiles.specSha256ForFile(null));
        for (String sha : NativeReFiles.SPEC_SHA256.values()) {
            assertEquals(64, sha.length());
        }
    }

    @Test
    public void unknownAbiIsRejected() {
        for (String abi : new String[]{"riscv64", "", null}) {
            assertFalse(String.valueOf(abi), NativeReFiles.isSupportedAbi(abi));
            assertFalse(NativeReFiles.supportsGhidra(abi));
            assertNull(NativeReFiles.zipFileNameForAbi(abi));
            assertNull(NativeReFiles.zipUrlForAbi(abi));
            assertNull(NativeReFiles.zipSha256ForAbi(abi));
            assertEquals(-1L, NativeReFiles.zipSizeForAbi(abi));
            assertNull(NativeReFiles.capstoneSha256ForAbi(abi));
            assertNull(NativeReFiles.ghidraSha256ForAbi(abi));
            assertNull(NativeReFiles.expectedEntries(abi));
        }
        assertNull(NativeReFiles.chooseAbi(new String[]{"riscv64"}));
        assertNull(NativeReFiles.chooseAbi(null));
    }

    @Test
    public void chooseAbiPrefersFirstSupportedInDeviceOrder() {
        assertEquals(4, NativeReFiles.ABIS.length);
        assertEquals("x86_64", NativeReFiles.chooseAbi(
                new String[]{"riscv64", "x86_64", "arm64-v8a"}));
        assertEquals("arm64-v8a", NativeReFiles.chooseAbi(
                new String[]{"arm64-v8a", "x86_64"}));
    }

    @Test
    public void verifyBytesMatchesKnownSha256() {
        // SHA-256("abc") - independent of the implementation under test.
        String expected =
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        byte[] data = {'a', 'b', 'c'};
        assertEquals(expected, NativeReFiles.sha256Hex(data));
        assertTrue(NativeReFiles.verifyBytes(data, expected));
        assertFalse(NativeReFiles.verifyBytes(data,
                "0000000000000000000000000000000000000000000000000000000000000000"));
        assertFalse(NativeReFiles.verifyBytes(null, expected));
        assertFalse(NativeReFiles.verifyBytes(data, null));
    }
}
