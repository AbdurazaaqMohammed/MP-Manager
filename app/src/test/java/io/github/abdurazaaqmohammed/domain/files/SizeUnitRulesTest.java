package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.files.SizeUnit;
import io.github.abdu.domain.files.SizeUnitRules;

public class SizeUnitRulesTest {

    private final SizeUnitRules rules = SizeUnitRules.defaultInstance;

    @Test
    public void bestSizeUnit_nonExactAndNonPositiveValues() {
        assertEquals(SizeUnit.KB, rules.bestSizeUnit(0L));
        assertEquals(SizeUnit.KB, rules.bestSizeUnit(-1024L));
        assertEquals(SizeUnit.B, rules.bestSizeUnit(100L));
    }

    @Test
    public void bestSizeUnit_exactBoundaries() {
        assertEquals(SizeUnit.KB, rules.bestSizeUnit(1024L));
        assertEquals(SizeUnit.MB, rules.bestSizeUnit(1024L * 1024L));
        assertEquals(SizeUnit.GB, rules.bestSizeUnit(1024L * 1024L * 1024L));
    }

    @Test
    public void indexOf_explicitOrdersNotOrdinal() {
        SizeUnit[] searchOrder = {SizeUnit.B, SizeUnit.KB, SizeUnit.MB, SizeUnit.GB};
        SizeUnit[] customOrder = {SizeUnit.MB, SizeUnit.GB, SizeUnit.KB};
        assertEquals(0, SizeUnit.indexOf(searchOrder, SizeUnit.B));
        assertEquals(2, SizeUnit.indexOf(searchOrder, SizeUnit.MB));
        assertEquals(0, SizeUnit.indexOf(customOrder, SizeUnit.MB));
        assertEquals(1, SizeUnit.indexOf(customOrder, SizeUnit.GB));
        assertEquals(2, SizeUnit.indexOf(customOrder, SizeUnit.KB));
        assertEquals(0, SizeUnit.indexOf(customOrder, null));
    }

    @Test
    public void parseUnitSize_validAndInvalidInput() {
        assertEquals(1536L, rules.parseUnitSize("1.5", 1024L));
        assertEquals(2000L, rules.parseUnitSize("2", 1000L));
        assertEquals(-1L, rules.parseUnitSize("-1", 1000L));
        assertEquals(-1L, rules.parseUnitSize("abc", 1000L));
        assertEquals(-1L, rules.parseUnitSize("NaN", 1000L));
    }
}
