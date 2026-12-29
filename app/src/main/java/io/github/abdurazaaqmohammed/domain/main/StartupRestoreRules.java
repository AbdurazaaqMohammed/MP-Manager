package io.github.abdurazaaqmohammed.domain.main;

/**
 * Pure rules for the startup pane restore pass.
 * Pass saved facts as primitives and strings.
 * Read the returned decision to drive the panes.
 * This class holds no platform types.
 */
public final class StartupRestoreRules {

    /** Shared instance for stateless callers. */
    public static final StartupRestoreRules defaultInstance = new StartupRestoreRules();

    /** Saved-state key for the pane 1 folder path. */
    public static final String KEY_PANE1_PATH = "pane1_path";

    /** Saved-state key for the pane 2 folder path. */
    public static final String KEY_PANE2_PATH = "pane2_path";

    /** Saved-state key that marks pane 1 inside a zip archive. */
    public static final String KEY_PANE1_IN_ZIP = "pane1_in_zip";

    /** Saved-state key for the pane 1 zip entry path. */
    public static final String KEY_PANE1_ZIP_PATH = "pane1_zip_path";

    /** Saved-state key that marks pane 2 inside a zip archive. */
    public static final String KEY_PANE2_IN_ZIP = "pane2_in_zip";

    /** Saved-state key for the pane 2 zip entry path. */
    public static final String KEY_PANE2_ZIP_PATH = "pane2_zip_path";

    /** Saved-state key for the last selected pane index. */
    public static final String KEY_LAST_PANE = "last_pane";

    /** Action for one pane during the restore pass. */
    public enum PaneAction {
        /** No saved path. Skip this pane and mark it loaded. */
        SKIP,
        /** Open the saved zip entry. */
        ZIP,
        /** Open the saved folder. */
        FOLDER,
        /** The saved target is gone. Load the home folder. */
        FALLBACK_HOME
    }

    /** Overall result of the restore pass. */
    public enum StartupDecision {
        /** Both panes restored. */
        RESTORE_BOTH,
        /** Only pane 1 restored. */
        RESTORE_PANE1,
        /** Only pane 2 restored. */
        RESTORE_PANE2,
        /** No pane restored. Run the default startup load. */
        SKIP_RESTORE
    }

    private StartupRestoreRules() {
    }

    /** Count a saved path only when it is not null and not empty. */
    public boolean isRestorablePath(String path) {
        return path != null && !path.isEmpty();
    }

    /** Keep the saved pane index only when it is 1 or 2. */
    public boolean isValidLastPane(int lastPane) {
        return lastPane == 1 || lastPane == 2;
    }

    /** Save a pane path only for a local folder that is present. */
    public boolean shouldSavePanePath(boolean folderPresent, boolean networkSession) {
        return folderPresent && !networkSession;
    }

    /** Turn a null zip entry path into an empty string. */
    public String zipPathOrDefault(String zipPath) {
        return zipPath == null ? "" : zipPath;
    }

    /** Choose one action for one pane from the saved facts. */
    public PaneAction paneAction(boolean hasPath, boolean inZip, boolean isFile,
            boolean targetExists) {
        if (!hasPath) {
            return PaneAction.SKIP;
        }
        if (inZip) {
            return isFile ? PaneAction.ZIP : PaneAction.FALLBACK_HOME;
        }
        return targetExists ? PaneAction.FOLDER : PaneAction.FALLBACK_HOME;
    }

    /** Count a pane as restored only for a zip or folder action. */
    public boolean isRestored(PaneAction action) {
        return action == PaneAction.ZIP || action == PaneAction.FOLDER;
    }

    /** Fold the two pane results into one overall decision. */
    public StartupDecision startupDecision(boolean pane1Restored, boolean pane2Restored) {
        if (pane1Restored && pane2Restored) {
            return StartupDecision.RESTORE_BOTH;
        }
        if (pane1Restored) {
            return StartupDecision.RESTORE_PANE1;
        }
        if (pane2Restored) {
            return StartupDecision.RESTORE_PANE2;
        }
        return StartupDecision.SKIP_RESTORE;
    }

    /** Run the early scroll only while the row fade runs and the row exists. */
    public boolean allowsImmediateScroll(boolean rowFadeRunning, int position) {
        return rowFadeRunning && position >= 0;
    }

    /** Report whether the saved list has any row. */
    public boolean hasScrollRows(int itemCount) {
        return itemCount > 0;
    }

    /** Report whether the saved row lies inside the list range. */
    public boolean isScrollRowInRange(int position, int itemCount) {
        return itemCount > 0 && position >= 0 && position <= itemCount - 1;
    }
}
