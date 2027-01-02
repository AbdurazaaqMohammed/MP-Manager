# DexPoolPrefilter — 189L  (sha 0ef22a22d0c6)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/editor/dex/fragment/DexPoolPrefilter.java` · 成员 16 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 19-20 | package | `private DexPoolPrefilter(...)` |  |
| 22-22 | package | `final Object POOL_MATCH_CACHE_LOCK(...)` |  |
| 24-24 | package | `final Map<DexBackedDexFile, char[]> POOL_TEXT_CACHE(...)` |  |
| 26-26 | package | `final Map<DexBackedDexFile, DexPoolFingerprint> POOL_FILTER_CACHE(...)` |  |
| 27-27 | package | `final Map<DexBackedDexFile, ConcurrentHashMap<String, Boolean>> POOL_MATCH_CACHE(...)` |  |
| 29-29 | package | `final Set<String> SKIP_REF_FILTER(...)` |  |
| 32-55 | package | `boolean checkDexPool(...)` |  |
| 56-60 | package | `boolean maybeInDexPool(...)` |  |
| 83-83 | package | `private final BitSet bits(...)` |  |
| 84-84 | package | `private final int mask(...)` |  |
| 86-114 | package | ` DexPoolFingerprint(...)` |  |
| 119-135 | package | `boolean maybeContains(...)` | / |
| 138-143 | package | `private static int hashPair(...)` |  |
| 146-157 | package | `static char[] buildPoolText(...)` |  |
| 160-173 | private | `static boolean regionContains(...)` |  |
| 175-188 | private | `static boolean regionMatchesAt(...)` |  |
