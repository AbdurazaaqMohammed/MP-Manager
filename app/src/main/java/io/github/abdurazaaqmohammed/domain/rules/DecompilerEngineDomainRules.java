package io.github.abdurazaaqmohammed.domain.rules;

import java.math.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;

public final class DecompilerEngineDomainRules {
    public static final DecompilerEngineDomainRules defaultInstance = new DecompilerEngineDomainRules();

    private DecompilerEngineDomainRules() {}

    public String binaryOp(String m) {
        switch (m) {
            case "add": case "adds": return "+";
            case "sub": case "subs": return "-";
            case "mul": return "*";
            case "udiv": case "sdiv": return "/";
            case "and": case "ands": return "&";
            case "orr": return "|";
            case "eor": return "^";
            case "lsl": return "<<";
            case "lsr": case "asr": return ">>";
            default: return null;
        }
    }

    public String mnemonic(String text) {
        int sp = text.indexOf(' ');
        int tab = text.indexOf('\t');
        int end = text.length();
        if (sp >= 0 && sp < end) end = sp;
        if (tab >= 0 && tab < end) end = tab;
        return text.substring(0, end).toLowerCase(Locale.US);
    }

    public String operands(String text) {
        int sp = text.indexOf(' ');
        int tab = text.indexOf('\t');
        int start = -1;
        if (sp >= 0 && (tab < 0 || sp < tab)) start = sp;
        else if (tab >= 0) start = tab;
        return start < 0 ? "" : text.substring(start + 1).trim();
    }

    public String extractBaseReg(String mem) {
        int l = mem.indexOf('[');
        if (l < 0) return null;
        int end = mem.indexOf(',', l + 1);
        if (end < 0) end = mem.indexOf(']', l + 1);
        if (end < 0) return null;
        return mem.substring(l + 1, end).trim();
    }

    public String loadType(String m, String reg) {
        if (m.contains("ldrb") || m.contains("ldurb") || m.contains("ldrsb")) return "uint8_t";
        if (m.contains("ldrh") || m.contains("ldurh") || m.contains("ldrsh")) return "uint16_t";
        if (m.contains("ldrsw")) return "int32_t";
        if (reg != null && (reg.startsWith("w") || reg.startsWith("W"))) return "uint32_t";
        return "uint64_t";
    }
}