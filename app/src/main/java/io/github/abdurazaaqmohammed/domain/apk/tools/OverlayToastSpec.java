package io.github.abdurazaaqmohammed.domain.apk.tools;

/**
 * Immutable options for injecting an overlay toast.
 */
public record OverlayToastSpec(
        String message,
        boolean longDuration,
        int gravity,
        int xOffset,
        int yOffset,
        boolean html,
        boolean base64,
        String hookMethod,
        boolean protectCode) {
    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    public static final class Builder {
        private String message = "";
        private boolean longDuration = true;
        private int gravity = -1;
        private int xOffset = 0;
        private int yOffset = 0;
        private boolean html = false;
        private boolean base64 = false;
        private String hookMethod = "onCreate";
        private boolean protectCode = false;

        private Builder() {
        }

        private Builder(OverlayToastSpec base) {
            this.message = base.message;
            this.longDuration = base.longDuration;
            this.gravity = base.gravity;
            this.xOffset = base.xOffset;
            this.yOffset = base.yOffset;
            this.html = base.html;
            this.base64 = base.base64;
            this.hookMethod = base.hookMethod;
            this.protectCode = base.protectCode;
        }

        public Builder message(String value) {
            this.message = value;
            return this;
        }

        public Builder longDuration(boolean value) {
            this.longDuration = value;
            return this;
        }

        public Builder gravity(int value) {
            this.gravity = value;
            return this;
        }

        public Builder xOffset(int value) {
            this.xOffset = value;
            return this;
        }

        public Builder yOffset(int value) {
            this.yOffset = value;
            return this;
        }

        public Builder html(boolean value) {
            this.html = value;
            return this;
        }

        public Builder base64(boolean value) {
            this.base64 = value;
            return this;
        }

        public Builder hookMethod(String value) {
            this.hookMethod = value;
            return this;
        }

        public Builder protectCode(boolean value) {
            this.protectCode = value;
            return this;
        }

        public OverlayToastSpec build() {
            return new OverlayToastSpec(message, longDuration, gravity, xOffset, yOffset, html, base64, hookMethod, protectCode);
        }
    }
}
