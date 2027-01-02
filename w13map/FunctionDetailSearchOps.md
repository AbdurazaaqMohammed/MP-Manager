# FunctionDetailSearchOps — 402L  (sha a65cf30e047f)

来源: `mp-ui/src/main/java/io/github/abdurazaaqmohammed/ui/viewer/elf/FunctionDetailSearchOps.java` · 成员 40 个 · 地图由 w13-map.py 生成,随 commit 更新,勿手改

| 行 | 可见性 | 签名 | javadoc 首行 |
|---|---|---|---|
| 36-36 | package | `final TextView addr(...)` |  |
| 37-37 | package | `final TextView asm(...)` |  |
| 38-38 | package | `final String addrText(...)` |  |
| 39-39 | package | `final String displayText(...)` |  |
| 41-46 | package | ` InsnRowRefs(...)` |  |
| 49-49 | package | `FunctionSearchBar searchBar(...)` |  |
| 50-50 | private | `Runnable pendingSearch(...)` |  |
| 51-51 | private | `MtHexGridView hexGridView(...)` |  |
| 52-52 | private | `long hexWindowBase(...)` |  |
| 53-53 | private | `byte[] hexWindowData(...)` |  |
| 54-54 | private | `int hexWindowLength(...)` |  |
| 55-55 | private | `long[] hexMatchStarts(...)` |  |
| 56-56 | private | `int hexMatchLength(...)` |  |
| 57-57 | private | `int[] disasmMatches(...)` |  |
| 58-58 | private | `final Set<Long> disasmMatchVas(...)` |  |
| 59-59 | private | `int searchCurrent(...)` |  |
| 60-60 | private | `long hexCurrentStart(...)` |  |
| 61-61 | private | `long disasmCurrentVa(...)` |  |
| 64-83 | package | `FunctionSearchBar createBar(...)` |  |
| 86-91 | package | `void noteHexWindow(...)` |  |
| 94-99 | package | `void onRenderStart(...)` |  |
| 102-107 | package | `void destroy(...)` |  |
| 109-117 | package | `void scheduleSearch(...)` |  |
| 119-123 | package | `void resetSearchNavigation(...)` |  |
| 125-136 | package | `void updateSearchBarVisibility(...)` |  |
| 138-152 | private | `void clearSearchResults(...)` |  |
| 154-172 | private | `void updateSearchStatus(...)` |  |
| 174-189 | package | `void performSearch(...)` |  |
| 191-228 | private | `void performHexSearch(...)` |  |
| 230-261 | private | `void performDisasmSearch(...)` |  |
| 263-305 | private | `void navigateSearch(...)` |  |
| 307-311 | package | `FunctionInsnDisplay.Result buildInsnDisplay(...)` |  |
| 313-315 | private | `static io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeInspectPort port(...)` |  |
| 317-330 | package | `SpannableStringBuilder styleInsnText(...)` |  |
| 332-343 | package | `CharSequence styleAddrText(...)` |  |
| 345-355 | private | `void refreshDisasmSearchVisuals(...)` |  |
| 357-370 | package | `void applyInsnRowBackground(...)` |  |
| 372-374 | private | `static int resolveColor(...)` |  |
| 376-387 | package | `void smoothScrollToView(...)` |  |
| 389-400 | private | `void smoothScrollToHexOffset(...)` |  |
