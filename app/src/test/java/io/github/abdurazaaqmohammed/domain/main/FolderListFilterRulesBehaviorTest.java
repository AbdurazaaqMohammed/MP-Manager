package io.github.abdurazaaqmohammed.domain.main;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.main.FolderListFilterRules;

/** Scenario coverage for {@link FolderListFilterRules} listing behaviour. */
public class FolderListFilterRulesBehaviorTest {

    private static final FolderListFilterRules RULES =
            FolderListFilterRules.defaultInstance;

    // ── hidden file behaviour ──


    // ── manual hidden behaviour ──

    /**
     * A path the user marked as manually hidden leaves the listing when
     * the manual toggle is off, and stays when the toggle is on.
     */
    @Test
    public void manuallyHiddenPathLeavesListingOnlyWhenToggleIsOff() {
        assertTrue(RULES.shouldDropFromListing(true, "backup.zip", false, true));
        assertFalse(RULES.shouldDropFromListing(true, "backup.zip", true, true));

        assertFalse(RULES.shouldDropFromListing(true, "notes.txt", false, false));
        assertFalse(RULES.shouldDropFromListing(true, "notes.txt", true, false));
    }

    // ── combined hidden gates ──


    // ── name filter combined with hidden gates ──


}