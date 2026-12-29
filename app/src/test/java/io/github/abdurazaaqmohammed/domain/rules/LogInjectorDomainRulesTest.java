package io.github.abdurazaaqmohammed.domain.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LogInjectorDomainRulesTest {
    private final LogInjectorDomainRules r = LogInjectorDomainRules.defaultInstance;

    @Test
    public void cases0() {
        assertEquals("a", r.primitiveName('a'));
        assertEquals("0", r.primitiveName('0'));
        assertEquals(",", r.primitiveName(','));
        assertEquals("/", r.primitiveName('/'));
        assertEquals(1, r.typeWords(""));
        assertEquals(1, r.typeWords("a"));
        assertEquals(1, r.typeWords("abc"));
        assertEquals(1, r.typeWords("a,b"));
        assertEquals(1, r.typeWords("/x/y/"));
        assertEquals(1, r.typeWords(" 42 "));
        assertEquals(1, r.typeWords("0x1F"));
        assertEquals(1, r.typeWords("true"));
        assertEquals(1, r.typeWords("zh-CN"));
        assertEquals(1, r.typeWords("  "));
        assertEquals("", r.prettyOwner(""));
        assertEquals("a", r.prettyOwner("a"));
        assertEquals("abc", r.prettyOwner("abc"));
        assertEquals("a,b", r.prettyOwner("a,b"));
        assertEquals("/x/y/", r.prettyOwner("/x/y/"));
        assertEquals(" 42 ", r.prettyOwner(" 42 "));
        assertEquals("0x1F", r.prettyOwner("0x1F"));
        assertEquals("true", r.prettyOwner("true"));
        assertEquals("zh-CN", r.prettyOwner("zh-CN"));
        assertEquals("  ", r.prettyOwner("  "));
    }
}