package io.github.abdurazaaqmohammed.domain.perf;

public final class VarNameRules {

    public static final VarNameRules defaultInstance = new VarNameRules();

    private VarNameRules() {
    }

    public boolean isValidVarName(String name) {
        if (name.isEmpty() || Character.isDigit(name.charAt(0))) return false;
        for (int k = 0; k < name.length(); k++) {
            char c = name.charAt(k);
            if (!Character.isLetterOrDigit(c) && c != '_') return false;
        }
        return true;
    }

    public boolean isAllDigits(String s) {
        if (s.isEmpty()) return false;
        for (int k = 0; k < s.length(); k++) if (!Character.isDigit(s.charAt(k))) return false;
        return true;
    }
}
