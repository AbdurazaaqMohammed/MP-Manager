package io.github.abdurazaaqmohammed.feature.reader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import io.github.abdu.feature.reader.ReadAloudRequests;

public class ReadAloudRequestsTest {

    @Test
    public void engineRequestWaitsForInitialization() {
        ReadAloudRequests requests = new ReadAloudRequests();
        List<String> ran = new ArrayList<>();
        requests.requestStart(() -> ran.add("speak"));
        assertTrue(requests.hasPendingStart());
        assertTrue(ran.isEmpty());

        requests.engineReady();
        assertEquals(List.of("speak"), ran);
        assertFalse(requests.hasPendingStart());
    }

    @Test
    public void latestEngineRequestWins() {
        ReadAloudRequests requests = new ReadAloudRequests();
        List<String> ran = new ArrayList<>();
        requests.requestStart(() -> ran.add("first"));
        requests.requestStart(() -> ran.add("second"));

        requests.engineReady();
        assertEquals(List.of("second"), ran);
    }

    @Test
    public void pdfTextRequestWaitsForText() {
        ReadAloudRequests requests = new ReadAloudRequests();
        List<String> ran = new ArrayList<>();
        requests.requestWhenTextReady(() -> ran.add("speak-page"));
        assertTrue(requests.hasPendingText());
        assertTrue(ran.isEmpty());

        requests.textReady();
        assertEquals(List.of("speak-page"), ran);
        assertFalse(requests.hasPendingText());
    }

    @Test
    public void readyWithoutRequestDoesNothing() {
        ReadAloudRequests requests = new ReadAloudRequests();
        requests.engineReady();
        requests.textReady();
        assertFalse(requests.hasPendingStart());
        assertFalse(requests.hasPendingText());
    }

    @Test
    public void cancelDropsBothRequests() {
        ReadAloudRequests requests = new ReadAloudRequests();
        List<String> ran = new ArrayList<>();
        requests.requestStart(() -> ran.add("engine"));
        requests.requestWhenTextReady(() -> ran.add("text"));

        requests.cancelAll();
        requests.engineReady();
        requests.textReady();
        assertTrue(ran.isEmpty());
    }
}
