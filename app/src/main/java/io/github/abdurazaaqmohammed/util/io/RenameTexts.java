package io.github.abdurazaaqmohammed.util.io;

/**
 * Display text for the rename dialogs, progress and feedback. The composition
 * root resolves the values from the app string resources; the util layer
 * never reads resources. Format fields keep the raw pattern; use sites apply
 * String.format. Util-local by layering: util must not import domain.
 */
public record RenameTexts(String renameNoFilesSelected, String renameNumItems,
                          String preview, String rename,
                          String renamePreview, String invalidNames,
                          String noFilesNeedRenaming, String renaming,
                          String renameFailed, String cancelled,
                          String signingCard, String signing,
                          String archiveStagedNotice, String invalidRegexAtIndex,
                          String invalidRegex, String batchReplaceInvalidReplacement,
                          String renameTakenTitle, String renameTakenMsg,
                          String swapNames, String batchRenameReorderItem,
                          String pluginMoveUp, String pluginMoveDown,
                          String renameFailedGeneric,
                          String errorX, String xUnchanged,
                          String newNameFmt) {
}
