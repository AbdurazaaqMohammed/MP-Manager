package io.github.abdurazaaqmohammed.domain.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.main.StartupRestoreRules;

/** Unit tests for {@link StartupRestoreRules}. */
public class StartupRestoreRulesTest {

    private final StartupRestoreRules rules = StartupRestoreRules.defaultInstance;





    @Test
    public void isValidLastPane_acceptsOneAndTwo() {
        assertTrue(rules.isValidLastPane(1));
        assertTrue(rules.isValidLastPane(2));
    }

    @Test
    public void isValidLastPane_rejectsOutOfRange() {
        assertFalse(rules.isValidLastPane(0));
        assertFalse(rules.isValidLastPane(3));
        assertFalse(rules.isValidLastPane(-1));
    }


    @Test
    public void zipPathOrDefault_mapsNullToEmpty() {
        assertEquals("", rules.zipPathOrDefault(null));
        assertEquals("", rules.zipPathOrDefault(""));
    }

    @Test
    public void zipPathOrDefault_keepsPresentPath() {
        assertEquals("/sdcard/a.zip", rules.zipPathOrDefault("/sdcard/a.zip"));
        assertEquals("entry.bin", rules.zipPathOrDefault("entry.bin"));
    }











    @Test
    public void keyConstants_matchSavedStateNames() {
        assertEquals("pane1_path", StartupRestoreRules.KEY_PANE1_PATH);
        assertEquals("pane2_path", StartupRestoreRules.KEY_PANE2_PATH);
        assertEquals("pane1_in_zip", StartupRestoreRules.KEY_PANE1_IN_ZIP);
        assertEquals("pane1_zip_path", StartupRestoreRules.KEY_PANE1_ZIP_PATH);
        assertEquals("pane2_in_zip", StartupRestoreRules.KEY_PANE2_IN_ZIP);
        assertEquals("pane2_zip_path", StartupRestoreRules.KEY_PANE2_ZIP_PATH);
        assertEquals("last_pane", StartupRestoreRules.KEY_LAST_PANE);
    }
}
