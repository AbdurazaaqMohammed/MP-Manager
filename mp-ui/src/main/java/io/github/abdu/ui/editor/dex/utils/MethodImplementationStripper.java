package io.github.abdu.ui.editor.dex.utils;

import androidx.annotation.NonNull;
import com.android.tools.smali.dexlib2.DebugItemType;
import com.android.tools.smali.dexlib2.iface.ExceptionHandler;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.TryBlock;
import com.android.tools.smali.dexlib2.iface.debug.DebugItem;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import java.util.ArrayList;
import java.util.List;
import io.github.abdu.domain.editor.dex.CompilationOptions;

// method implemention stripper
class MethodImplementationStripper implements MethodImplementation {
    private final MethodImplementation delegate;
    private final CompilationOptions options;

    public MethodImplementationStripper(MethodImplementation delegate, CompilationOptions options) {
        this.delegate = delegate;
        this.options = options;
    }

    @Override public int getRegisterCount() { return delegate.getRegisterCount(); }
    @NonNull
    @Override public Iterable<? extends Instruction> getInstructions() { return delegate.getInstructions(); }
    @NonNull
    @Override public List<? extends TryBlock<? extends ExceptionHandler>> getTryBlocks() { return delegate.getTryBlocks(); }

    @NonNull
    @Override public Iterable<? extends DebugItem> getDebugItems() {
        if (options.removeAllDebug) return new ArrayList<>();
        List<DebugItem> filtered = new ArrayList<>();
        boolean hasLineNumbers = false;
        for (DebugItem item : delegate.getDebugItems()) {
            boolean remove = false;
            switch (item.getDebugItemType()) {
                case DebugItemType.SET_SOURCE_FILE:
                    if (options.removeDebugSource) remove = true;
                    break;
                case DebugItemType.LINE_NUMBER:
                    if (options.removeDebugLine) remove = true;
                    else hasLineNumbers = true;
                    break;
                case DebugItemType.PROLOGUE_END:
                case DebugItemType.EPILOGUE_BEGIN:
                    if (options.removeDebugPrologue || options.removeDebugLine) remove = true;
                    break;
                case DebugItemType.START_LOCAL:
                case DebugItemType.END_LOCAL:
                case DebugItemType.RESTART_LOCAL:
                case DebugItemType.START_LOCAL_EXTENDED:
                    if (options.removeDebugLocal) remove = true;
                    break;
            }
            if (!remove) filtered.add(item);
        }
        // If the only debug items are dummy epilogue/prologue without lines or locals, strip them
        if (filtered.size() <= 2 && !hasLineNumbers) {
            boolean onlyDummy = true;
            for (DebugItem d : filtered) {
                int type = d.getDebugItemType();
                if (type != DebugItemType.PROLOGUE_END && type != DebugItemType.EPILOGUE_BEGIN) {
                    onlyDummy = false;
                    break;
                }
            }
            if (onlyDummy) return new ArrayList<>();
        }
        return filtered;
    }
}
