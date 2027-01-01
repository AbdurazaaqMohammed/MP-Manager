package io.github.abdurazaaqmohammed.domain.network.lan;

/**
 * Display text for the LAN transfer validation. The composition root
 * resolves the values from the app string resources; the data impl never
 * reads resources.
 */
public record LanTransferTexts(String badHost, String badPort, String badPin) {
}