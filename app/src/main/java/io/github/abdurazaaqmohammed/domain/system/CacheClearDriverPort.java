package io.github.abdurazaaqmohammed.domain.system;

/**
 * Narrow adapter boundary for {@link CacheClearWorkflow}.
 * The UI layer implements this port with accessibility actions.
 * Keep service binding, node walking, and clicks in the UI adapter.
 */
public interface CacheClearDriverPort {

    /** Opens the app details screen. Return false when the open fails. */
    boolean openAppDetails(String packageName);

    /** Finds the "Clear cache" node and clicks it. Return true on a successful click. */
    boolean clickClearCache();

    /** Finds the "Storage" node and clicks it. Return true on a successful click. */
    boolean clickStorage();

    /** Presses the global BACK action. */
    void performBack();

    /** Runs {@code action} after {@code delayMillis} milliseconds. */
    void schedule(Runnable action, long delayMillis);
}