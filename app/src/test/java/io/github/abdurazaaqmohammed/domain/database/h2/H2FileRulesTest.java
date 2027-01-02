package io.github.abdurazaaqmohammed.domain.database.h2;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.File;
import io.github.abdu.domain.database.h2.H2FileRules;

/** A2 case 16: H2FileRules.baseName (fixture shape H2EditorTest.java:99). */
public class H2FileRulesTest {

    @Test
    public void baseNameStripsH2Suffixes() {
        assertEquals("/x/people", H2FileRules.baseName(new File("/x/people.mv.db")));
        assertEquals("/x/a", H2FileRules.baseName(new File("/x/a.h2.db")));
        assertEquals("/x/b", H2FileRules.baseName(new File("/x/b.db")));
        assertEquals("/x/c.sqlite", H2FileRules.baseName(new File("/x/c.sqlite")));
    }
}