package io.github.abdurazaaqmohammed.re.api;

import io.github.abdurazaaqmohammed.re.api.SignWrapper;

/** UI boundary port for signing dialogs. */
public interface SignAuthPort {

    /** Shows a signing feedback message on the host pane. */
    void showFeedback(ReHost context, CharSequence message);
}
