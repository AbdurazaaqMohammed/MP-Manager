package io.github.abdurazaaqmohammed.domain.apk.extract;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.regex.Pattern;
import io.github.abdu.domain.apk.extract.FrameworkFiles;

/** Pure pin/entry logic behind the downloadable framework APKs. */
public class FrameworkFilesTest {

    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");

    @Test
    public void entryNamesForSupportedApisMatchBundledNaming() {
        for (int api = 23; api <= 36; api++) {
            assertEquals("android_" + api + ".apk", FrameworkFiles.entryNameForApi(api));
            assertTrue("API " + api + " must be supported", FrameworkFiles.isSupportedApi(api));
        }
    }

    @Test
    public void unsupportedApisAreRejected() {
        int[] unsupported = {0, -1, 22, 37, 100};
        for (int api : unsupported) {
            assertFalse("API " + api + " must not be supported", FrameworkFiles.isSupportedApi(api));
            assertNull(FrameworkFiles.sha256ForApi(api));
            try {
                FrameworkFiles.entryNameForApi(api);
                fail("entryNameForApi(" + api + ") must reject unsupported APIs");
            } catch (IllegalArgumentException expected) {
                // Rejected as designed; clampApiLevel is the legacy-pick path.
            }
        }
    }

    @Test
    public void clampPreservesLegacySelectionBehaviour() {
        assertEquals(23, FrameworkFiles.clampApiLevel(22));
        assertEquals(23, FrameworkFiles.clampApiLevel(23));
        assertEquals(30, FrameworkFiles.clampApiLevel(30));
        assertEquals(36, FrameworkFiles.clampApiLevel(36));
        assertEquals(36, FrameworkFiles.clampApiLevel(99));
    }

    @Test
    public void shaMapIsCompleteAndPinned() {
        assertEquals(14, FrameworkFiles.ENTRY_SHA256.size());
        for (int api = 23; api <= 36; api++) {
            String sha = FrameworkFiles.sha256ForApi(api);
            assertTrue("sha for API " + api + " must be 64 lowercase hex chars",
                    sha != null && SHA256.matcher(sha).matches());
            assertEquals(sha, FrameworkFiles.ENTRY_SHA256.get(FrameworkFiles.entryNameForApi(api)));
        }
        assertEquals("53795de89e0128675bd362b0f5fc88826e37dd8cf827a060c15becfba0360bd5",
                FrameworkFiles.sha256ForApi(31));
        assertEquals("58143531250dcf3960d57dd5f31e51b80b7b196eae65c46dd6dbb7beb3da7378",
                FrameworkFiles.sha256ForApi(23));
        assertEquals("a10351f5cbb9f0e45cad95fbeda37178b8d1ff8a3cec223a3d188301d0d743ee",
                FrameworkFiles.sha256ForApi(36));
    }

    @Test
    public void archivePinsAreExact() {
        assertEquals(2393052L, FrameworkFiles.ZIP_SIZE);
        assertEquals("2a7fe97856ef29230b9a5f5cf6f315bb550031c0714bc757a8406336a3ef8ca6",
                FrameworkFiles.ZIP_SHA256);
        assertTrue(FrameworkFiles.ZIP_URL.startsWith("https://github.com/"));
        assertTrue(FrameworkFiles.ZIP_URL.endsWith("/framework-apks.zip"));
    }

    @Test
    public void allowlistAcceptsOnlyExactPinnedEntries() {
        assertTrue(FrameworkFiles.isAllowlistedEntry("android_31.apk"));
        assertFalse(FrameworkFiles.isAllowlistedEntry("android_22.apk"));
        assertFalse(FrameworkFiles.isAllowlistedEntry("android_37.apk"));
        assertFalse(FrameworkFiles.isAllowlistedEntry("../android_31.apk"));
        assertFalse(FrameworkFiles.isAllowlistedEntry("dir/android_31.apk"));
        assertFalse(FrameworkFiles.isAllowlistedEntry("android_31.apk.part"));
        assertFalse(FrameworkFiles.isAllowlistedEntry(""));
        assertFalse(FrameworkFiles.isAllowlistedEntry(null));
        assertNull(FrameworkFiles.sha256ForEntry("../android_31.apk"));
    }
}
