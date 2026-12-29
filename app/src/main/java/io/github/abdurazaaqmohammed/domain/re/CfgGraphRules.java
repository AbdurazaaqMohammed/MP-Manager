package io.github.abdurazaaqmohammed.domain.re;

import java.util.Locale;

public final class CfgGraphRules {
    public static final CfgGraphRules defaultInstance = new CfgGraphRules();

    private CfgGraphRules() {}

    public boolean isReturn(String mnemonic, String text) {
        if (mnemonic.startsWith("ret")) return true;
        if ("bx".equals(mnemonic)) {
            String low = text == null ? "" : text.toLowerCase(Locale.ROOT);
            return low.contains("lr") || low.contains("x30");
        }
        if ("br".equals(mnemonic)) {
            String low = text == null ? "" : text.toLowerCase(Locale.ROOT);
            return low.contains("x30");
        }
        return "hlt".equals(mnemonic) || "ud2".equals(mnemonic) || "trap".equals(mnemonic);
    }

    public String normalizeReg(String reg) {
        if (reg == null) return "";
        String low = reg.toLowerCase(Locale.ROOT);
        if (low.length() > 1 && (low.charAt(0) == 'x' || low.charAt(0) == 'w')) {
            return low.substring(1);
        }
        return low;
    }
}