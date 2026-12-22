package io.github.abdurazaaqmohammed.re.dart;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Normalizes Dart AOT function names, owner names, and library URIs
 * to match MT Manager SO Editor display and filter rules.
 */
public final class DartNaming {
    private static final Pattern AT_DIGITS = Pattern.compile("@\\d+");
    private static final Pattern TRAILING_ANON = Pattern.compile("<anonymous closure>(?: #\\d+)?$");

    private static final Map<String, String> OWNER_ALIAS = new HashMap<>();

    static {
        OWNER_ALIAS.put("UnmodifiableListBase", "UnmodifiableListMixin");
        OWNER_ALIAS.put("FixedLengthListBase", "FixedLengthListMixin");
        OWNER_ALIAS.put("UnmodifiableMapBase", "_UnmodifiableMapMixin");
        OWNER_ALIAS.put("_AsyncStreamController", "_AsyncStreamControllerDispatch");
        OWNER_ALIAS.put("_SyncStreamController", "_SyncStreamControllerDispatch");
    }

    private DartNaming() {}

    public static String stripAtDigits(String s) {
        if (s == null || s.isEmpty()) return "";
        if (s.indexOf('@') < 0) return s;
        return AT_DIGITS.matcher(s).replaceAll("");
    }

    public static String normalizeGetSet(String s, boolean allowHash) {
        if (s == null || s.length() <= 4) return s == null ? "" : s;
        char c = s.charAt(3);
        if (c == ':' || (allowHash && c == '#')) {
            if (s.startsWith("get")) return s.substring(4);
            if (s.startsWith("set")) return s.substring(4) + "=";
        }
        return s;
    }

    public static String normalizeOwner(String owner) {
        if (owner == null || owner.isEmpty()) return "";
        String o = stripAtDigits(owner);
        if ("::".equals(o)) return "";
        String alias = OWNER_ALIAS.get(o);
        if (alias != null) return alias;
        if (o.contains("&")) {
            if (o.equals("__Map&_HashVMBase&MapMixin")) {
                return "MapBase";
            }
            if (o.startsWith("__ConstMap&") && o.contains("_ImmutableLinkedHashMapMixin")) {
                return "_ImmutableLinkedHashMapMixin";
            }
            if (o.equals("__Set&_HashVMBase&SetMixin") || o.equals("__ConstSet&_HashVMImmutableBase&SetMixin")
                    || o.equals("_SplayTreeSet&_SplayTree&Iterable&SetMixin")) {
                return "SetBase";
            }
            if (o.startsWith("_SplayTreeMap&_SplayTree&MapMixin")) {
                return "MapBase";
            }
            if (o.startsWith("__CastListBase&_CastIterableBase&ListMixin")) {
                return "ListBase";
            }
            int amp = o.lastIndexOf('&');
            if (amp >= 0 && amp + 1 < o.length()) {
                return o.substring(amp + 1);
            }
        }
        return o;
    }

    public static String normalizeDisplay(String owner, String leaf, int kind, String enclosingChain) {
        String rawLeaf = stripAtDigits(leaf != null ? leaf : "");
        if (rawLeaf.startsWith("new ")) rawLeaf = rawLeaf.substring(4);
        String normOwner = normalizeOwner(owner);

        // Extension methods using '|' separator.
        int pipe = rawLeaf.indexOf('|');
        if (pipe >= 0) {
            String prefix = rawLeaf.substring(0, pipe);
            String suffix = normalizeGetSet(rawLeaf.substring(pipe + 1), true);
            if (suffix.endsWith(".")) suffix = suffix.substring(0, suffix.length() - 1);
            String base = prefix + "." + suffix;
            return appendKindSuffix(base, kind);
        }

        String normLeaf = normalizeGetSet(rawLeaf, false);
        if (normLeaf.endsWith(".")) {
            normLeaf = normLeaf.substring(0, normLeaf.length() - 1);
        }

        // Anonymous closure with parent chain.
        if (enclosingChain != null && !enclosingChain.isEmpty()) {
            String chain = stripAtDigits(enclosingChain);
            if (chain.endsWith(".")) chain = chain.substring(0, chain.length() - 1);
            if (!normOwner.isEmpty() && !chain.startsWith(normOwner + ".") && !chain.equals(normOwner)) {
                chain = normOwner + "." + chain;
            }
            return appendKindSuffix(chain + "." + normLeaf, kind);
        }

        if (normOwner.isEmpty()) {
            return appendKindSuffix(normLeaf, kind);
        }
        // Constructor whose leaf starts with owner name (e.g. LineMetrics._).
        if (normLeaf.isEmpty()) {
            return appendKindSuffix(normOwner, kind);
        }
        if (normLeaf.startsWith(normOwner + ".")) {
            return appendKindSuffix(normLeaf, kind);
        }
        return appendKindSuffix(normOwner + "." + normLeaf, kind);
    }

    private static String appendKindSuffix(String base, int kind) {
        // Dart Function::Kind: 3 = kImplicitClosureFunction (tear-off), 10 = kMethodExtractor.
        if (kind == 2) {
            return base + " [tear-off]";
        }
        if (kind == 10) {
            return base + " [tear-off-extractor]";
        }
        return base;
    }

    /**
     * Exact anonymous closure filter predicate matching MT Manager.
     */
    public static boolean isAnonymousClosure(String name) {
        if (name == null || name.isEmpty()) return false;
        int dot = name.lastIndexOf('.');
        String tail = (dot >= 0) ? name.substring(dot + 1) : name;
        if (!tail.startsWith("<anonymous closure>")) return false;
        if (tail.length() == "<anonymous closure>".length()) return true;
        String rest = tail.substring("<anonymous closure>".length());
        if (!rest.startsWith(" #") || rest.length() <= 2) return false;
        for (int i = 2; i < rest.length(); i++) {
            char c = rest.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    public static String unnamedDisplayName(long va) {
        return "sub_" + Long.toHexString(va);
    }
}
