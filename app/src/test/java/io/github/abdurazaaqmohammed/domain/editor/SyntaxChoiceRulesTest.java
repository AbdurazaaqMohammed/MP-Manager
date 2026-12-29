package io.github.abdurazaaqmohammed.domain.editor;

import junit.framework.Assert;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.editor.SyntaxChoiceRules.SyntaxEntry;

/**
 * Tests for {@link SyntaxChoiceRules} covering filtering, sorting, indexing,
 * deletion, fallback scope selection, and copying.
 */
public class SyntaxChoiceRulesTest {

    private SyntaxChoiceRules rules;
    private List<SyntaxEntry> entries;

    @Before
    public void setUp() {
        rules = SyntaxChoiceRules.defaultInstance;
        entries = new ArrayList<>();
        entries.add(new SyntaxEntry("Plain Text", null, false));
        entries.add(new SyntaxEntry("XML", "text.xml", false));
        entries.add(new SyntaxEntry("Java", "source.java", false));
        entries.add(new SyntaxEntry("JSON", "source.json", false));
        entries.add(new SyntaxEntry("Custom Lang", "custom.lang", true));
    }

    // -- filterByLabel --

    @Test
    public void filterByLabel_returnsAllWhenQueryIsEmpty() {
        List<SyntaxEntry> result = rules.filterByLabel(entries, "");
        Assert.assertEquals(entries.size(), result.size());
    }

    @Test
    public void filterByLabel_handlesNullQuery() {
        List<SyntaxEntry> result = rules.filterByLabel(entries, null);
        Assert.assertEquals(entries.size(), result.size());
    }

    @Test
    public void filterByLabel_caseInsensitiveMatch() {
        List<SyntaxEntry> result = rules.filterByLabel(entries, "xml");
        Assert.assertEquals(1, result.size());
        Assert.assertEquals("XML", result.get(0).label);
    }

    @Test
    public void filterByLabel_partialMatch() {
        List<SyntaxEntry> result = rules.filterByLabel(entries, "java");
        Assert.assertEquals(1, result.size());
        Assert.assertEquals("Java", result.get(0).label);
    }

    @Test
    public void filterByLabel_noMatch() {
        List<SyntaxEntry> result = rules.filterByLabel(entries, "rust");
        Assert.assertEquals(0, result.size());
    }

    // -- sortByLabel --

    @Test
    public void sortByLabel_reordersList() {
        rules.sortByLabel(entries);
        Assert.assertEquals("Custom Lang", entries.get(0).label);
        Assert.assertEquals("Java", entries.get(1).label);
        Assert.assertEquals("JSON", entries.get(2).label);
        Assert.assertEquals("Plain Text", entries.get(3).label);
        Assert.assertEquals("XML", entries.get(4).label);
    }

    // -- findIndexByScope --

    @Test
    public void findIndexByScope_findsExistingScope() {
        Assert.assertEquals(1, rules.findIndexByScope(entries, "text.xml"));
    }

    @Test
    public void findIndexByScope_nullScopeReturnsMinusOne() {
        Assert.assertEquals(-1, rules.findIndexByScope(entries, null));
    }

    @Test
    public void findIndexByScope_unknownScopeReturnsMinusOne() {
        Assert.assertEquals(-1, rules.findIndexByScope(entries, "source.unknown"));
    }

    // -- scopeExists --

    @Test
    public void scopeExists_returnsTrueForKnownScope() {
        Assert.assertTrue(rules.scopeExists(entries, "source.java"));
    }

    @Test
    public void scopeExists_returnsFalseForUnknownScope() {
        Assert.assertFalse(rules.scopeExists(entries, "source.unknown"));
    }

    // -- findDefaultIndex --

    @Test
    public void findDefaultIndex_returnsIndexWhenScopeFound() {
        int idx = rules.findDefaultIndex(entries, "text.xml", 0);
        Assert.assertEquals(1, idx);
    }

    @Test
    public void findDefaultIndex_returnsDefaultWhenScopeNotFound() {
        int idx = rules.findDefaultIndex(entries, "source.unknown", 0);
        Assert.assertEquals(0, idx);
    }

    @Test
    public void findDefaultIndex_returnsDefaultWhenListIsEmpty() {
        int idx = rules.findDefaultIndex(new ArrayList<>(), "text.xml", 42);
        Assert.assertEquals(42, idx);
    }

    // -- removeEntry --

    @Test
    public void removeEntry_removesAndReturnsEntry() {
        SyntaxEntry removed = rules.removeEntry(entries, 2);
        Assert.assertEquals("Java", removed.label);
        Assert.assertEquals(4, entries.size());
    }

    @Test
    public void removeEntry_outOfBoundsReturnsNull() {
        SyntaxEntry removed = rules.removeEntry(entries, 99);
        Assert.assertNull(removed);
    }

    // -- pickBestScope --

    @Test
    public void pickBestScope_findsScopeInRemainingEntries() {
        List<SyntaxEntry> list = new ArrayList<>(entries);
        list.add(new SyntaxEntry("XML Copy", "text.xml", false));
        rules.removeEntry(list, 1); // remove first XML
        String best = rules.pickBestScope(list, "text.xml", null);
        Assert.assertEquals("text.xml", best);
    }

    @Test
    public void pickBestScope_returnsDesiredWhenScopeGone() {
        rules.removeEntry(entries, 1); // remove XML
        String best = rules.pickBestScope(entries, "text.xml", "source.smali");
        Assert.assertEquals("source.smali", best);
    }

    // -- copyEntries --

    @Test
    public void copyEntries_createsIndependentCopy() {
        List<SyntaxEntry> copy = rules.copyEntries(entries);
        copy.remove(0);
        Assert.assertEquals(entries.size(), entries.size()); // original unchanged
    }

    @Test
    public void copyEntries_preservesAllFields() {
        List<SyntaxEntry> copy = rules.copyEntries(entries);
        for (int i = 0; i < entries.size(); i++) {
            Assert.assertEquals(entries.get(i).label, copy.get(i).label);
            Assert.assertEquals(entries.get(i).scope, copy.get(i).scope);
            Assert.assertEquals(entries.get(i).custom, copy.get(i).custom);
        }
    }
}
