/*
 * Privilege layer — service provider interface.
 *
 * A privilege backend is ONE class: it declares an id / label / priority,
 * reports availability and authorization, and implements the capability
 * interfaces (à la carte) for what it actually supports. The registry
 * skips a backend that lacks the requested capability and falls through
 * to the next one. Adding a backend = 1 new file + 1 line in
 * privilege/internal/Registry.
 */
package io.github.abdurazaaqmohammed.privilege.spi;

import android.content.Context;

public interface PrivilegeBackend {

    /** Stable id, e.g. {@code "dhizuku"}, {@code "shizuku"}, {@code "root"}. */
    String id();

    /** Human-readable label for settings UI. */
    String label();

    /**
     * Higher wins when several authorized backends support the requested
     * capability (per-capability routing: SHIZUKU and DHIZUKU coexist as
     * parallel domains, ROOT is the last-resort fallback). Backends that
     * do not implement the capability are never asked.
     */
    int priorityFor(Class<? extends Capability> capability);

    /** Installed / present on this device (no user action implied). */
    boolean isAvailable(Context context);

    /** User has granted this backend (or it needs no grant). */
    boolean isAuthorized(Context context);

    /**
     * Non-blocking tri-state peek of {@link #isAvailable}: {@code TRUE} /
     * {@code FALSE} from the last definitive probe, {@code null} when no
     * definitive result is cached yet (unknown). Implementations must not
     * exec processes or initialize binders here — only read cached state.
     * The default ({@code null}) makes peek-based resolution skip this
     * backend until a blocking probe or warm-up produces a result.
     */
    default Boolean peekAvailable(Context context) {
        return null;
    }

    /**
     * Non-blocking tri-state peek of {@link #isAuthorized}, same contract
     * as {@link #peekAvailable}: cached definitive state only, {@code null}
     * when unknown.
     */
    default Boolean peekAuthorized(Context context) {
        return null;
    }
}
