package io.github.abdurazaaqmohammed.domain.network.common;

/** Connection-profile rules that need the protocol registry. */
public interface NetworkProfileLogicPort {

    /**
     * Validates the profile and fills a missing name from the address.
     * Throws IllegalArgumentException with the user-facing message.
     */
    void validate(NetworkConnectionProfile profile);

    /** Returns the canonical address and validates the profile first. */
    String canonicalAddress(NetworkConnectionProfile profile);

    /** Returns true when both profiles target the same server and account. */
    boolean sameEndpoint(NetworkConnectionProfile first, NetworkConnectionProfile second);

    /** Returns the normalized pinned fingerprint for a raw value. */
    String fingerprintOf(String rawFingerprint);

    /** Returns the normalized pinned fingerprint of the profile. */
    String pinnedFingerprint(NetworkConnectionProfile profile);

    /** Returns the stable sidebar pin identifier of the profile. */
    String pinId(NetworkConnectionProfile profile);
}
