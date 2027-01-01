package io.github.abdurazaaqmohammed.domain.editor.dex;

import com.android.tools.smali.dexlib2.iface.ClassDef;

/** In-memory state of one removed class, used to restore it on undo. */
public final class RemovedClassState {
    public final String className;
    public final ClassDef def;
    public final String pendingSmali;

    public RemovedClassState(String className, ClassDef def, String pendingSmali) {
        this.className = className;
        this.def = def;
        this.pendingSmali = pendingSmali;
    }
}
