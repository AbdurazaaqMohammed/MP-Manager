package io.github.abdurazaaqmohammed.ui.editor.dex.fragment;

import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;

import java.util.BitSet;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Satellite of SearchFragment: conservative DEX string-pool pre-filter with its caches.
 * Bodies moved byte-identical; caches and checkDexPool widened to package-visible statics.
 */
final class DexPoolPrefilter {

    private DexPoolPrefilter() {
    }

    static final Object POOL_MATCH_CACHE_LOCK = new Object();
    /** Lazily materialised pool text: only built when the cheap fingerprint says "maybe". */
    static final Map<DexBackedDexFile, char[]> POOL_TEXT_CACHE = new java.util.WeakHashMap<>();
    /** Per-dex fingerprint of the string pool, used as an O(1) conservative pre-filter. */
    static final Map<DexBackedDexFile, DexPoolFingerprint> POOL_FILTER_CACHE = new java.util.WeakHashMap<>();
    static final Map<DexBackedDexFile, ConcurrentHashMap<String, Boolean>> POOL_MATCH_CACHE = new java.util.WeakHashMap<>();

    static final Set<String> SKIP_REF_FILTER = Collections.unmodifiableSet(new HashSet<>(0));


    static boolean checkDexPool(DexBackedDexFile dex, String query, boolean matchCase) {
        ConcurrentHashMap<String, Boolean> matchCache;
        synchronized (POOL_MATCH_CACHE_LOCK) {
            matchCache = POOL_MATCH_CACHE.computeIfAbsent(dex, k -> new ConcurrentHashMap<>());
        }
        String key = matchCase + "\u0000" + query;
        Boolean cached = matchCache.get(key);
        if (cached != null) return cached;

        // Step 1 (cheap): fingerprint the dex string pool once and test |query| bits.
        // A clear bit means the query provably cannot occur inside the pool text, so the
        // class can be skipped without ever materialising or scanning the pool blob.
        boolean found = maybeInDexPool(dex, query, matchCase);

        // Step 2 (exact): only when the filter says "maybe" do we build the concatenated
        // pool text (lazily, once per dex) and verify exactly.
        if (found) {
            char[] text; synchronized (POOL_MATCH_CACHE_LOCK) { text = POOL_TEXT_CACHE.get(dex); }
            if (text == null) { text = DexPoolFingerprint.buildPoolText(dex); synchronized (POOL_MATCH_CACHE_LOCK) { POOL_TEXT_CACHE.putIfAbsent(dex, text); } }
            found = regionContains(text, query, matchCase);
        }
        if (matchCache.size() >= 512) matchCache.clear();
        matchCache.put(key, found); return found;
    }
    static boolean maybeInDexPool(DexBackedDexFile dex, String query, boolean matchCase) {
        DexPoolFingerprint fp; synchronized (POOL_MATCH_CACHE_LOCK) { fp = POOL_FILTER_CACHE.get(dex); }
        if (fp == null) { fp = new DexPoolFingerprint(dex); synchronized (POOL_MATCH_CACHE_LOCK) { POOL_FILTER_CACHE.putIfAbsent(dex, fp); } }
        return fp.maybeContains(query, matchCase);
    }

    /**
     * A compact, conservative fingerprint of a DEX string pool.
     * <p>
     * For every string in the pool it records the adjacent character pairs (bigrams) that occur
     * inside it. A query can only be a substring of the concatenated pool text if all of its
     * bigrams occur inside some pooled string, so a missing bigram proves the query is absent.
     * <p>
     * This may produce false positives (never false negatives); those are resolved by the exact
     * {@link #regionContains(char[], String, boolean)} verification.
     * <p>
     * Memory is O(pool size) bits (~8-32 KB for a typical APK) instead of the multi-megabyte
     * {@code char[]} blob built by the old implementation, and building it is a single linear
     * pass over the pool with no intermediate StringBuilder/String/char[] copies.
     * <p>
     * Case-insensitivity is handled safely by storing, for each bigram, the hash of its
     * lowercased and uppercased forms as well, and accepting a query bigram if any of those
     * forms is present. That is a superset of every comparison
     * {@link #regionMatchesAt(char[], int, String, boolean)} can accept, so the filter stays
     * conservative. A case-sensitive query only tests the exact form.
     */
    private static final class DexPoolFingerprint {
        private final BitSet bits;
        private final int mask;

