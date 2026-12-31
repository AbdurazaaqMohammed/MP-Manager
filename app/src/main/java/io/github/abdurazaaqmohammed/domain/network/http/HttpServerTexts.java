package io.github.abdurazaaqmohammed.domain.network.http;

/**
 * Display text for the HTTP file server port. The composition root resolves
 * the values from the app string resources; the data impl never reads them.
 */
public record HttpServerTexts(String portInvalid, String pinInvalid,
                              String rootWritableInvalid, String rootInvalid) {
}