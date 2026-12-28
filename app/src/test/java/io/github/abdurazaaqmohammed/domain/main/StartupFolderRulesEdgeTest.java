package io.github.abdurazaaqmohammed.domain.main;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Edge-case tests for StartupFolderRules.
 */
public class StartupFolderRulesEdgeTest {

    @Test
    public void resolveNullModeReturnsHome() {
        assertEquals("/home", StartupFolderRules.resolveStartupPath(null, "/saved", true, "/home"));
    }

    @Test
    public void resolveModeNotLastReturnsHome() {
        assertEquals("/home", StartupFolderRules.resolveStartupPath("recent", "/saved", true, "/home"));
    }

    @Test
    public void resolveLastModeNullSavedPathReturnsHome() {
        assertEquals("/home", StartupFolderRules.resolveStartupPath("last", null, true, "/home"));
    }

    @Test
    public void resolveLastModeEmptySavedPathReturnsHome() {
        assertEquals("/home", StartupFolderRules.resolveStartupPath("last", "", true, "/home"));
    }

    @Test
    public void resolveLastModeNotUsableReturnsHome() {
        assertEquals("/home", StartupFolderRules.resolveStartupPath("last", "/saved", false, "/home"));
    }

    @Test
    public void resolveLastModeUsableReturnsSavedPath() {
        assertEquals("/saved", StartupFolderRules.resolveStartupPath("last", "/saved", true, "/home"));
    }

    @Test
    public void resolveLastModeUsableNullHomeReturnsSavedPath() {
        assertEquals("/saved", StartupFolderRules.resolveStartupPath("last", "/saved", true, null));
    }

    @Test
    public void resolveModeNotLastNullHomeReturnsNull() {
        assertEquals(null, StartupFolderRules.resolveStartupPath("recent", "/saved", true, null));
    }

    @Test
    public void resolveVeryLongStringsArePreserved() {
        StringBuilder mode = new StringBuilder();
        for (int i = 0; i < 10000; i++) {
            mode.append('x');
        }
        StringBuilder saved = new StringBuilder();
        for (int i = 0; i < 10000; i++) {
            saved.append('y');
        }
        assertEquals("/home",
                StartupFolderRules.resolveStartupPath(mode.toString(), saved.toString(), true, "/home"));
        assertEquals(saved.toString(),
                StartupFolderRules.resolveStartupPath("last", saved.toString(), true, "/home"));
    }

    @Test
    public void resolveModeLastCaseSensitiveReturnsHome() {
        assertEquals("/home", StartupFolderRules.resolveStartupPath("LAST", "/saved", true, "/home"));
    }
}
