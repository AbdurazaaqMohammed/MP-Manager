package io.github.abdu.ui.viewer;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.ui.viewer.SharedPathResolver;

/** Verifies parsing of the root find stat output used by SharedPathResolver. */
public class SharedPathResolverStatTest {

    @Test
    public void picksSizeMatchOverFirstPath() {
        String out = ""
                + "100::/data/data/a/files/notes.txt\n"
                + "42::/data/user/0/b/cache/notes.txt\n";
        SharedPathResolver.Hit hit = SharedPathResolver.hitFromStatOutput(out, 42L);
        assertEquals("/data/user/0/b/cache/notes.txt", hit.path);
        assertTrue(hit.sizeMatched);
    }

    @Test
    public void fallsBackToFirstNameMatch() {
        String out = ""
                + "100::/data/data/a/files/notes.txt\n"
                + "200::/data/user/0/b/cache/notes.txt\n";
        SharedPathResolver.Hit hit = SharedPathResolver.hitFromStatOutput(out, 42L);
        assertEquals("/data/data/a/files/notes.txt", hit.path);
        assertTrue(!hit.sizeMatched);
    }

    @Test
    public void skipsGarbageAndEmptyLines() {
        String out = ""
                + "find: '/data/user_de/0/x': No such file or directory\n"
                + "\n"
                + "not-a-stat-line\n"
                + "55::/data/data/c/d/cfg.json\n";
        SharedPathResolver.Hit hit = SharedPathResolver.hitFromStatOutput(out, 55L);
        assertEquals("/data/data/c/d/cfg.json", hit.path);
        assertTrue(hit.sizeMatched);
    }

    @Test
    public void nullAndNoOutputYieldNull() {
        assertNull(SharedPathResolver.hitFromStatOutput(null, 10L));
        assertNull(SharedPathResolver.hitFromStatOutput("", 10L));
    }
}
