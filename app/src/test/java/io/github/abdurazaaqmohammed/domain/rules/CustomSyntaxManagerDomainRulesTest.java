package io.github.abdurazaaqmohammed.domain.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CustomSyntaxManagerDomainRulesTest {
    private final CustomSyntaxManagerDomainRules r = CustomSyntaxManagerDomainRules.defaultInstance;

    @Test
    public void cases0() {
        assertEquals("entity.name..", r.mapMtsxColorToTextMateScope("", ""));
        assertEquals("entity.name..a", r.mapMtsxColorToTextMateScope("", "a"));
        assertEquals("entity.name..abc", r.mapMtsxColorToTextMateScope("", "abc"));
        assertEquals("entity.name..a,b", r.mapMtsxColorToTextMateScope("", "a,b"));
        assertEquals("entity.name../x/y/", r.mapMtsxColorToTextMateScope("", "/x/y/"));
        assertEquals("entity.name.. 42 ", r.mapMtsxColorToTextMateScope("", " 42 "));
        assertEquals("entity.name..0x1F", r.mapMtsxColorToTextMateScope("", "0x1F"));
        assertEquals("entity.name..true", r.mapMtsxColorToTextMateScope("", "true"));
        assertEquals("entity.name..zh-CN", r.mapMtsxColorToTextMateScope("", "zh-CN"));
        assertEquals("entity.name..  ", r.mapMtsxColorToTextMateScope("", "  "));
        assertEquals("entity.name.a.", r.mapMtsxColorToTextMateScope("a", ""));
        assertEquals("entity.name.a.a", r.mapMtsxColorToTextMateScope("a", "a"));
        assertEquals(-1, r.findClosingSlash("", 0));
        assertEquals(-1, r.findClosingSlash("", 1));
        assertEquals(-1, r.findClosingSlash("", 10));
        assertEquals(-1, r.findClosingSlash("", 255));
        assertEquals(-1, r.findClosingSlash("a", 0));
        assertEquals(-1, r.findClosingSlash("a", 1));
        assertEquals(-1, r.findClosingSlash("a", 10));
        assertEquals(-1, r.findClosingSlash("a", 255));
        assertEquals(-1, r.findClosingSlash("abc", 0));
        assertEquals(-1, r.findClosingSlash("abc", 1));
        assertEquals(-1, r.findClosingSlash("abc", 10));
        assertEquals(-1, r.findClosingSlash("abc", 255));
    }

    @Test
    public void cases1() {
        assertNull(r.inferLineCommentPrefix(""));
        assertNull(r.inferLineCommentPrefix("a"));
        assertNull(r.inferLineCommentPrefix("abc"));
        assertNull(r.inferLineCommentPrefix("a,b"));
        assertNull(r.inferLineCommentPrefix("/x/y/"));
        assertNull(r.inferLineCommentPrefix(" 42 "));
        assertNull(r.inferLineCommentPrefix("0x1F"));
        assertNull(r.inferLineCommentPrefix("true"));
        assertNull(r.inferLineCommentPrefix("zh-CN"));
        assertNull(r.inferLineCommentPrefix("  "));
        assertNull(r.normalizeMtsxHex(""));
        assertNull(r.normalizeMtsxHex("a"));
    }

    @Test
    public void cases2() {
        assertNull(r.normalizeMtsxHex("abc"));
        assertNull(r.normalizeMtsxHex("a,b"));
        assertNull(r.normalizeMtsxHex("/x/y/"));
        assertNull(r.normalizeMtsxHex(" 42 "));
        assertNull(r.normalizeMtsxHex("0x1F"));
        assertNull(r.normalizeMtsxHex("true"));
        assertNull(r.normalizeMtsxHex("zh-CN"));
        assertNull(r.normalizeMtsxHex("  "));
    }
}
