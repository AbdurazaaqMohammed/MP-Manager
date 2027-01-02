package io.github.abdurazaaqmohammed.domain.privacy;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.privacy.DomainSinkholer;

/** TESTGAP-DomainSinkholer card: endpoint predicates + replacementFor. */
public class DomainSinkholerTest {

    @Test
    public void telemetry_endpoint_predicates() {
        assertEquals(false, DomainSinkholer.isTelemetryEndpoint(null));
        assertEquals(false, DomainSinkholer.isTelemetryEndpoint("com.example.app.Main"));
        assertEquals(true, DomainSinkholer.isTelemetryEndpoint("https://crashlytics.example.com/x"));
        assertEquals(false, DomainSinkholer.isTelemetryEndpoint("https://example.org/home"));
    }

    @Test
    public void ai_endpoint_and_replacement() {
        assertEquals(true, DomainSinkholer.isAiEndpoint("api.openai.com"));
        assertEquals(true, DomainSinkholer.isAiEndpoint("https://api.openai.com/v1/chat"));
        assertEquals(true, DomainSinkholer.isAiOrTelemetryEndpoint("https://api.openai.com/v1/chat"));
        assertEquals(false, DomainSinkholer.isAiOrTelemetryEndpoint("https://example.org/home"));
        assertEquals("127.0.0.1", DomainSinkholer.replacementFor("api.openai.com"));
        assertEquals(DomainSinkholer.SINKHOLE_DESTINATION,
                DomainSinkholer.replacementFor("https://api.openai.com/v1"));
        assertEquals("127.0.0.1", DomainSinkholer.replacementFor(null));
    }
}