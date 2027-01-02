package io.github.abdu.domain.apk.optimize;

import java.util.List;

/** Creates selection models for multi-choice spec dropdowns. */
public interface ApkOptMultiSelectionFactory {
    ApkOptMultiSelection create(List<String> values);
}
