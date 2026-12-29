package io.github.abdurazaaqmohammed.domain.main;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Scenario coverage for {@link FolderListFilterRules} listing behaviour. */
public class FolderListFilterRulesBehaviorTest {

    private static final FolderListFilterRules RULES =
            FolderListFilterRules.defaultInstance;

    // ── hidden file behaviour ──

    /**
     * A dot-named folder survives the system-hidden gate only when the
     * toggle is on. A plain name always survives that gate.
     */
    @Test
    public void hiddenFolderSurvivesSystemGateOnlyWhenToggleIsOn() {
        assertFalse(RULES.isEntryVisible(false, ".settings", false, false));
        assertTrue(RULES.isEntryVisible(true, ".settings", false, false));

        assertTrue(RULES.isEntryVisible(false, "documents", false, false));
        assertTrue(RULES.isEntryVisible(true, "documents", false, false));
    }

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

    /**
     * An entry that is both system-hidden and manually hidden must pass
     * both gates. Turning on one toggle alone does not save the entry.
     */
    @Test
    public void doublyHiddenEntryNeedsBothTogglesToSurvive() {
        assertTrue(RULES.shouldDropFromListing(false, ".cache", false, true));
        assertFalse(RULES.isEntryVisible(false, ".cache", false, true));

        assertTrue(RULES.shouldDropFromListing(true, ".cache", false, true));
        assertTrue(RULES.shouldDropFromListing(false, ".cache", true, true));
        assertFalse(RULES.isEntryVisible(true, ".cache", false, true));
        assertFalse(RULES.isEntryVisible(false, ".cache", true, true));

        assertFalse(RULES.shouldDropFromListing(true, ".cache", true, true));
        assertTrue(RULES.isEntryVisible(true, ".cache", true, true));
    }

    // ── name filter combined with hidden gates ──

    /**
     * A full listing pipeline keeps only entries that pass the hidden
     * gates AND match the name filter. Non-matching names drop out even
     * when they are fully visible.
     */
    @Test
    public void listingKeepsVisibleEntriesThatMatchTheNameFilter() {
        assertTrue(RULES.isEntryVisible(false, "report.txt", false, false));
        assertTrue(RULES.matchesNameFilter("report.txt", "report"));

        assertFalse(RULES.matchesNameFilter("report.txt", "photo"));
        assertFalse(RULES.matchesNameFilter("photo.png", "report"));

        assertTrue(RULES.matchesNameFilter(".report.txt", "report"));
        assertFalse(RULES.isEntryVisible(false, ".report.txt", false, false));
        assertTrue(RULES.isEntryVisible(true, ".report.txt", false, false));
    }

    /**
     * The parent entry ".." always matches any filter, but it still obeys
     * the hidden gates. A null name never matches the filter.
     */
    @Test
    public void parentEntryMatchesFilterButStillObeysHiddenGate() {
        assertTrue(RULES.matchesNameFilter("..", "anything"));

        assertTrue(RULES.isEntryVisible(true, "..", false, false));
        assertFalse(RULES.isEntryVisible(false, "..", false, false));
        assertTrue(RULES.shouldDropFromListing(false, "..", false, false));
        assertFalse(RULES.shouldDropFromListing(true, "..", false, false));

        assertFalse(RULES.matchesNameFilter(null, "report"));
    }
}