package io.github.abdurazaaqmohammed.domain.apk.endpoints;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

/** JVM coverage for endpoint normalization, rejection and category parsing. */
public class EndpointClassifierTest {

    @Test
    public void normalizesHttpsUrls() {
        assertEquals("https://api.example.com/v1/items",
                classified("HTTPS://API.Example.COM:443/v1/items/?page=2#frag"));
        assertEquals("http://example.com/login",
                classified("http://Example.COM:80/login?next=%2Fhome#form"));
        assertEquals("https://example.com:8443/api",
                classified("https://example.com:8443/api/"));
        assertEquals("http://example.com:443/api",
                classified("http://example.com:443/api"));
        assertEquals("https://example.com:80/api",
                classified("https://example.com:80/api"));
        assertEquals("https://example.com/api",
                classified("https://example.com./api"));
        assertEquals("https://example.com", classified("https://example.com/"));
        assertEquals("https://example.com", classified("https://example.com"));
        assertEquals("https://example.com", classified("https://example.com?x=1"));
        assertEquals("https://example.com/a%20b",
                classified("https://example.com/a%20b"));
    }

    @Test
    public void normalizesRelativeApiPaths() {
        assertEquals("/api/v1/items",
                classified("/api/v1/items/?page=2#top"));
        assertEquals("/account/login.php",
                classified("/account/login.php?next=/home"));
        assertEquals("/qbank/get_questions.php",
                classified("/qbank/get_questions.php"));
        assertEquals("/login", classified("/login"));
        assertEquals("/api", classified("/api/"));
        assertEquals("/login.php", classified("/login.php"));
        assertEquals("/api.php", classified("/api.php"));
        assertEquals("/v2/users", classified("/v2/users"));
        assertEquals("/api/v1/items", classified("/api/v1/items#section"));
        assertEquals("v1/questions/blocks", classified("v1/questions/blocks/"));
        assertEquals("v1/auth/login",
                classified("v1/auth/login/?next=/home#form"));
        assertEquals("V2/users/me", classified("V2/users/me"));
    }

    @Test
    public void classifiesUrlAndEndpointCategories() {
        EndpointClassifier.Result url = EndpointClassifier.classify(
                "https://api.example.com/v1/items");
        assertNotNull(url);
        assertEquals(EndpointCategory.URL, url.category());

        EndpointClassifier.Result endpoint = EndpointClassifier.classify(
                "/qbank/get_questions.php");
        assertNotNull(endpoint);
        assertEquals(EndpointCategory.ENDPOINT, endpoint.category());
    }

    @Test
    public void rejectsNonEndpointStrings() {
        assertNull(EndpointClassifier.classify(null));
        assertNull(EndpointClassifier.classify(""));
        assertNull(EndpointClassifier.classify("   "));
        assertNull(EndpointClassifier.classify("plain-text"));
        assertNull(EndpointClassifier.classify("api/v1/users"));
        assertNull(EndpointClassifier.classify("v1"));
        assertNull(EndpointClassifier.classify("v1/"));
        assertNull(EndpointClassifier.classify("version1/users"));
        assertNull(EndpointClassifier.classify("//cdn.example.com/app.js"));
        assertNull(EndpointClassifier.classify("ftp://example.com/file"));
        assertNull(EndpointClassifier.classify("ws://example.com/socket"));
        assertNull(EndpointClassifier.classify("content://provider/items"));
        assertNull(EndpointClassifier.classify("https:///api"));
        assertNull(EndpointClassifier.classify("http://"));
        assertNull(EndpointClassifier.classify("/"));
        assertNull(EndpointClassifier.classify("/logo"));
        assertNull(EndpointClassifier.classify("/" + "a".repeat(2048)));
    }

    @Test
    public void rejectsSpecHosts() {
        assertNull(EndpointClassifier.classify(
                "http://schemas.android.com/apk/res/android"));
        assertNull(EndpointClassifier.classify(
                "https://www.w3.org/2001/XMLSchema"));
        assertNull(EndpointClassifier.classify(
                "https://schemas.xmlsoap.org/soap/envelope/"));
        assertNull(EndpointClassifier.classify(
                "https://example.w3.org/TR/xhtml1"));
        assertNotNull(EndpointClassifier.classify(
                "https://developer.android.com/reference"));
    }

