package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceBridge.services(); ui files read domain ports here. */
public final class UiPortsFiles {
    private UiPortsFiles() {}
    public static io.github.abdurazaaqmohammed.domain.files.FilesDirPort filesDirs() { return ServiceBridge.services().filesDirs(); }
    public static io.github.abdurazaaqmohammed.domain.files.DirSizeStore dirSizeStore() { return ServiceBridge.services().dirSizeStore(); }
    public static io.github.abdurazaaqmohammed.domain.files.ElevatedDirSizer elevatedDirSizer() { return ServiceBridge.services().elevatedDirSizer(); }
    public static io.github.abdurazaaqmohammed.domain.files.FolderPinsPort folderPins() { return ServiceBridge.services().folderPins(); }
    public static io.github.abdurazaaqmohammed.domain.files.FolderSortPrefsPort folderSortPrefs() { return ServiceBridge.services().folderSortPrefs(); }
    public static io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinRepositoryPort recycleBinRepository() { return ServiceBridge.services().recycleBinRepository(); }
    public static io.github.abdurazaaqmohammed.domain.crypto.CryptoFilePort cryptoFilePort() { return ServiceBridge.services().cryptoFilePort(); }
    public static io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore searchHistoryStore() { return ServiceBridge.services().searchHistoryStore(); }
    public static io.github.abdurazaaqmohammed.domain.system.linux.TerminalHistoryRepository terminalHistoryRepository() { return ServiceBridge.services().terminalHistoryRepository(); }
}
