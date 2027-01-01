package io.github.abdurazaaqmohammed.feature.system.crash;

/**
 * Lite port of LogFox's crash types
 * (https://github.com/F0x1d/LogFox, GPL-3.0).
 */
public enum CrashType {
    JAVA("Java"),
    JNI("JNI"),
    ANR("ANR");

    public final String readableName;

    CrashType(String readableName) {
        this.readableName = readableName;
    }
}
