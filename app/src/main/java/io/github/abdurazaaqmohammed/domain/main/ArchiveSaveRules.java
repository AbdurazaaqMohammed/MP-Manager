package io.github.abdurazaaqmohammed.domain.main;

/**
 * Pure decision rules for the deferred archive save prompt.
 *
 * <p>Source: MainActivity, lines 3321, 3962, and 6509.</p>
 *
 * <p>Line 3321 and line 3962 both use the condition
 * {@code !deferredArchiveSave && !hasAnyDirtySession}.
 * Line 6509 uses the opposite condition
 * {@code deferredArchiveSave || hasAnyDirtySession}.</p>
 *
 * <p>Callers pass every value in as a parameter. The class imports nothing,
 * so it stays platform independent.</p>
 *
 * <p>Decision truth table:</p>
 *
 * <pre>
 *  deferredEnabled  hasDirtySessions  shouldSkipPrompt  needsAttention
 *  ---------------  ----------------  ---------------  --------------
 *  false            false             true             false
 *  true             false             false            true
 *  false            true              false            true
 *  true             true              false            true
 * </pre>
 */
public final class ArchiveSaveRules {
    /** Shared instance for callers that route through an interface-like handle. */
    public static final ArchiveSaveRules defaultInstance = new ArchiveSaveRules();


    private ArchiveSaveRules() {
        // no instances
    }

    /**
     * Return true when the archive save flow can skip the prompt or backup.
     *
     * <p>Source: MainActivity line 3321 (container stays hidden) and line 3962
     * (persistDirtyPaneState returns early). Both sites require deferred save
     * to be off and no dirty session to exist.</p>
     *
     * @param deferredEnabled true when deferred archive save is enabled
     * @param hasDirtySessions true when any staging session has pending changes
     * @return true when the caller should proceed immediately
     */
    public static  boolean shouldSkipPrompt(boolean deferredEnabled, boolean hasDirtySessions) {
        return !deferredEnabled && !hasDirtySessions;
    }

    /**
     * Return true when the archive save flow needs attention.
     *
     * <p>Source: MainActivity line 6509 (cache cleanup keeps the staging
     * directory). The site requires deferred save or a dirty session.</p>
     *
     * @param deferredEnabled true when deferred archive save is enabled
     * @param hasDirtySessions true when any staging session has pending changes
     * @return true when the caller must keep or protect the staging state
     */
    public static  boolean needsAttention(boolean deferredEnabled, boolean hasDirtySessions) {
        return deferredEnabled || hasDirtySessions;
    }
}