    @Test
    public void rejectsResourcePrefixesAndStaticAssets() {
        assertNull(EndpointClassifier.classify("/res/drawable/icon"));
        assertNull(EndpointClassifier.classify("/res/raw/config"));
        assertNull(EndpointClassifier.classify("/assets/config.json"));
        assertNull(EndpointClassifier.classify("/META-INF/services/x"));
        assertNull(EndpointClassifier.classify("/lib/arm64-v8a/libfoo.so"));
        assertNull(EndpointClassifier.classify("/storage/emulated/0/file"));
        assertNull(EndpointClassifier.classify("/data/user/0/app/file"));
        assertNull(EndpointClassifier.classify("/proc/self/maps"));
        assertNull(EndpointClassifier.classify("/android_asset/index.html"));

        assertNull(EndpointClassifier.classify(
                "https://example.com/assets/app.js"));
        assertNull(EndpointClassifier.classify(
                "https://example.com/img/logo.PNG"));
        assertNull(EndpointClassifier.classify(
                "https://example.com/font/text.woff2"));
        assertNull(EndpointClassifier.classify(
                "https://example.com/static/app.css"));
        assertNull(EndpointClassifier.classify("/static/logo.png"));
        assertNull(EndpointClassifier.classify("/static/bundle.js"));
        assertNull(EndpointClassifier.classify("v1/assets/logo.png"));
    }

    @Test
    public void rejectsFormatPlaceholdersAndUnsafeCharacters() {
        assertNull(EndpointClassifier.classify("https://example.com/users/%s"));
        assertNull(EndpointClassifier.classify("https://example.com/users/%1$d"));
        assertNull(EndpointClassifier.classify("/api/users/%s"));
        assertNull(EndpointClassifier.classify("/api/users/%1$d"));
        assertNull(EndpointClassifier.classify("v1/users/%s"));
        assertNull(EndpointClassifier.classify("https://example.com/a b"));
        assertNull(EndpointClassifier.classify("https://example.com/a'b"));
        assertNull(EndpointClassifier.classify("https://example.com/a\"b"));
        assertNull(EndpointClassifier.classify("https://example.com/a\\b"));
        assertNull(EndpointClassifier.classify("https://example.com/<x>"));
        assertNull(EndpointClassifier.classify("https://example.com/a`b"));
        assertNull(EndpointClassifier.classify("https://example.com/a\nb"));
    }

    @Test
    public void rejectsDotSegmentsUserInfoAndMalformedPaths() {
        assertNull(EndpointClassifier.classify(
                "https://example.com/api/../admin"));
        assertNull(EndpointClassifier.classify(
                "https://example.com/api/./items"));
        assertNull(EndpointClassifier.classify("/api/../admin"));
        assertNull(EndpointClassifier.classify("/api/./items"));
        assertNull(EndpointClassifier.classify("v1/../admin"));
        assertNull(EndpointClassifier.classify("v1/./items"));
        assertNull(EndpointClassifier.classify(
                "https://user:pass@example.com/api"));
        assertNull(EndpointClassifier.classify(
                "https://example.com/api//items"));
        assertNull(EndpointClassifier.classify("/api//items"));
        assertNull(EndpointClassifier.classify("/api/v1:batch"));
        assertNull(EndpointClassifier.classify("https://[bad/api"));
    }

    @Test
    public void categoryApiNamesAreStable() {
        assertEquals("url", EndpointCategory.URL.apiName());
        assertEquals("endpoint", EndpointCategory.ENDPOINT.apiName());
        assertEquals(EndpointCategory.URL, EndpointCategory.fromApiName("url"));
        assertEquals(EndpointCategory.URL, EndpointCategory.fromApiName(" URLS "));
        assertEquals(EndpointCategory.ENDPOINT,
                EndpointCategory.fromApiName("endpoints"));
        assertNull(EndpointCategory.fromApiName(null));
        assertNull(EndpointCategory.fromApiName(""));
        assertNull(EndpointCategory.fromApiName("all"));
        assertThrows(IllegalArgumentException.class,
                () -> EndpointCategory.fromApiName("socket"));
    }

    private static String classified(String raw) {
        EndpointClassifier.Result result = EndpointClassifier.classify(raw);
        assertNotNull("Expected endpoint for " + raw, result);
        return result.endpoint();
    }
}
