package io.github.abdurazaaqmohammed.domain.apk.endpoints;

import java.util.List;

/** One normalized URL or endpoint together with all deduplicated evidence. */
public record ApkEndpointEntry(
        String endpoint,
        EndpointCategory category,
        List<EndpointEvidence> evidence) {

    public ApkEndpointEntry {
        endpoint = endpoint == null ? "" : endpoint;
        category = category == null ? EndpointCategory.ENDPOINT : category;
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
    }
}
