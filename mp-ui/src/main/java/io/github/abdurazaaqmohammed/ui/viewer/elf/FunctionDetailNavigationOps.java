package io.github.abdurazaaqmohammed.ui.viewer.elf;

import java.io.File;
import java.util.Deque;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmFunction;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

/**
 * Navigation history for FunctionDetailActivity.
 * Extracted from FunctionDetailActivity. W-13 pass 4.
 */
final class FunctionDetailNavigationOps {


    // ---- Navigation history ----

    static void navigateToFunction(FunctionDetailActivity activity, ArmFunction target) {
        if (target == null) return;
        if (activity.currentFunction != null && activity.currentFunction.vaddr == target.vaddr) {
            scrollToInstruction(activity, target.vaddr);
            return;
        }
        if (activity.currentFunction != null) {
            activity.backwardHistory.push(activity.currentFunction.vaddr);
            if (activity.backwardHistory.size() > 16) activity.backwardHistory.removeLast();
        }
        activity.forwardHistory.clear();
        activity.applyFunction(target);
        activity.loadFunctionCode(target);
    }

    static void navigateToAddress(FunctionDetailActivity activity, long rawVa) {
        if (rawVa <= 0) return;
        long targetVa = FunctionDetailActivity.port().normalizeSymbolAddress(rawVa, activity.isArm64);
        if (activity.currentFunction != null) {
            long start = activity.currentFunction.vaddr;
            long end = start + Math.max(1L, activity.currentFunction.size);
            if (targetVa >= start && targetVa < end) {
                if (activity.findInstructionIndex(targetVa) >= 0) {
                    long prevVa = activity.selectedInstructionVa > 0 ? activity.selectedInstructionVa : activity.currentFunction.vaddr;
                    if (prevVa != targetVa) {
                        activity.backwardHistory.push(prevVa);
                        if (activity.backwardHistory.size() > 32) activity.backwardHistory.removeLast();
                        activity.forwardHistory.clear();
                    }
                    activity.selectedInstructionVa = targetVa;
                    scrollToInstruction(activity, targetVa);
                    activity.updateBottomBar();
                } else if (activity.supportedElf && activity.currentFunction.size > activity.loadedBytes) {
                    activity.pendingScrollVa = targetVa;
                    activity.loadMoreCode();
                } else {
                    MpFeedback.show(activity,
                            activity.getString(R.string.so_editor_function_not_found, activity.formatHex(targetVa)), null);
                }
                return;
            }
        }
        ArmFunction target = activity.findFunction(targetVa);
        if (target == null) {
            MpFeedback.show(activity,
                    activity.getString(R.string.so_editor_function_not_found, activity.formatHex(targetVa)), null);
            return;
        }
        navigateToFunction(activity, target);
    }

    static void scrollToInstruction(FunctionDetailActivity activity, long targetVa) {
        if (activity.currentFunction == null) return;
        int idx = activity.findInstructionIndex(targetVa);
        if (idx < 0) {
            MpFeedback.show(activity,
                    activity.getString(R.string.so_editor_function_not_found, activity.formatHex(targetVa)), null);
            return;
        }
        activity.pendingScrollVa = targetVa;
        if (idx >= activity.visibleInstructionCount) {
            activity.visibleInstructionCount = Math.min(activity.instructions.size(), idx + 1);
        }
        if (activity.currentTab != FunctionDetailActivity.TAB_DISASSEMBLY) {
            activity.currentTab = FunctionDetailActivity.TAB_DISASSEMBLY;
            activity.refreshTabStrip();
            activity.updateBottomBar();
        }
        activity.renderCurrentTab();
    }

    static void navigateBackward(FunctionDetailActivity activity) {
        if (activity.backwardHistory.isEmpty()) return;
        activity.forwardHistory.push(activity.currentFunction != null ? activity.currentFunction.vaddr : activity.functionVa);
        ArmFunction target = popValidFunction(activity, activity.backwardHistory);
        if (target == null) {
            activity.updateBottomBar();
            return;
        }
        activity.applyFunction(target);
        activity.loadFunctionCode(target);
    }

    static void navigateForward(FunctionDetailActivity activity) {
        if (activity.forwardHistory.isEmpty()) return;
        activity.backwardHistory.push(activity.currentFunction != null ? activity.currentFunction.vaddr : activity.functionVa);
        ArmFunction target = popValidFunction(activity, activity.forwardHistory);
        if (target == null) {
            activity.updateBottomBar();
            return;
        }
        activity.applyFunction(target);
        activity.loadFunctionCode(target);
    }

    static ArmFunction popValidFunction(FunctionDetailActivity activity, Deque<Long> stack) {
        while (!stack.isEmpty()) {
            long va = stack.pop();
            ArmFunction f = activity.findFunction(va);
            if (f != null) {
                activity.selectedInstructionVa = va;
                return f;
            }
            if (activity.currentFunction != null && va >= activity.currentFunction.vaddr
                    && va < activity.currentFunction.vaddr + Math.max(1L, activity.currentFunction.size)) {
                activity.selectedInstructionVa = va;
                return activity.currentFunction;
            }
        }
        return null;
    }

    static void updateToolbarSubtitle(FunctionDetailActivity activity) {
        if (activity.subtitleView == null) return;
        String name = activity.getDisplayName();
        if (name == null || name.isEmpty()) {
            activity.subtitleView.setText(activity.soPath != null ? new File(activity.soPath).getName() : "");
        } else {
            activity.subtitleView.setText(name + " · VA " + activity.formatHex(activity.functionVa));
        }
    }
}
