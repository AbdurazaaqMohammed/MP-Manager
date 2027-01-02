package io.github.abdurazaaqmohammed.domain.settings;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.settings.AppearancePrefRules;

public class AppearancePrefRulesTest {

    @Test
    public void sizeProgressFromStoredValueMatchesController() {
        assertEquals(40, AppearancePrefRules.defaultInstance.sizeProgressFromStoredValue(100));
        assertEquals(0, AppearancePrefRules.defaultInstance.sizeProgressFromStoredValue(60));
        assertEquals(60, AppearancePrefRules.defaultInstance.sizeProgressFromStoredValue(120));
        assertEquals(20, AppearancePrefRules.defaultInstance.sizeProgressFromStoredValue(80));
    }

    @Test
    public void storedValueFromSizeProgressMatchesController() {
        assertEquals(100, AppearancePrefRules.defaultInstance.storedValueFromSizeProgress(40));
        assertEquals(60, AppearancePrefRules.defaultInstance.storedValueFromSizeProgress(0));
        assertEquals(120, AppearancePrefRules.defaultInstance.storedValueFromSizeProgress(60));
        assertEquals(80, AppearancePrefRules.defaultInstance.storedValueFromSizeProgress(20));
    }

    @Test
    public void sizeProgressRoundTripMatchesController() {
        assertEquals(100, AppearancePrefRules.defaultInstance.storedValueFromSizeProgress(
                AppearancePrefRules.defaultInstance.sizeProgressFromStoredValue(100)));
        assertEquals(60, AppearancePrefRules.defaultInstance.storedValueFromSizeProgress(
                AppearancePrefRules.defaultInstance.sizeProgressFromStoredValue(60)));
        assertEquals(120, AppearancePrefRules.defaultInstance.storedValueFromSizeProgress(
                AppearancePrefRules.defaultInstance.sizeProgressFromStoredValue(120)));
        assertEquals(80, AppearancePrefRules.defaultInstance.storedValueFromSizeProgress(
                AppearancePrefRules.defaultInstance.sizeProgressFromStoredValue(80)));
    }

    @Test
    public void isDefaultSizeProgressUsesProgressOf40() {
        assertTrue(AppearancePrefRules.defaultInstance.isDefaultSizeProgress(40));
        assertFalse(AppearancePrefRules.defaultInstance.isDefaultSizeProgress(39));
        assertFalse(AppearancePrefRules.defaultInstance.isDefaultSizeProgress(41));
        assertFalse(AppearancePrefRules.defaultInstance.isDefaultSizeProgress(0));
    }

    @Test
    public void linesProgressFromStoredValueMatchesController() {
        assertEquals(1, AppearancePrefRules.defaultInstance.linesProgressFromStoredValue(2));
        assertEquals(0, AppearancePrefRules.defaultInstance.linesProgressFromStoredValue(1));
        assertEquals(4, AppearancePrefRules.defaultInstance.linesProgressFromStoredValue(5));
        assertEquals(2, AppearancePrefRules.defaultInstance.linesProgressFromStoredValue(3));
    }

    @Test
    public void storedValueFromLinesProgressMatchesController() {
        assertEquals(2, AppearancePrefRules.defaultInstance.storedValueFromLinesProgress(1));
        assertEquals(1, AppearancePrefRules.defaultInstance.storedValueFromLinesProgress(0));
        assertEquals(5, AppearancePrefRules.defaultInstance.storedValueFromLinesProgress(4));
        assertEquals(3, AppearancePrefRules.defaultInstance.storedValueFromLinesProgress(2));
    }

    @Test
    public void linesProgressRoundTripMatchesController() {
        assertEquals(2, AppearancePrefRules.defaultInstance.storedValueFromLinesProgress(
                AppearancePrefRules.defaultInstance.linesProgressFromStoredValue(2)));
        assertEquals(1, AppearancePrefRules.defaultInstance.storedValueFromLinesProgress(
                AppearancePrefRules.defaultInstance.linesProgressFromStoredValue(1)));
        assertEquals(5, AppearancePrefRules.defaultInstance.storedValueFromLinesProgress(
                AppearancePrefRules.defaultInstance.linesProgressFromStoredValue(5)));
        assertEquals(3, AppearancePrefRules.defaultInstance.storedValueFromLinesProgress(
                AppearancePrefRules.defaultInstance.linesProgressFromStoredValue(3)));
    }

    @Test
    public void isDefaultLinesProgressUsesProgressOf1() {
        assertTrue(AppearancePrefRules.defaultInstance.isDefaultLinesProgress(1));
        assertFalse(AppearancePrefRules.defaultInstance.isDefaultLinesProgress(0));
        assertFalse(AppearancePrefRules.defaultInstance.isDefaultLinesProgress(2));
        assertFalse(AppearancePrefRules.defaultInstance.isDefaultLinesProgress(5));
    }

    @Test
    public void folderAnimValueToIndexMatchesControllerValues() {
        assertEquals(0, AppearancePrefRules.defaultInstance.folderAnimValueToIndex("off"));
        assertEquals(1, AppearancePrefRules.defaultInstance.folderAnimValueToIndex("slide"));
        assertEquals(2, AppearancePrefRules.defaultInstance.folderAnimValueToIndex("slide_up"));
        assertEquals(3, AppearancePrefRules.defaultInstance.folderAnimValueToIndex("fade"));
        assertEquals(4, AppearancePrefRules.defaultInstance.folderAnimValueToIndex("slide_fade"));
    }

    @Test
    public void folderAnimValueToIndexReturnsZeroForUnknownValue() {
        assertEquals(0, AppearancePrefRules.defaultInstance.folderAnimValueToIndex("unknown"));
        assertEquals(0, AppearancePrefRules.defaultInstance.folderAnimValueToIndex(""));
        assertEquals(0, AppearancePrefRules.defaultInstance.folderAnimValueToIndex("Off"));
        assertEquals(0, AppearancePrefRules.defaultInstance.folderAnimValueToIndex("slide_down"));
    }
}
