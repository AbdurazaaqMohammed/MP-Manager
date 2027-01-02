package io.github.abdurazaaqmohammed.domain.main;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import io.github.abdu.domain.main.StartupFolderRules;

/**
 * Edge-case tests for StartupFolderRules.defaultInstance.*/
public class StartupFolderRulesEdgeTest {

    @Test
    public void resolveNullModeReturnsHome() {
        assertEquals("/home", StartupFolderRules.defaultInstance.resolveStartupPath(null, "/saved", true, "/home"));
    }

    @Test
    public void resolveModeNotLastReturnsHome() {
        assertEquals("/home", StartupFolderRules.defaultInstance.resolveStartupPath("recent", "/saved", true, "/home"));
    }

    @Test
    public void resolveLastModeNullSavedPathReturnsHome() {
        assertEquals("/home", StartupFolderRules.defaultInstance.resolveStartupPath("last", null, true, "/home"));
    }

    @Test
    public void resolveLastModeEmptySavedPathReturnsHome() {
        assertEquals("/home", StartupFolderRules.defaultInstance.resolveStartupPath("last", "", true, "/home"));
    }

    @Test
    public void resolveLastModeNotUsableReturnsHome() {
        assertEquals("/home", StartupFolderRules.defaultInstance.resolveStartupPath("last", "/saved", false, "/home"));
    }

    @Test
    public void resolveLastModeUsableReturnsSavedPath() {
        assertEquals("/saved", StartupFolderRules.defaultInstance.resolveStartupPath("last", "/saved", true, "/home"));
    }

    @Test
    public void resolveLastModeUsableNullHomeReturnsSavedPath() {
        assertEquals("/saved", StartupFolderRules.defaultInstance.resolveStartupPath("last", "/saved", true, null));
    }

    @Test
    public void resolveModeNotLastNullHomeReturnsNull() {
        assertEquals(null, StartupFolderRules.defaultInstance.resolveStartupPath("recent", "/saved", true, null));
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
                StartupFolderRules.defaultInstance.resolveStartupPath(mode.toString(), saved.toString(), true, "/home"));
        assertEquals(saved.toString(),
                StartupFolderRules.defaultInstance.resolveStartupPath("last", saved.toString(), true, "/home"));
    }

    @Test
    public void resolveModeLastCaseSensitiveReturnsHome() {
        assertEquals("/home", StartupFolderRules.defaultInstance.resolveStartupPath("LAST", "/saved", true, "/home"));
    }
}
