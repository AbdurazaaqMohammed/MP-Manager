package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.util.List;

/** Stateful multi-selection model over a fixed list of available spec values. */
public interface ApkOptMultiSelection {
    /** Replaces selection with values that exist in the available items (case-insensitive match). */
    void setSelected(List<String> values);

    List<String> getSelected();

    List<String> getItems();

    /** Comma-joined selected values. */
    String getValue();

    void toggleAt(int position);

    boolean isSelected(String value);

    boolean allSelected();

    int count();

    String itemAt(int position);
}
