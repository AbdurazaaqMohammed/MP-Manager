package io.github.abdurazaaqmohammed.domain.settings;

/**
 * Pure linkage rules from the access settings screen.
 * Each rule maps switch states to an enabled or visible result.
 * The UI layer maps true to visible and false to hidden.
 */
public class AccessVisibilityRules {

    public static final AccessVisibilityRules defaultInstance = new AccessVisibilityRules();

    /**
     * A channel toggle is enabled when the channel is available or already on.
     * Source: SettingsController.setupAccessSettings L3523-3531.
     */
    public boolean isChannelToggleEnabled(boolean available, boolean channelOn) {
        return available || channelOn;
    }




    /**
     * The install group is visible when root or Shizuku is ready.
     * Source: SettingsController.setupAccessSettings L3546.
     */
    public boolean isInstallGroupVisible(boolean rootReady, boolean shizukuReady) {
        return rootReady || shizukuReady;
    }



    /**
     * The custom package field is visible when the mode is custom.
     * Source: SettingsController.setupAccessSettings L3405-3407.
     */
    public boolean isCustomPackageFieldVisible(String mode) {
        return "custom".equals(mode);
    }

    /**
     * Installer source index: play=2, shell=3, custom=4, initiator=1, else 0.
     * Source: SettingsController.setupAccessSettings L3410-3414.
     */
    public int installerSourceIndex(String mode) {
        if ("play".equals(mode)) {
            return 2;
        }
        if ("shell".equals(mode)) {
            return 3;
        }
        if ("custom".equals(mode)) {
            return 4;
        }
        if ("initiator".equals(mode)) {
            return 1;
        }
        return 0;
    }

    /**
     * Root file ops is checked by default when the setting key is absent.
     * Source: SettingsController.setupAccessSettings L3455-3456.
     */
    public boolean isRootFileOpsDefaultOn(boolean settingExists) {
        return !settingExists;
    }
}
