package io.github.abdurazaaqmohammed.domain.files;

/** Security option index lookup from ui.ftp.ProfileHelper (lines 133-141). */
public final class FtpProfileRules {

    /** Option order of R.array.ftp_security_options: 0 none, 1 explicit, 2 implicit. */
    public enum FtpSecurity {
        NONE(0), EXPLICIT_SSL(1), IMPLICIT_SSL(2);

        private final int index;

        FtpSecurity(int index) {
            this.index = index;
        }

        public int index() {
            return index;
        }

        public boolean ssl() {
            return index > 0;
        }

        public boolean implicit() {
            return index == IMPLICIT_SSL.index;
        }

        /** Reproduces the first-match label scan with a NONE fallback. */
        public static FtpSecurity fromLabel(String label, String[] labels) {
            if (labels == null) {
                return NONE;
            }
            for (int i = 0; i < labels.length; i++) {
                if (labels[i] != null && labels[i].equals(label)) {
                    return i < values().length ? values()[i] : EXPLICIT_SSL;
                }
            }
            return NONE;
        }
    }

    public static final FtpProfileRules defaultInstance = new FtpProfileRules();

    private FtpProfileRules() {
    }

    /** Options array is passed by the caller from resources. */
    public FtpSecurity securityTypeFromLabel(String text, String[] options) {
        return FtpSecurity.fromLabel(text, options);
    }
}
