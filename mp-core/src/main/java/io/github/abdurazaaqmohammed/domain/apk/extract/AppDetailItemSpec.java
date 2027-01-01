package io.github.abdurazaaqmohammed.domain.apk.extract;

/** Pure catalog entry mirroring one details-config row for domain mapping. */
public final class AppDetailItemSpec {

    public final String id;
    public final AppDetailItemInfo.Category category;
    public final boolean isExpandablePath;

    public AppDetailItemSpec(String id, AppDetailItemInfo.Category category,
                             boolean isExpandablePath) {
        this.id = id;
        this.category = category;
        this.isExpandablePath = isExpandablePath;
    }
}
