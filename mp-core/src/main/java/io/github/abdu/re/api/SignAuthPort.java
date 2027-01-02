package io.github.abdu.re.api;

import io.github.abdu.re.api.SignWrapper;

/** UI boundary port for signing dialogs. */
public interface SignAuthPort {

    /** Shows a signing feedback message on the host pane. */
    void showFeedback(ReHost context, CharSequence message);
}
