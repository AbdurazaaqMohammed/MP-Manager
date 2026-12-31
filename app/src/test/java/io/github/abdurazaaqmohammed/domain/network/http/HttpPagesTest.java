package io.github.abdurazaaqmohammed.domain.network.http;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HttpPagesTest {

    @Test public void loginFormMarkup() {
        String html = HttpPages.loginPage();
        assertTrue(html.contains("action=\"/\""));
        assertTrue(html.contains("name=\"pin\""));
    }
}