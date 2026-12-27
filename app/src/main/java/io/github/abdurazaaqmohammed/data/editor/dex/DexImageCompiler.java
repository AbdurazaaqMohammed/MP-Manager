package io.github.abdurazaaqmohammed.data.editor.dex;

import io.github.abdurazaaqmohammed.domain.editor.DexImageSnapshot;

/**
 * Compile capability for one final DEX image.
 * The repository calls this inside the per-document critical section,
 * so the compiled bytes and the file replace stay consistent.
 * The composition root wires this to the DEX model that owns compilation.
 */
public interface DexImageCompiler {

    /**
     * Produces the final DEX bytes for the given snapshot.
     * Implement this from the compiled model state that matches
     * {@link DexImageSnapshot#generationSnapshot()}. Do not read a live
     * generation here. Throw to fail the commit.
     */
    byte[] compile(DexImageSnapshot snapshot) throws Exception;
}
