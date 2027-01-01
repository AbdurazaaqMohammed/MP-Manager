package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.util.List;
import java.util.Set;

/** App details sheet configuration entries of the details config engine. */
public interface AppDetailConfigPort {
    List<AppDetailItemSpec> detailItems();

    Set<String> defaultHiddenKeys();

    List<String> detailOrder();

    void setDetailOrder(List<String> order);

    Set<String> hiddenKeys();

    void setHiddenKeys(Set<String> hidden);

    boolean isHidden(String id);

    void toggleHidden(String id);
}
