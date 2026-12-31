package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceLocator.get(); ui files read domain ports here. */
public final class UiPortsFiles {
    private UiPortsFiles() {}
    public static io.github.abdurazaaqmohammed.domain.files.FilesDirPort filesDirs() { return ServiceLocator.get().filesDirs(); }
    public static io.github.abdurazaaqmohammed.domain.files.DirSizeStore dirSizeStore() { return ServiceLocator.get().dirSizeStore(); }
    public static io.github.abdurazaaqmohammed.domain.files.ElevatedDirSizer elevatedDirSizer() { return ServiceLocator.get().elevatedDirSizer(); }
    public static io.github.abdurazaaqmohammed.domain.files.FolderPinsPort folderPins() { return ServiceLocator.get().folderPins(); }
    public static io.github.abdurazaaqmohammed.domain.files.FolderSortPrefsPort folderSortPrefs() { return ServiceLocator.get().folderSortPrefs(); }
    public static io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinRepositoryPort recycleBinRepository() { return ServiceLocator.get().recycleBinRepository(); }
    public static io.github.abdurazaaqmohammed.domain.crypto.CryptoFilePort cryptoFilePort() { return ServiceLocator.get().cryptoFilePort(); }
    public static io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore searchHistoryStore() { return ServiceLocator.get().searchHistoryStore(); }
    public static io.github.abdurazaaqmohammed.domain.system.linux.TerminalHistoryRepository terminalHistoryRepository() { return ServiceLocator.get().terminalHistoryRepository(); }
}
