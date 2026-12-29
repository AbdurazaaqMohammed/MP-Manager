package io.github.abdurazaaqmohammed.domain.rules;

import java.math.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;

public final class LogInjectorDomainRules {
    public static final LogInjectorDomainRules defaultInstance = new LogInjectorDomainRules();

    private LogInjectorDomainRules() {}

    public String primitiveName(char c) {
        switch (c) {
            case 'I': return "int";
            case 'J': return "long";
            case 'Z': return "boolean";
            case 'B': return "byte";
            case 'C': return "char";
            case 'S': return "short";
            case 'F': return "float";
            case 'D': return "double";
            case 'V': return "void";
            default: return String.valueOf(c);
        }
    }

    public int typeWords(String type) {
        int i = 0;
        while (i < type.length() && type.charAt(i) == '[') i++;
        if (i >= type.length()) return 1;
        if (i > 0) return 1;
        char base = type.charAt(i);
        return base == 'J' || base == 'D' ? 2 : 1;
    }

    public String prettyOwner(String type) {
        if (type.startsWith("L") && type.endsWith(";")) {
            return type.substring(1, type.length() - 1).replace('/', '.');
        }
        return type;
    }
}