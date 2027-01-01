package io.github.abdurazaaqmohammed.domain.main;

/**
 * Pure decision rules for the startup folder of one pane.
 *
 * <p>Source: MainActivity.resolveStartupFolder, lines 2205-2218.</p>
 *
 * <p>The original method reads the startup mode from UiPrefs, reads the saved
 * last path from AppSettingsPrefs, and checks the path on disk. This class keeps
 * only the branch decision. Callers pass every value in as a parameter. The
 * class imports only {@code java.*} types, so it stays platform independent.</p>
 *
 * <p>Decision truth table:</p>
 *
 * <pre>
 *  startupMode  savedLastPath   savedLastPathUsable  result
 *  -----------  --------------  ------------------  -------------
 *  "last"       non-empty       true                savedLastPath   (L2212 return f)
 *  "last"       non-empty       false               homePath        (L2217 return home)
 *  "last"       "" (empty)      any                 homePath        (L2210 guard fails)
 *  "last"       null            any                 homePath        (L2210 guard fails)
 *  not "last"   any             any                 homePath        (L2207 guard fails)
 *  null         any             any                 homePath        (L2207 guard fails)
 * </pre>
 */
public final class StartupFolderRules {
    /** Shared instance for callers that route through an interface-like handle. */
    public static final StartupFolderRules defaultInstance = new StartupFolderRules();


    private StartupFolderRules() {
        // no instances
    }

    // ── constant aliases (must match the original literal) ───────────────

    /** Must equal {@code "last"} (the startup-mode value checked at L2207). */
    public static final String MODE_LAST = "last";

    // ── pure decision ────────────────────────────────────────────────────

    /**
     * Returns the path string the pane should open at startup.
     *
     * <p>The logic mirrors {@code resolveStartupFolder}. When the mode is
     * {@code "last"} and a saved path exists and points to a usable directory,
     * the method returns the saved path. In every other case it returns the
     * home path.</p>
     *
     * @param startupMode        the pane startup mode; may be {@code null}
     * @param savedLastPath      the saved last path; may be {@code null} or empty
     * @param savedLastPathUsable {@code true} when the saved path is an existing
     *                            directory. Callers compute this as
     *                            {@code isDirectory() || PrivilegeManager.Files.exists(...)}
     * @param homePath           the fallback home path; may be {@code null}
     * @return {@code savedLastPath} when the "last" branch wins, otherwise
     *         {@code homePath} (which may be {@code null})
     */
    public static  String resolveStartupPath(String startupMode, String savedLastPath,
            boolean savedLastPathUsable, String homePath) {
        // L2207: if ("last".equals(uiPrefs().startupMode(pane1)))
        if (MODE_LAST.equals(startupMode)) {
            // L2210: if (!TextUtils.isEmpty(saved))
            if (savedLastPath != null && !savedLastPath.isEmpty()) {
                // L2212: if (f.isDirectory() || PrivilegeManager.Files.exists(this, saved))
                if (savedLastPathUsable) {
                    return savedLastPath;
                }
            }
        }
        // L2217: return home;
        return homePath;
    }
}