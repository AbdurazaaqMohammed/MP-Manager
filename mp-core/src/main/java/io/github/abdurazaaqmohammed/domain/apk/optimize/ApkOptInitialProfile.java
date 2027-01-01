package io.github.abdurazaaqmohammed.domain.apk.optimize;

/** Initial profile dropdown selection and values to apply when opening the AAPT2 dialog. */
public final class ApkOptInitialProfile {
    private final int selectedIndex;
    private final String profileFieldText;
    private final ApkOptProfile profileToApply;

    public ApkOptInitialProfile(int selectedIndex, String profileFieldText,
                                ApkOptProfile profileToApply) {
        this.selectedIndex = selectedIndex;
        this.profileFieldText = profileFieldText == null ? "" : profileFieldText;
        this.profileToApply = profileToApply;
    }

    public int getSelectedIndex() {
        return selectedIndex;
    }

    public String getProfileFieldText() {
        return profileFieldText;
    }

    public ApkOptProfile getProfileToApply() {
        return profileToApply;
    }
}
