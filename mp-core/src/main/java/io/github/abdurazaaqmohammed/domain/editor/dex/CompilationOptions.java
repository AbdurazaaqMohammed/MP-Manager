package io.github.abdurazaaqmohammed.domain.editor.dex;

/** Options applied when compiling DEX output. */
public class CompilationOptions {
    public DexVersionOption dexVersion = DexVersionOption.KEEP;
    public boolean removeAllDebug = false;
    public boolean removeDebugSource = false;
    public boolean removeDebugLine = false;
    public boolean removeDebugParam = false;
    public boolean removeDebugPrologue = false;
    public boolean removeDebugLocal = false;
}
