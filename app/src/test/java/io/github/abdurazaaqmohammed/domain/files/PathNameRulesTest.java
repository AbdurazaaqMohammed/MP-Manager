package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import io.github.abdu.domain.files.PathNameRules;

public class PathNameRulesTest {

    @Test
    public void baseName() {
        PathNameRules rules = PathNameRules.defaultInstance;

        assertEquals("b.txt", rules.baseName("/a/b.txt"));
        assertEquals("cmd", rules.baseName("cmd"));
        assertEquals("", rules.baseName("/dir/"));
        assertEquals("", rules.baseName(null));
    }

    @Test
    public void absoluteOperand() {
        PathNameRules rules = PathNameRules.defaultInstance;

        assertEquals("/tmp/x", rules.absoluteOperand("tmp/x"));
        assertEquals("/tmp/x", rules.absoluteOperand("/tmp/x"));
        assertEquals("/", rules.absoluteOperand(""));
        assertEquals("/./a", rules.absoluteOperand("./a"));
    }
}
