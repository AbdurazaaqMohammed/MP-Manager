package io.github.abdurazaaqmohammed.domain.files;

/** Security option index lookup from ui.ftp.ProfileHelper (lines 133-141). */
public final class FtpProfileRules {

    public static final FtpProfileRules defaultInstance = new FtpProfileRules();

    private FtpProfileRules() {
    }

    /** Options array is passed by the caller from resources. */
    public int getSecurityTypeIndex(String text, String[] options) {
        if (options == null) {
            return 0;
        }
        for (int i = 0; i < options.length; i++) {
            if (options[i] != null && options[i].equals(text)) {
                return i;
            }
        }
        return 0;
    }
}
