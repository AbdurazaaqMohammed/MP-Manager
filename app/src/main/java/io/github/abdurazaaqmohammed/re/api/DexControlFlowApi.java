package io.github.abdurazaaqmohammed.re.api;

/**
 * Smali control-flow cleanup API used by the editor.
 *
 * <p>Callers hand over Smali text and get cleaned Smali text back. Engine
 * types stay inside the implementation. Obtain an instance through
 * {@link DexControlFlowHolder#getDefault()}.
 */
public interface DexControlFlowApi {

    /**
     * Performs control-flow cleanup on Smali method bodies. Returns the
     * cleaned text, or an empty string when the input is null or empty.
     */
    String cleanSmaliControlFlow(String smali);
}
