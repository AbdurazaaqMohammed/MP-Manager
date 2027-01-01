package io.github.abdurazaaqmohammed.domain.apk.optimize;

/** Receives log lines or short stage labels from an APK tool run. */
public interface ApkOptLogCallback {
    void onLog(String message);
}
