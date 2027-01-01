package io.github.abdurazaaqmohammed.feature.hardening;

import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction;
import com.android.tools.smali.util.ExceptionWithContext;

/** Shared branch offset overflow check for the hardening pipelines. */
final class OffsetMath {

    private OffsetMath() {
    }

    /** Detect a branch offset overflow caused by jumbo promotion. */
    public static boolean isBranchOffsetOverflow(RuntimeException failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (!(cause instanceof ExceptionWithContext) || cause.getMessage() == null
                    || !cause.getMessage().contains("Offset must be in [-32768, 32767]")) continue;
            for (StackTraceElement frame : cause.getStackTrace()) {
                if (frame.getClassName().equals(BuilderOffsetInstruction.class.getName())
                        && frame.getMethodName().equals("getCodeOffset")) return true;
            }
        }
        return false;
    }
}