package io.github.abdurazaaqmohammed.re.api;

import io.github.abdurazaaqmohammed.re.apk.ApkSignatureTools;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;

/**
 * Construction seam for the APK signature tool workflows. Host screens
 * construct this bridge instead of the {@code re.apk} engine class, so the
 * boundary rules stay met. The extends clause keeps every public workflow
 * and the {@link ApkSignatureDialogsApi} contract reachable without
 * delegation code.
 */
public class ApkSignatureToolsBridge extends ApkSignatureTools {

    /** Creates the tool set bound to one host pane. */
    public ApkSignatureToolsBridge(ReHost context, DialogUtil dialogUtil, UIHelper uiHelper,
                                   boolean pane1) {
        super(context, dialogUtil, uiHelper, pane1);
    }
}
