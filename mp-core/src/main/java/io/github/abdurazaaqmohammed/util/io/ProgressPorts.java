package io.github.abdurazaaqmohammed.util.io;

import android.app.Activity;

/**
 * Static access point that binds the UI progress manager into :mp-core.
 * The application shell binds the implementation at startup. Progress
 * dialogs cannot exist without the UI layer, so an unbound holder throws.
 */
public final class ProgressPorts {

    /** Creates the dialog-backed manager for an activity. */
    public interface Factory {
        ProgressPort create(Activity activity, boolean indeterminate);
    }

    /** Control surface for the notification pause and cancel actions. */
    public interface Controls {
        void togglePauseActive();

        void togglePause(int notificationId);

        void cancel(int notificationId);

        void cancelActive();
    }

    private static volatile Factory factory;
    private static volatile Controls controls;

    private ProgressPorts() {}

    /** Installs the factory and controls. Call this from the application shell. */
    public static void bind(Factory f, Controls c) {
        factory = f;
        controls = c;
    }

    /** Creates a progress manager for the activity through the bound factory. */
    public static ProgressPort create(Activity activity, boolean indeterminate) {
        Factory f = factory;
        if (f == null) throw new IllegalStateException("ProgressPorts not bound");
        return f.create(activity, indeterminate);
    }

    /** Pauses the active operation. */
    public static void togglePauseActive() { controls().togglePauseActive(); }

    /** Pauses one operation by notification id. */
    public static void togglePause(int notificationId) { controls().togglePause(notificationId); }

    /** Cancels one operation by notification id. */
    public static void cancel(int notificationId) { controls().cancel(notificationId); }

    /** Cancels the active operation. */
    public static void cancelActive() { controls().cancelActive(); }

    private static Controls controls() {
        Controls c = controls;
        if (c == null) throw new IllegalStateException("ProgressPorts not bound");
        return c;
    }
}
