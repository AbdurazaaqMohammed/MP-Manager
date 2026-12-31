package io.github.abdurazaaqmohammed.domain.viewer.image;

/** Result of an asynchronous drawable render. */
public final class DrawableLoadResult {
    public final DrawableRenderSession session;
    public final DrawableInfo info;
    public final String errorMessage;
    public final String fallbackXml;

    public DrawableLoadResult(DrawableRenderSession session, DrawableInfo info,
                              String errorMessage, String fallbackXml) {
        this.session = session;
        this.info = info;
        this.errorMessage = errorMessage;
        this.fallbackXml = fallbackXml;
    }

    public boolean ok() {
        return session != null && errorMessage == null;
    }
}
