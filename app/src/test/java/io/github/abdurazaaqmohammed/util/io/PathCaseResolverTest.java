package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assume.assumeTrue;

import org.junit.Test;

import java.io.File;

import io.github.abdurazaaqmohammed.testkit.TestWorkspace;
import io.github.abdu.util.io.PathCaseResolver;

public class PathCaseResolverTest {

    @Test
    public void resolvesEachSegmentIgnoringCase() throws Exception {
        try (TestWorkspace workspace = TestWorkspace.create()) {
            File actual = workspace.file("Download/Sub Folder");
            actual.mkdirs();
            File wrongCase = workspace.existingFile("download/sub folder");
            // Windows and default macOS volumes resolve any case, so there is
            // nothing to recover there; the Android disk is case-sensitive.
            assumeTrue(!wrongCase.exists());
            assertEquals(actual.getAbsolutePath(),
                    PathCaseResolver.resolve(wrongCase).getAbsolutePath());
        }
    }

    @Test
    public void keepsExactPathUntouched() throws Exception {
        try (TestWorkspace workspace = TestWorkspace.create()) {
            File actual = workspace.file("DCIM");
            actual.mkdirs();
            assertEquals(actual.getAbsolutePath(),
                    PathCaseResolver.resolve(actual).getAbsolutePath());
        }
    }

    @Test
    public void returnsInputWhenSegmentIsMissing() throws Exception {
        try (TestWorkspace workspace = TestWorkspace.create()) {
            workspace.file("Download").mkdirs();
            File missing = workspace.existingFile("Download/nope");
            assertEquals(missing.getAbsolutePath(),
                    PathCaseResolver.resolve(missing).getAbsolutePath());
        }
    }

    @Test
    public void returnsInputOnAmbiguousCaseMatch() throws Exception {
        try (TestWorkspace workspace = TestWorkspace.create()) {
            File upper = workspace.file("Folder");
            upper.mkdirs();
            File lower = workspace.existingFile("folder");
            // Windows and default macOS volumes cannot hold both names.
            assumeTrue(lower.mkdirs() && lower.isDirectory() && !lower.equals(upper));
            File wrong = workspace.existingFile("FOLDER");
            assertEquals(wrong.getAbsolutePath(),
                    PathCaseResolver.resolve(wrong).getAbsolutePath());
        }
    }

    @Test
    public void doesNotTouchSyntheticProviderPaths() {
        File saf = new File("saf:com.android.externalstorage.documents/tree/primary");
        assertEquals(saf, PathCaseResolver.resolve(saf));
        assertNull(PathCaseResolver.resolve((File) null));
    }
}
