package io.github.abdurazaaqmohammed.domain.apk.tools;

/** Candidate class receiving an injected library load call. */
public record ApkInjectionTarget(String className, int kind) {
    public ApkInjectionTarget {
        className = className == null ? "" : className;
    }
}
