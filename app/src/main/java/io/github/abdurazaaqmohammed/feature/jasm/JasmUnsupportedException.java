package io.github.abdurazaaqmohammed.feature.jasm;

/** Raised when a method body has no lossless text form in the restricted editor. */
public class JasmUnsupportedException extends Exception {

    public JasmUnsupportedException(String message) {
        super(message);
    }
}
