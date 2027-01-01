package io.github.abdurazaaqmohammed.ui.editor.dex.fragment;

import com.android.tools.smali.dexlib2.Opcode;

import java.util.regex.Pattern;

/**
 * Smali syntax corpus and token checks.
 * Extracted from SearchFragment. W-13 pass 1.
 */
final class SmaliSyntaxCorpus {

    private SmaliSyntaxCorpus() {
    }

    private static final String SMALI_SYNTAX_CORPUS = buildSmaliSyntaxCorpus();
    private static final Pattern REGISTER_PATTERN = Pattern.compile("^[vp][0-9]+$");
    private static final Pattern NUMERIC_PATTERN = Pattern.compile("^(?:0x)?[0-9a-f]+[lsdft]?$");

    private static String buildSmaliSyntaxCorpus() {
        StringBuilder sb = new StringBuilder(4096);
        for (Opcode op : Opcode.values()) {
            if (op.name != null) {
                sb.append(op.name.toLowerCase(java.util.Locale.ROOT)).append('\n');
            }
        }
        String[] tokens = {
                ".class", ".super", ".implements", ".source", ".field", ".end field",
                ".method", ".end method", ".registers", ".locals", ".param", ".end param",
                ".prologue", ".epilogue", ".line", ".local", ".end local", ".restart local",
                ".annotation", ".end annotation", ".subannotation", ".end subannotation",
                ".array-data", ".end array-data", ".packed-switch", ".end packed-switch",
                ".sparse-switch", ".end sparse-switch", ".catch", ".catchall", ".enum",
                "public", "private", "protected", "static", "final", "synchronized",
                "volatile", "bridge", "transient", "varargs", "native", "interface",
                "abstract", "strictfp", "synthetic", "annotation", "enum", "constructor",
                "declared-synchronized",
                "build", "runtime", "system",
                "cond_", "goto_", "try_start_", "try_end_", "catch_", "catchall_",
                "pswitch_", "pswitch_data_", "sswitch_", "sswitch_data_", "array_",
                "true", "false", "null", "nan", "infinity", "classes", ".dex",
                "fields", "methods", "annotations"
        };
        for (String token : tokens) {
            sb.append(token).append('\n');
        }
        return sb.toString();
    }

    static boolean isPotentialSmaliSyntaxToken(String query) {
        if (query == null || query.length() < 3) return true;
        String lower = query.toLowerCase(java.util.Locale.ROOT);
        if (SMALI_SYNTAX_CORPUS.contains(lower)) return true;
        return REGISTER_PATTERN.matcher(lower).matches() || NUMERIC_PATTERN.matcher(lower).matches();
    }

    static boolean hasWhitespace(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) return true;
        }
        return false;
    }

    /**
     * The pool pre-filter can only skip a class when the whole query provably occurs
     * inside the dex string pool. The generated smali text also contains characters
     * produced by the writer that never live in the pool, so a query carrying one of
     * them may span a pool string and a generated token (e.g. {@code renameTo(} joins
     * the pooled method name with the generated parameter list). Such queries must be
     * matched against the smali text itself instead of being skipped.
     */
    private static final String NON_POOL_CONTEXT_CHARS = "(){}<>-,. \t\r\n\"'|:\\#";

    static boolean containsNonPoolContextChar(String query) {
        final int n = query.length();
        for (int i = 0; i < n; i++)
            if (NON_POOL_CONTEXT_CHARS.indexOf(query.charAt(i)) >= 0) return true;
        return false;
    }
}