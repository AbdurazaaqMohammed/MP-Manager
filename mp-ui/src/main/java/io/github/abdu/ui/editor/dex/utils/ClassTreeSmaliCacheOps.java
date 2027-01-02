// ClassTree smali cache budget and pending smali text storage. Bodies move verbatim from ClassTree.
package io.github.abdu.ui.editor.dex.utils;

public final class ClassTreeSmaliCacheOps {
    public static long smaliCacheBudget() {
        long maxBytes = Runtime.getRuntime().maxMemory();
        long budgetBytes = Math.min(256L * 1024 * 1024, Math.max(8L * 1024 * 1024, maxBytes / 3));
        return budgetBytes / 2; // one char of smali text costs 2 bytes on ART
    }

    public static void saveSmali(ClassTree host, String type, String smali) {
        synchronized (host.editLock) {
            // The generation is bumped before the mutation: a compiling pass that snapshot the
            // old generation is guaranteed to see the bump and discard its result.
            ClassTreeAutoSaveOps.bumpDexForType(host, type);
            host.pendingSmaliMap.put(type, smali);
            host.pureSmaliCache.remove(type);
            ClassTreeSaveOps.recordEditedClass(host, type);
        }
        host.saveStateListener.accept(true, false);
    }
}