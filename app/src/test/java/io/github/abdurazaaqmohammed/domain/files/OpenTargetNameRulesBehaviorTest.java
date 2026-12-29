package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Behavior tests for the pure naming rules in OpenTargetNameRules.
 * These tests run on the JVM alone. They need no Android types.
 * They prove the open-target naming rules work without FileOpener.
 */
public class OpenTargetNameRulesBehaviorTest {

    /**
     * Payload dispatch accepts the exact payload name.
     * It also accepts any name that ends with a binary suffix.
     */
    @Test
    public void payloadDispatchAcceptsExactPayloadBinAndPayloadSuffixNames() {
        OpenTargetNameRules rules = OpenTargetNameRules.defaultInstance;
        assertTrue(rules.isPayloadName("payload.bin"));
        assertTrue(rules.isPayloadName("boot.bin"));
        assertTrue(rules.isPayloadName("update.payload"));
        assertFalse(rules.isPayloadName("notes.txt"));
    }

    /**
     * Database sidecar dispatch knows the SQLite companion files.
     * A plain database file is not a sidecar file.
     */
    @Test
    public void databaseSidecarDispatchAcceptsWalShmAndJournalSuffixNames() {
        OpenTargetNameRules rules = OpenTargetNameRules.defaultInstance;
        assertTrue(rules.isDatabaseSidecarName("main-wal"));
        assertTrue(rules.isDatabaseSidecarName("main-shm"));
        assertTrue(rules.isDatabaseSidecarName("main-journal"));
        assertFalse(rules.isDatabaseSidecarName("main.db"));
    }

    /**
     * Office preview dispatch knows spreadsheet and slide files.
     * It also knows the two zip-wrapped forms of those files.
     */
    @Test
    public void officePreviewDispatchAcceptsOfficeSheetAndSlideNames() {
        OpenTargetNameRules rules = OpenTargetNameRules.defaultInstance;
        assertTrue(rules.isOfficePreviewName("book.xlsx"));
        assertTrue(rules.isOfficePreviewName("deck.pptx"));
        assertTrue(rules.isOfficePreviewName("book.xlsx.zip"));
        assertTrue(rules.isOfficePreviewName("deck.pptx.zip"));
        assertFalse(rules.isOfficePreviewName("book.docx"));
    }

    /**
     * The class-file boundary treats a null name as not a class file.
     * It returns false instead of throwing on that input.
     */
    @Test
    public void classFileNameBoundaryTreatsNullAsNotAClassFile() {
        OpenTargetNameRules rules = OpenTargetNameRules.defaultInstance;
        assertFalse(rules.isClassFileName(null));
        assertFalse(rules.isClassFileName(""));
    }

    /**
     * The class-file boundary ignores letter case in the suffix.
     * It also rejects names that only carry the suffix mid-name.
     */
    @Test
    public void classFileNameBoundaryIgnoresCaseAndRejectsMidNameMatches() {
        OpenTargetNameRules rules = OpenTargetNameRules.defaultInstance;
        assertTrue(rules.isClassFileName("Main.class"));
        assertTrue(rules.isClassFileName("foo.CLASS"));
        assertFalse(rules.isClassFileName("foo.class.txt"));
        assertFalse(rules.isClassFileName("classes"));
    }
}