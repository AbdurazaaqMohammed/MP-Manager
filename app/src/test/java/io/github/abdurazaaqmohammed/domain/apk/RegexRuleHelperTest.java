package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import io.github.abdu.domain.apk.RegexRuleHelper;

public class RegexRuleHelperTest {

    @Test
    public void non_rules_return_null() {
        assertNull(RegexRuleHelper.regexRuleBody(null));
        assertNull(RegexRuleHelper.regexRuleBody("assets/images/x.png"));
        assertNull(RegexRuleHelper.regexRuleBody("res/values/strings.xml"));
        assertNull(RegexRuleHelper.regexRuleBody("*.png"));
    }

    @Test
    public void re_prefix_and_regex_chars_return_body() {
        assertEquals("foo.*bar", RegexRuleHelper.regexRuleBody("re:foo.*bar"));
        assertEquals("img?.png", RegexRuleHelper.regexRuleBody("img?.png"));
        assertEquals("data/*", RegexRuleHelper.regexRuleBody("data/*"));
        assertEquals("[a-z]+.so", RegexRuleHelper.regexRuleBody("[a-z]+.so"));
    }
}