package io.github.abdurazaaqmohammed.domain.database.h2;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import io.github.abdu.domain.database.h2.H2Filter;
import io.github.abdu.domain.database.h2.H2FilterRules;

/** A2 cases 17-20: H2FilterRules.buildFilter. */
public class H2FilterRulesTest {

    /** Case 17: all-non-binary columns, OR chain, one arg per column. */
    @Test
    public void buildFilterMatchesAllNonBinaryColumns() {
        H2Filter f = H2FilterRules.buildFilter(
                Arrays.asList("name", "tag"),
                Arrays.asList("VARCHAR", "INTEGER"),
                "linus");
        assertEquals("CAST(\"name\" AS VARCHAR) LIKE ? ESCAPE '\\' OR "
                + "CAST(\"tag\" AS VARCHAR) LIKE ? ESCAPE '\\'", f.sql);
        assertArrayEquals(new String[] {"%linus%", "%linus%"}, f.args);
    }

    /** Case 18: empty filter yields empty clause. */
    @Test
    public void buildFilterEmptyFilter() {
        H2Filter f = H2FilterRules.buildFilter(
                Arrays.asList("name", "tag"),
                Arrays.asList("VARCHAR", "INTEGER"),
                "");
        assertEquals("", f.sql);
        assertEquals(0, f.args.length);
    }

    /** Case 19: binary-only columns yield the never-match clause. */
    @Test
    public void buildFilterBinaryOnlyColumns() {
        H2Filter f = H2FilterRules.buildFilter(
                Collections.singletonList("data"),
                Collections.singletonList("BLOB"),
                "linus");
        assertEquals("1=0", f.sql);
        assertEquals(0, f.args.length);
    }

    /** Case 20: LIKE metacharacters escaped. */
    @Test
    public void buildFilterEscapesLikeMetachars() {
        H2Filter f = H2FilterRules.buildFilter(
                Collections.singletonList("name"),
                Collections.singletonList("VARCHAR"),
                "a%b\\c");
        assertEquals("CAST(\"name\" AS VARCHAR) LIKE ? ESCAPE '\\'", f.sql);
        assertEquals(1, f.args.length);
        assertEquals("%a\\%b\\\\c%", f.args[0]);
    }
}