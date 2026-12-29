package io.github.abdurazaaqmohammed.domain.rules;

import java.math.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;

public final class Arm64AssemblerDomainRules {
    public static final Arm64AssemblerDomainRules defaultInstance = new Arm64AssemblerDomainRules();

    private Arm64AssemblerDomainRules() {}

    public boolean isRegisterToken(String token) {
        if (token == null) return false;
        String t = token.trim().toLowerCase(Locale.ROOT);
        switch (t) {
            case "sp": case "wsp": case "xzr": case "wzr":
            case "fp": case "lr": case "xfp": case "xlr":
            case "xsp": case "xthr": case "xpp": case "xdt":
            case "xheap": case "xnull":
                return true;
            default:
                break;
        }
        if (t.length() < 2 || (t.charAt(0) != 'x' && t.charAt(0) != 'w')) return false;
        String num = t.substring(1);
        if (!num.matches("\\d{1,2}")) return false;
        int value = Integer.parseInt(num);
        return value >= 0 && value <= 30;
    }

    public int logicalRegBase(String mnemonic, boolean w) {
        int base = w ? 0x0A000000 : 0x8A000000;
        int opc;
        int invert = 0;
        switch (mnemonic) {
            case "and": opc = 0; break;
            case "bic": opc = 0; invert = 1; break;
            case "orr": opc = 1; break;
            case "orn": opc = 1; invert = 1; break;
            case "eor": opc = 2; break;
            case "eon": opc = 2; invert = 1; break;
            case "ands": opc = 3; break;
            case "bics": opc = 3; invert = 1; break;
            default: opc = 0; break;
        }
        return base | (opc << 29) | (invert << 21);
    }

    public boolean isLoadStoreMnemonic(String mnemonic) {
        switch (mnemonic) {
            case "ldr": case "str": case "ldrb": case "strb":
            case "ldrh": case "strh": case "ldrsb": case "ldrsh": case "ldrsw":
            case "ldur": case "stur": case "ldurb": case "sturb":
            case "ldurh": case "sturh": case "ldursb": case "ldursh":
            case "ldursw": case "ldtr": case "sttr": case "ldtrb": case "sttrb":
            case "ldtrh": case "sttrh": case "ldtrsb": case "ldtrsh":
            case "ldtrsw": case "prfm": case "prfum":
                return true;
            default:
                return false;
        }
    }

    public String stripComment(String line) {
        boolean inQuote = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') inQuote = !inQuote;
            if (inQuote) continue;
            if (c == ';') return line.substring(0, i);
            if (c == '/' && i + 1 < line.length() && line.charAt(i + 1) == '/') {
                return line.substring(0, i);
            }
        }
        return line;
    }

    public boolean isRawHex(String line) {
        String t = line.trim();
        if (t.startsWith("0x") || t.startsWith("0X")) t = t.substring(2);
        if (t.isEmpty()) return false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (Character.isWhitespace(c)) continue;
            if (Character.digit(c, 16) < 0) return false;
        }
        String clean = t.replaceAll("\\s+", "");
        return clean.length() >= 2 && clean.length() % 2 == 0;
    }

    public boolean isExtendToken(String token) {
        if (token == null) return false;
        String low = token.trim().toLowerCase(Locale.ROOT);
        String[] parts = low.split("\\s+", 2);
        switch (parts[0]) {
            case "uxtb": case "uxth": case "uxtw": case "uxtx":
            case "sxtb": case "sxth": case "sxtw": case "sxtx":
                return true;
            default:
                return false;
        }
    }

    public long rotateRightWidth(long value, int amount, int width) {
        if (width == 64) {
            if (amount == 0) return value;
            return (value >>> amount) | (value << (64 - amount));
        }
        long mask = (1L << width) - 1;
        value &= mask;
        int a = amount % width;
        if (a == 0) return value;
        return ((value >>> a) | (value << (width - a))) & mask;
    }

    public boolean isCondBranchMnemonic(String mnemonic) {
        if (mnemonic.length() != 3 || mnemonic.charAt(0) != 'b') return false;
        String cond = mnemonic.substring(1);
        return cond.equals("eq") || cond.equals("ne") || cond.equals("cs")
                || cond.equals("hs") || cond.equals("cc") || cond.equals("lo")
                || cond.equals("mi") || cond.equals("pl") || cond.equals("vs")
                || cond.equals("vc") || cond.equals("hi") || cond.equals("ls")
                || cond.equals("ge") || cond.equals("lt") || cond.equals("gt")
                || cond.equals("le") || cond.equals("al") || cond.equals("nv");
    }
}
