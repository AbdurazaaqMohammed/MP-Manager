package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.util.List;

/** Saved overlay toast and dialog profiles. */
public interface OverlayProfileStore {

    List<String> toastNames();

    List<String> dialogNames();

    OverlayToastSpec getToast(String name);

    OverlayDialogSpec getDialog(String name);

    void putToast(String name, OverlayToastSpec options);

    void putDialog(String name, OverlayDialogSpec options);

    void removeToast(String name);

    void removeDialog(String name);
}
