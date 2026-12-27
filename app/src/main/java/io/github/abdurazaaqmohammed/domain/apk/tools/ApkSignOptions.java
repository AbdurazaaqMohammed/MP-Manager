package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;

/**
 * Signing key material and scheme flags for non-interactive APK signing.
 */
public record ApkSignOptions(
        File keyFile,
        String password,
        boolean v1,
        boolean v2,
        boolean v3,
        boolean v4,
        boolean zipalign,
        String signedBy,
        String keyAlias) {
    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    public static final class Builder {
        private File keyFile;
        private String password;
        private boolean v1 = true;
        private boolean v2 = true;
        private boolean v3 = true;
        private boolean v4 = false;
        private boolean zipalign = true;
        private String signedBy;
        private String keyAlias;

        private Builder() {
        }

        private Builder(ApkSignOptions base) {
            this.keyFile = base.keyFile;
            this.password = base.password;
            this.v1 = base.v1;
            this.v2 = base.v2;
            this.v3 = base.v3;
            this.v4 = base.v4;
            this.zipalign = base.zipalign;
            this.signedBy = base.signedBy;
            this.keyAlias = base.keyAlias;
        }

        public Builder keyFile(File value) {
            this.keyFile = value;
            return this;
        }

        public Builder password(String value) {
            this.password = value;
            return this;
        }

        public Builder v1(boolean value) {
            this.v1 = value;
            return this;
        }

        public Builder v2(boolean value) {
            this.v2 = value;
            return this;
        }

        public Builder v3(boolean value) {
            this.v3 = value;
            return this;
        }

        public Builder v4(boolean value) {
            this.v4 = value;
            return this;
        }

        public Builder zipalign(boolean value) {
            this.zipalign = value;
            return this;
        }

        public Builder signedBy(String value) {
            this.signedBy = value;
            return this;
        }

        public Builder keyAlias(String value) {
            this.keyAlias = value;
            return this;
        }

        public ApkSignOptions build() {
            return new ApkSignOptions(keyFile, password, v1, v2, v3, v4, zipalign, signedBy, keyAlias);
        }
    }
}
