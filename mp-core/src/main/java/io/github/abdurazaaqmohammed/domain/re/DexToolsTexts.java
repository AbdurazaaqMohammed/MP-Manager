package io.github.abdurazaaqmohammed.domain.re;

/**
 * Display text for the dex tools menus, progress and feedback. The composition
 * root resolves the values from the app string resources; the re layer never
 * reads resources. Format fields keep the raw pattern; use sites apply
 * String.format.
 */
public record DexToolsTexts(String arscEditorPlus, String arscEditor,
                            String translationMode, String querierTitle,
                            String openWith, String dexEditorPlus,
                            String repairDex, String dexProperties,
                            String dexToSmali, String dexToJava,
                            String dexReplaceStrings, String dexDecryptStrings,
                            String dexMerge, String dexBrowser,
                            String noFilesFound, String loading,
                            String extracting, String opCancelled,
                            String fileNoLongerAvailable, String repairedTo,
                            String dexNotDex, String smaliSavedTo,
                            String foNeedDex, String dexNeedTwoToMerge,
                            String foMergedN) {
}
