package io.github.abdurazaaqmohammed.re.api;

/**
 * Cross-domain contract for the reverse-engineering domain (`re/`).
 *
 * The only values declared here are ones code outside the domain reads or
 * writes directly: the shared activity-result request code and the ARSC
 * open-with mode keys. Everything else (intent extras internal to a screen,
 * engine settings) stays with its owning class inside the domain.
 */
public final class ReContract {

    private ReContract() {}

    /**
     * Request code used by every RE screen that hands an edited file back to
     * the host for the "update the archive?" flow. Mirrors the literal 757
     * previously spread across the host call sites.
     */
    public static final int REQUEST_CODE_MODIFIED_FILE = 757;

    /**
     * ARSC open-with mode keys. These must mirror {@code ArscEditorPlusActivity}
     * MODE_* constants: the receiving Activities compare the incoming
     * {@code arscMode} extra against their own constants. ArchRulesTest
     * verifies the literals stay in sync.
     */
    public static final String ARSC_MODE_PLUS = "plus";
    public static final String ARSC_MODE_EDITOR = "editor";
    public static final String ARSC_MODE_TRANSLATE = "translate";
    public static final String ARSC_MODE_QUERIER = "querier";
}
