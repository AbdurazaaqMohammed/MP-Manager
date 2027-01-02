package io.github.abdu.domain.apk.tools;

/** Candidate class receiving an injected library load call. */
public record ApkInjectionTarget(String className, int kind) {
    public ApkInjectionTarget {
        className = className == null ? "" : className;
    }
}
