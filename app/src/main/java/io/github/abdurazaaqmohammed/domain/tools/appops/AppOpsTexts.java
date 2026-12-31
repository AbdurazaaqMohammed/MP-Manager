package io.github.abdurazaaqmohammed.domain.tools.appops;

/**
 * Status line text for the app-ops privilege report. The composition root
 * resolves the values from the app string resources; the feature layer never
 * reads resources.
 */
public record AppOpsTexts(String statusRootDisabled, String statusRootReady,
                          String statusRootUnavailable, String statusShizukuDisabled,
                          String statusShizukuNotReady, String statusShizukuReady,
                          String statusDhizukuNotInstalled, String statusDhizukuDisabled,
                          String statusDhizukuNotGranted, String statusDhizukuOwnerOnly) {
}
