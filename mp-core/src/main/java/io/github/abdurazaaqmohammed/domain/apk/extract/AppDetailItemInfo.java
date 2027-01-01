package io.github.abdurazaaqmohammed.domain.apk.extract;

/**
 * Pure catalog entry for one configurable row on the app details sheet.
 * UI maps {@link #id} to localized label and icon resources; domain never
 * carries string or drawable resource identifiers.
 */
public final class AppDetailItemInfo {

    public enum Category {
        DETAIL,
        ACTION
    }

    public final String id;
    public final Category category;
    public final boolean isExpandablePath;
    public final boolean defaultHidden;
    /** Action dispatch code used by the extractor screen, or -1 for detail rows. */
    public final int actionCode;

    public AppDetailItemInfo(String id, Category category, boolean isExpandablePath,
                             boolean defaultHidden, int actionCode) {
        this.id = id;
        this.category = category;
        this.isExpandablePath = isExpandablePath;
        this.defaultHidden = defaultHidden;
        this.actionCode = actionCode;
    }
}
