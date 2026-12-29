package io.github.abdurazaaqmohammed.app;

import android.content.ComponentName;
import android.content.Context;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/** Explicit component targets shared by non-UI callers through the composition root. */
public final class AppIntents {
    private AppIntents() {
    }

    /** Return the explicit component for the main file manager activity. */
    public static ComponentName mainActivity(Context context) {
        return new ComponentName(context, MainActivity.class);
    }
}