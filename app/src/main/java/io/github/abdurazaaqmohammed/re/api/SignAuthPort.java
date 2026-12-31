package io.github.abdurazaaqmohammed.re.api;

import io.github.abdurazaaqmohammed.re.apk.SignWrapper;

/** UI boundary port for signing dialogs. */
public interface SignAuthPort {

    /** Requests signing authentication for one key file. */
    void requireSignAuth(ReHost context, SignWrapper.SignKeyCallback callback, Runnable onAbandoned);

    /** Shows a signing feedback message on the host pane. */
    void showFeedback(ReHost context, CharSequence message);
}
