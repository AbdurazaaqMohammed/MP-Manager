package io.github.abdurazaaqmohammed.domain.database.h2;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import io.github.abdu.domain.database.h2.H2SqlRules;

/** A2 cases 21 and 22: H2SqlRules.qualified and primaryKeyWhere. */
public class H2SqlRulesTest {

    /** Case 21. */
    @Test
    public void qualifiedQuotesBothParts() {
        assertEquals("\"PUBLIC\".\"people\"", H2SqlRules.qualified("PUBLIC", "people"));
    }

    /** Case 22. */
    @Test
    public void primaryKeyWhereBuildsAndChain() {
        List<String> keys = Arrays.asList("id", "rev");
        assertEquals("\"id\" = ? AND \"rev\" = ?", H2SqlRules.primaryKeyWhere(keys));
    }

    /** Case 22 shape: single key column. */
    @Test
    public void primaryKeyWhereSingleKey() {
        assertEquals("\"id\" = ?", H2SqlRules.primaryKeyWhere(Collections.singletonList("id")));
    }
}