package io.github.abdurazaaqmohammed.domain.editor.dex;

import java.util.List;

/** Factory port for composing DEX class tree engines behind an interface. */
public interface DexTreeFactory {
    DexTreePort create(List<String> dexPaths, String cacheDir) throws Exception;
}
