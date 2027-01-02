package io.github.abdurazaaqmohammed.domain.network.http;

import static org.junit.Assert.assertEquals;

import java.util.Map;

import org.junit.Test;
import io.github.abdu.domain.network.http.HttpQueryRules;

public class HttpQueryRulesTest {

    @Test public void decodeAndFirstWins() {
        assertEquals(Map.of("p", "/docs/a.txt", "pin", "1234"),
                HttpQueryRules.parseQuery("p=%2Fdocs%2Fa.txt&pin=1234"));
        assertEquals(Map.of("flag", ""), HttpQueryRules.parseQuery("flag"));
        assertEquals(Map.of("a", "1"), HttpQueryRules.parseQuery("a=1&a=2"));
    }

    @Test public void plusAndPercent() {
        assertEquals("a b c", HttpQueryRules.decodeQuery("a+b%20c"));
    }
}