package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable advanced widget description inside a custom dialog.
 */
public record OverlayWidgetSpec(
        String kind,
        String text,
        float textSizeSp,
        int textColor,
        int fontStyle,
        String font,
        String fontPath,
        String imageB64,
        String btnAction,
        String url,
        int btnBg,
        int btnBg2,
        float btnCornerRadiusDp,
        float btnBorderWidthDp,
        int btnBorderColor,
        int btnPaddingDp,
        boolean btnAnim,
        List<Integer> btnAnimColors,
        int btnAnimSpeedMs,
        boolean btnAnimRainbow,
        int leftDp,
        int topDp) {
    public OverlayWidgetSpec {
        if (btnAnimColors != null) {
            btnAnimColors = Collections.unmodifiableList(new ArrayList<>(btnAnimColors));
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    public static final class Builder {
        private String kind = "text";
        private String text = "";
        private float textSizeSp = 16f;
        private int textColor = 0;
        private int fontStyle = 0;
        private String font = "";
        private String fontPath = "";
        private String imageB64 = "";
        private String btnAction = "Dismiss";
        private String url = "";
        private int btnBg = 0;
        private int btnBg2 = 0;
        private float btnCornerRadiusDp = 0f;
        private float btnBorderWidthDp = 0f;
        private int btnBorderColor = -1;
        private int btnPaddingDp = 0;
        private boolean btnAnim = false;
        private List<Integer> btnAnimColors = null;
        private int btnAnimSpeedMs = 0;
        private boolean btnAnimRainbow = false;
        private int leftDp = 0;
        private int topDp = 0;

        private Builder() {
        }

        private Builder(OverlayWidgetSpec base) {
            this.kind = base.kind;
            this.text = base.text;
            this.textSizeSp = base.textSizeSp;
            this.textColor = base.textColor;
            this.fontStyle = base.fontStyle;
            this.font = base.font;
            this.fontPath = base.fontPath;
            this.imageB64 = base.imageB64;
            this.btnAction = base.btnAction;
            this.url = base.url;
            this.btnBg = base.btnBg;
            this.btnBg2 = base.btnBg2;
            this.btnCornerRadiusDp = base.btnCornerRadiusDp;
            this.btnBorderWidthDp = base.btnBorderWidthDp;
            this.btnBorderColor = base.btnBorderColor;
            this.btnPaddingDp = base.btnPaddingDp;
            this.btnAnim = base.btnAnim;
            this.btnAnimColors = base.btnAnimColors;
            this.btnAnimSpeedMs = base.btnAnimSpeedMs;
            this.btnAnimRainbow = base.btnAnimRainbow;
            this.leftDp = base.leftDp;
            this.topDp = base.topDp;
        }

        public Builder kind(String value) {
            this.kind = value;
            return this;
        }

        public Builder text(String value) {
            this.text = value;
            return this;
        }

        public Builder textSizeSp(float value) {
            this.textSizeSp = value;
            return this;
        }

        public Builder textColor(int value) {
            this.textColor = value;
            return this;
        }

        public Builder fontStyle(int value) {
            this.fontStyle = value;
            return this;
        }

        public Builder font(String value) {
            this.font = value;
            return this;
        }

        public Builder fontPath(String value) {
            this.fontPath = value;
            return this;
        }

        public Builder imageB64(String value) {
            this.imageB64 = value;
            return this;
        }

        public Builder btnAction(String value) {
            this.btnAction = value;
            return this;
        }

        public Builder url(String value) {
            this.url = value;
            return this;
        }

        public Builder btnBg(int value) {
            this.btnBg = value;
            return this;
        }

        public Builder btnBg2(int value) {
            this.btnBg2 = value;
            return this;
        }

        public Builder btnCornerRadiusDp(float value) {
            this.btnCornerRadiusDp = value;
            return this;
        }

        public Builder btnBorderWidthDp(float value) {
            this.btnBorderWidthDp = value;
            return this;
        }

        public Builder btnBorderColor(int value) {
            this.btnBorderColor = value;
            return this;
        }

        public Builder btnPaddingDp(int value) {
            this.btnPaddingDp = value;
            return this;
        }

        public Builder btnAnim(boolean value) {
            this.btnAnim = value;
            return this;
        }

        public Builder btnAnimColors(List<Integer> value) {
            this.btnAnimColors = value;
            return this;
        }

        public Builder btnAnimSpeedMs(int value) {
            this.btnAnimSpeedMs = value;
            return this;
        }

        public Builder btnAnimRainbow(boolean value) {
            this.btnAnimRainbow = value;
            return this;
        }

        public Builder leftDp(int value) {
            this.leftDp = value;
            return this;
        }

        public Builder topDp(int value) {
            this.topDp = value;
            return this;
        }

        public OverlayWidgetSpec build() {
            return new OverlayWidgetSpec(kind, text, textSizeSp, textColor, fontStyle, font, fontPath, imageB64, btnAction, url, btnBg, btnBg2, btnCornerRadiusDp, btnBorderWidthDp, btnBorderColor, btnPaddingDp, btnAnim, btnAnimColors, btnAnimSpeedMs, btnAnimRainbow, leftDp, topDp);
        }
    }
}
