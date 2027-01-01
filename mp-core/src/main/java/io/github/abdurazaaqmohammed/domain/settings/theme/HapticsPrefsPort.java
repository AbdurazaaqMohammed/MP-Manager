package io.github.abdurazaaqmohammed.domain.settings.theme;

/** Read access to haptic feedback preferences. Implementations live in data. */
public interface HapticsPrefsPort {
    /** App-wide haptics toggle; true when unset. */
    boolean hapticsEnabled();

    /** Toggle for one event key; use the fallback when unset. */
    boolean eventEnabled(String eventKey, boolean fallback);
}