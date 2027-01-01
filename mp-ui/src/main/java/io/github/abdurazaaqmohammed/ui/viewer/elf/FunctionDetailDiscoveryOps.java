package io.github.abdurazaaqmohammed.ui.viewer.elf;


import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmFunction;

/**
 * Shared discovery and decode for FunctionDetailActivity.
 * Extracted from FunctionDetailActivity. W-13 pass 4.
 */
final class FunctionDetailDiscoveryOps {

    static ArmFunction findFunction(FunctionDetailActivity activity, long va) {
        long normalized = FunctionDetailActivity.port().normalizeSymbolAddress(va, activity.isArm64);
        ArmFunction exact = activity.functionByVa.get(normalized);
        if (exact != null) return exact;
        exact = FunctionDetailActivity.port().findExactFunction(activity.allFunctions, normalized);
        if (exact != null) return exact;
        return FunctionDetailActivity.port().findContainingFunction(activity.allFunctions, normalized);
    }

    static int findInstructionIndex(FunctionDetailActivity activity, long va) {
        long normalized = FunctionDetailActivity.port().normalizeSymbolAddress(va, activity.isArm64);
        for (int i = 0; i < activity.instructions.size(); i++) {
            if (activity.instructions.get(i).address == normalized) return i;
        }
        return -1;
    }

    static String getDisplayName(FunctionDetailActivity activity) {
        if (activity.currentFunction != null) {
            String name = activity.currentFunction.getDisplayName();
            if (name != null && !name.isEmpty()) return name;
        }
        return activity.functionName != null ? activity.functionName : "";
    }
}