        DexPoolFingerprint(DexBackedDexFile dex) {
            List<String> pool = dex.getStringSection();
            int count = pool.size();

            // Size the filter so even a string-heavy dex keeps a low collision rate,
            // but never exceed 2^21 bits (256 KB) per dex.
            long target = Math.min(1L << 21, Math.max(1L << 16, (long) count * 64L));
            int bitsCount = 1 << 16;
            while (bitsCount < target) bitsCount <<= 1;

            BitSet set = new BitSet(bitsCount);
            int m = bitsCount - 1;

            for (int i = 0; i < count; i++) {
                String s = pool.get(i);
                if (s == null) continue;
                int len = s.length();
                for (int j = 0; j + 1 < len; j++) {
                    char a = s.charAt(j), b = s.charAt(j + 1);
                    set.set(hashPair(a, b) & m);
                    char la = Character.toLowerCase(a), lb = Character.toLowerCase(b);
                    if (la != a || lb != b) set.set(hashPair(la, lb) & m);
                    char ua = Character.toUpperCase(a), ub = Character.toUpperCase(b);
                    if (ua != a || ub != b) set.set(hashPair(ua, ub) & m);
                }
            }
            this.bits = set;
            this.mask = m;
        }

        /**
         * @return false only when the query is provably absent from this dex's string pool.
         */
        boolean maybeContains(String query, boolean matchCase) {
            int len = query.length();
            if (len < 2) return true; // a single char carries no bigram information
            // A query containing '\n' can match across the '\n' separators of the concatenated
            // pool text, which the per-string fingerprint cannot see. Fall back to the exact
            // scan for those (they were also exact-scanned before, so behaviour is unchanged).
            if (query.indexOf('\n') >= 0) return true;
            for (int j = 0; j + 1 < len; j++) {
                char a = query.charAt(j), b = query.charAt(j + 1);
                if (bits.get(hashPair(a, b) & mask)) continue;
                if (matchCase) return false;
                if (bits.get(hashPair(Character.toLowerCase(a), Character.toLowerCase(b)) & mask)) continue;
                if (bits.get(hashPair(Character.toUpperCase(a), Character.toUpperCase(b)) & mask)) continue;
                return false;
            }
            return true;
        }

        /** FNV-1a over a character pair, with a final avalanche mix for bit distribution. */
        private static int hashPair(char a, char b) {
            int h = 0x811C9DC5;
            h = (h ^ a) * 0x01000193;
            h = (h ^ b) * 0x01000193;
            return h ^ (h >>> 15);
        }

        /** Original pool-text builder, now only reached on the exact-verification path. */
        static char[] buildPoolText(DexBackedDexFile dex) {
            List<String> pool = dex.getStringSection();
            int count = pool.size();
            StringBuilder sb = new StringBuilder(Math.max(1024, count * 32));
            for (int i = 0; i < count; i++) {
                String s = pool.get(i);
                if (s != null) {
                    sb.append(s).append('\n');
                }
            }
            return sb.toString().toCharArray();
        }
    }

    private static boolean regionContains(char[] text, String query, boolean matchCase) {
        int len = query.length();
        int limit = text.length - len;
        if (limit < 0) return false;
        char first = query.charAt(0);
        char firstLower = Character.toLowerCase(first);
        char firstUpper = Character.toUpperCase(first);
        for (int i = 0; i <= limit; i++) {
            char c = text[i];
            if (c != first && c != firstLower && c != firstUpper) continue;
            if (regionMatchesAt(text, i, query, matchCase)) return true;
        }
        return false;
    }

    private static boolean regionMatchesAt(char[] text, int offset, String query, boolean matchCase) {
        int len = query.length();
        for (int j = 0; j < len; j++) {
            char a = text[offset + j];
            char b = query.charAt(j);
            if (a != b) {
                if (matchCase) return false;
                if (Character.toLowerCase(a) != Character.toLowerCase(b) && Character.toUpperCase(a) != Character.toUpperCase(b)) {
                    return false;
                }
            }
        }
        return true;
    }
}
