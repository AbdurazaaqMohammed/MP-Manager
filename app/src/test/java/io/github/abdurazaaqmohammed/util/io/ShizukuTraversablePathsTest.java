package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import java.util.Map;
import io.github.abdu.util.io.ShizukuTraversablePaths;

public class ShizukuTraversablePathsTest {

    @Test
    public void candidateGroupingCoversKnownDataTreesAndExcludesInaccessibleRoots() {
        Map<String, List<String>> underData = ShizukuTraversablePaths.candidateTargetsByDirectChild("/data");
        assertTrue(underData.containsKey("anr"));
        assertTrue(underData.containsKey("local"));
        assertTrue(underData.containsKey("misc"));
        assertTrue(underData.containsKey("tombstones"));
        assertFalse(underData.containsKey("app"));
        assertFalse(underData.containsKey("user"));

        List<String> localProbes = underData.get("local");
        assertNotNull(localProbes);
        assertEquals("/data/local", localProbes.get(0));
        assertTrue(localProbes.contains("/data/local/tmp"));
        assertTrue(localProbes.contains("/data/local/traces"));

        Map<String, List<String>> underLocal = ShizukuTraversablePaths.candidateTargetsByDirectChild("/data/local/");
        assertTrue(underLocal.containsKey("tmp"));
        assertTrue(underLocal.containsKey("traces"));

        assertTrue(ShizukuTraversablePaths.candidateTargetsByDirectChild("/data/app").isEmpty());
        assertNull(ShizukuTraversablePaths.buildProbeCommand("/data/app"));
    }

    @Test
    public void probeCommandQuotesPathsAndChecksBothChildAndDescendants() {
        String cmd = ShizukuTraversablePaths.buildProbeCommand("/data/local");
        assertNotNull(cmd);
        assertTrue(cmd.startsWith("test -d '/data/local' || exit 4;"));
        assertTrue(cmd.contains("'/data/local/tmp'"));
        assertTrue(cmd.contains("LC_ALL=C ls -A --"));
        assertTrue(cmd.endsWith("; true"));
    }

    @Test
    public void parseProbeRecordsHandlesLsMetadataAndFallbackWithoutLsLine() {
        String stdout = String.join("\n",
                ShizukuTraversablePaths.ENTRY_MARKER + "anr",
                "drwxrwxr-x 2 system system 3452 2026-11-27 22:51 /data/anr",
                ShizukuTraversablePaths.ENTRY_MARKER + "local",
                ShizukuTraversablePaths.ENTRY_MARKER + "misc",
                "drwxrwx--t 72 system misc 3452 2026-09-30 07:00 /data/misc"
        );
        List<ShizukuTraversablePaths.ProbedChild> records =
                ShizukuTraversablePaths.parseProbeRecords(stdout);
        assertEquals(3, records.size());

        assertEquals("anr", records.get(0).name);
        assertNotNull(records.get(0).lsLine);
        assertTrue(records.get(0).lsLine.endsWith("/data/anr"));

        assertEquals("local", records.get(1).name);
        assertNull(records.get(1).lsLine);

        assertEquals("misc", records.get(2).name);
        assertNotNull(records.get(2).lsLine);
    }

    @Test
    public void traversableAncestorCheckRecognizesRestrictedIntermediatesWithoutEmulatedLeak() {
        assertTrue(ShizukuTraversablePaths.isTraversableOrDescendant("/data"));
        assertTrue(ShizukuTraversablePaths.isTraversableOrDescendant("/data/local"));
        assertTrue(ShizukuTraversablePaths.isTraversableOrDescendant("/data/local/tmp"));
        assertTrue(ShizukuTraversablePaths.isTraversableOrDescendant("/data/local/tmp/subdir"));
        assertFalse(ShizukuTraversablePaths.isTraversableOrDescendant("/data/app"));
        assertFalse(ShizukuTraversablePaths.isTraversableOrDescendant("/storage/emulated"));
        assertFalse(ShizukuTraversablePaths.isTraversableOrDescendant("/storage/emulated/0"));
        assertFalse(ShizukuTraversablePaths.isTraversableOrDescendant("/"));
    }
}
