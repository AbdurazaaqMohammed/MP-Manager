package io.github.abdurazaaqmohammed.ui.viewer.elf;

import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.re.InstructionFormatRules;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmFunction;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmInstruction;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeInspectPort;

/** Builds the visible disassembly text and optional annotation for one row. */
final class FunctionInsnDisplay {

    static final class Result {
        final String rawLine;
        final String displayText;

        Result(String rawLine, String displayText) {
            this.rawLine = rawLine;
            this.displayText = displayText;
        }
    }

    private FunctionInsnDisplay() {
    }

    static Result build(ArmInstruction inst, NativeInspectPort port, boolean arm64,
                        boolean dartMode, long currentFunctionVa,
                        Map<Long, ArmFunction> functionByVa,
                        Map<Long, String> dartPoolNotes,
                        Map<Long, String> dartFuncNames) {
        String line = inst.fullAsm != null && !inst.fullAsm.isEmpty()
                ? inst.fullAsm : (inst.mnemonic != null ? inst.mnemonic : ".inst");
        long branchTarget = inst.branchTarget;
        String annotation = "";
        if (branchTarget > 0) {
            long lookup = port.normalizeSymbolAddress(branchTarget, arm64);
            ArmFunction target = functionByVa.get(lookup);
            if (target != null && (currentFunctionVa < 0 || target.vaddr != currentFunctionVa)) {
                annotation = "  <" + target.getDisplayName() + ">";
            } else if (dartMode && dartFuncNames != null) {
                String dName = dartFuncNames.get(lookup);
                if (dName != null && !dName.isEmpty()) {
                    annotation = "  <" + dName + ">";
                }
            }
        }

        if (annotation.isEmpty() && dartMode && dartPoolNotes != null && !dartPoolNotes.isEmpty()
                && (line.contains("X27") || line.contains("x27"))) {
            int hash = line.indexOf('#');
            if (hash >= 0) {
                int endIdx = hash + 1;
                while (endIdx < line.length() && (Character.isDigit(line.charAt(endIdx))
                        || line.charAt(endIdx) == 'x' || line.charAt(endIdx) == 'X'
                        || (line.charAt(endIdx) >= 'a' && line.charAt(endIdx) <= 'f')
                        || (line.charAt(endIdx) >= 'A' && line.charAt(endIdx) <= 'F'))) {
                    endIdx++;
                }
                String tok = line.substring(hash + 1, endIdx);
                try {
                    long poolOff = (tok.startsWith("0x") || tok.startsWith("0X"))
                            ? Long.parseUnsignedLong(tok.substring(2), 16)
                            : Long.parseLong(tok);
                    String note = dartPoolNotes.get(poolOff);
                    if (note != null && !note.isEmpty()) {
                        annotation = "  ; PP -> " + note;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (annotation.isEmpty() && dartMode) {
            String low = line.toLowerCase(Locale.ROOT);
            if (low.startsWith("brk")) {
                annotation = "  ; Throw or rethrow stub";
            } else {
                String sem = dartSemanticAnnotation(line, dartMode, dartPoolNotes, dartFuncNames);
                if (sem != null && !sem.isEmpty()) {
                    annotation = "  ; " + sem;
                }
            }
        }
        if (annotation.isEmpty() && !dartMode && arm64
                && (line.contains("[X0") || line.contains("[x0")) && line.contains("#")) {
            int hash = line.indexOf('#');
            int endIdx = hash + 1;
            while (endIdx < line.length() && (Character.isDigit(line.charAt(endIdx))
                    || line.charAt(endIdx) == 'x' || line.charAt(endIdx) == 'X'
                    || (line.charAt(endIdx) >= 'a' && line.charAt(endIdx) <= 'f')
                    || (line.charAt(endIdx) >= 'A' && line.charAt(endIdx) <= 'F'))) endIdx++;
            String tok = line.substring(hash + 1, endIdx);
            try {
                long off = (tok.startsWith("0x") || tok.startsWith("0X"))
                        ? Long.parseUnsignedLong(tok.substring(2), 16) : Long.parseLong(tok);
                String jni = port.lookupJniEnv64(off);
                if (jni != null) annotation = "  ; JNIEnv->" + jni;
            } catch (NumberFormatException ignored) {
            }
        }
        String display = InstructionFormatRules.defaultInstance
                .formatDartStyleAsm(line, dartMode && arm64) + annotation;
        return new Result(line, display);
    }

    /** Returns the semantic annotation for a raw instruction line, if any. */
    static String semanticAnnotation(String rawText, boolean dartMode,
                                     Map<Long, String> dartPoolNotes,
                                     Map<Long, String> dartFuncNames) {
        return dartSemanticAnnotation(rawText, dartMode, dartPoolNotes, dartFuncNames);
    }

    private static String dartSemanticAnnotation(String rawText, boolean dartMode,
                                                 Map<Long, String> dartPoolNotes,
                                                 Map<Long, String> dartFuncNames) {
        if (!dartMode || rawText == null || rawText.isEmpty()) return null;
        String lower = rawText.toLowerCase(Locale.ROOT).replace('\t', ' ').trim();
        // LoadClassId: ubfx xD, xS, #12, #20
        if (lower.startsWith("ubfx ") && lower.contains("#12") && lower.contains("#20")) {
            String[] parts = lower.substring(5).split(",");
            if (parts.length >= 2) {
                String dst = parts[0].trim().replace('x', 'r').replace('w', 'r');
                String src = parts[1].trim().replace('x', 'r').replace('w', 'r');
                return "LoadClassId · " + dst + " = classId(" + src + ")";
            }
        }
        // DecompressPointer: add xD, xD, x28, lsl #32
        if (lower.startsWith("add ") && lower.contains("x28") && lower.contains("lsl #32")) {
            String[] parts = lower.substring(4).split(",");
            if (parts.length >= 1) {
                String dst = parts[0].trim().replace('x', 'r');
                return "DecompressPointer · " + dst;
            }
        }
        // Global dispatch table load: ldr x30, [x21, x30, lsl #3]
        if (lower.startsWith("ldr ") && lower.contains("[x21")) {
            return "GDT[cid + disp]()";
        }
        // ObjectPool load: ldr xD, [x27, #imm]
        if ((lower.startsWith("ldr ") || lower.startsWith("ldur ")) && lower.contains("x27")) {
            int hash = lower.indexOf('#');
            if (hash >= 0) {
                int end = hash + 1;
                while (end < lower.length() && lower.charAt(end) != ']'
                        && lower.charAt(end) != ',' && lower.charAt(end) != ' ') end++;
                String tok = lower.substring(hash + 1, end);
                try {
                    long off = tok.startsWith("0x")
                            ? Long.parseUnsignedLong(tok.substring(2), 16)
                            : Long.parseLong(tok);
                    String note = dartPoolNotes != null ? dartPoolNotes.get(off) : null;
                    if (note != null && !note.isEmpty()) {
                        return "PP[0x" + Long.toHexString(off) + "] · " + note;
                    }
                    return "PP[0x" + Long.toHexString(off) + "]";
                } catch (NumberFormatException ignored) {
                }
            }
        }
        // Dart field load: ldur wD, [xS, #imm]
        if (lower.startsWith("ldur ") && !lower.contains("x29")
                && !lower.contains("x27") && !lower.contains("x26")) {
            int lb = lower.indexOf('[');
            int hash = lower.indexOf('#');
            if (lb >= 0 && hash > lb) {
                String[] lhs = lower.substring(5, lb).split(",");
                String dst = lhs[0].trim().replace('w', 'r').replace('x', 'r');
                int baseEnd = lower.indexOf(',', lb);
                if (baseEnd < 0) baseEnd = lower.indexOf(']', lb);
                if (baseEnd > lb) {
                    String baseReg = lower.substring(lb + 1, baseEnd)
                            .trim().replace('x', 'r');
                    int end = hash + 1;
                    while (end < lower.length() && lower.charAt(end) != ']'
                            && lower.charAt(end) != ' ') end++;
                    String off = lower.substring(hash + 1, end);
                    if (!off.startsWith("-")) {
                        return "LoadField · " + dst + " = " + baseReg + ".field_" + off;
                    }
                }
            }
        }
        // Branch target function name
        if (lower.startsWith("bl ") && dartFuncNames != null && !dartFuncNames.isEmpty()) {
            int idx = lower.indexOf("0x");
            if (idx >= 0) {
                int end = idx + 2;
                while (end < lower.length() && Character.digit(lower.charAt(end), 16) >= 0) end++;
                try {
                    long target = Long.parseUnsignedLong(lower.substring(idx + 2, end), 16);
                    String fn = dartFuncNames.get(target);
                    if (fn != null && !fn.isEmpty()) return "Call · " + fn;
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return null;
    }
}
