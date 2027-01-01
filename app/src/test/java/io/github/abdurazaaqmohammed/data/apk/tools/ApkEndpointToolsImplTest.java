package io.github.abdurazaaqmohammed.data.apk.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.domain.apk.endpoints.ApkEndpointEntry;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.ApkEndpointReport;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.EndpointCategory;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.EndpointEvidence;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/** JVM coverage for endpoint report filtering and export through the adapter. */
public class ApkEndpointToolsImplTest {

    @Test
    public void filtersByQueryEvidenceAndCategory() {
        ApkEndpointToolsImpl tools = new ApkEndpointToolsImpl();
        ApkEndpointEntry url = new ApkEndpointEntry(
                "https://api.example.com/v1/users", EndpointCategory.URL,
                List.of(new EndpointEvidence("classes.dex", "fixture.Net", "fetch")));
        ApkEndpointEntry account = new ApkEndpointEntry(
                "/account/login.php", EndpointCategory.ENDPOINT,
                List.of(new EndpointEvidence("classes.dex", "fixture.Net", "login")));
        ApkEndpointEntry qbank = new ApkEndpointEntry(
                "/qbank/get_questions.php", EndpointCategory.ENDPOINT,
                List.of(new EndpointEvidence("classes2.dex", "fixture.Qbank", "list"),
                        new EndpointEvidence("resources.arsc", "", "")));
        ApkEndpointReport report = new ApkEndpointReport(
                List.of(url, account, qbank), 2, 30, 10, true);

        assertEquals(List.of(url, account, qbank), tools.filter(report, null, null));
        assertEquals(List.of(url, account, qbank), tools.filter(report, "  ", null));
        assertEquals(List.of(url), tools.filter(report, "API.EXAMPLE", null));
        assertEquals(List.of(qbank), tools.filter(report, "qbank", null));
        assertEquals(List.of(url, account), tools.filter(report, "fixture.net", null));
        assertEquals(List.of(url), tools.filter(report, "fetch", null));
        assertEquals(List.of(qbank), tools.filter(report, "resources.arsc", null));
        assertEquals(List.of(url), tools.filter(report, "url", null));
        assertEquals(List.of(account, qbank), tools.filter(report, "endpoint", null));
        assertEquals(List.of(qbank), tools.filter(report, "qbank", EndpointCategory.ENDPOINT));
        assertEquals(List.of(), tools.filter(report, "qbank", EndpointCategory.URL));
        assertEquals(List.of(), tools.filter(report, "missing", null));
        assertEquals(List.of(), tools.filter(null, "api", null));
        assertEquals(List.of(), tools.filter(
                new ApkEndpointReport(List.of(), 0, 0, 0, false), "api", null));
        assertThrows(UnsupportedOperationException.class,
                () -> tools.filter(report, null, null).add(url));
    }

    @Test
    public void exportsReportTextAndRejectsInvalidInput() throws Exception {
        File dir = Files.createTempDirectory("endpoint-tools").toFile();
        ApkEndpointEntry entry = new ApkEndpointEntry(
                "/api/v1/items", EndpointCategory.ENDPOINT,
                List.of(new EndpointEvidence("classes.dex", "fixture.Net", "fetch")));
        ApkEndpointReport report = new ApkEndpointReport(
                List.of(entry), 1, 5, 0, false, 2, 12);
        ApkEndpointToolsImpl tools = new ApkEndpointToolsImpl();
        File out = new File(dir, "endpoints.txt");
        tools.exportToFile(report, out);
        assertEquals(report.toText(),
                Files.readString(out.toPath(), StandardCharsets.UTF_8));
        assertTrue(report.toText().contains("[Endpoint] /api/v1/items"));
        assertTrue(report.toText().contains("# Dart files: 2 | Dart strings: 12\n"));
        assertThrows(IOException.class, () -> tools.extract(null));
    }
}
