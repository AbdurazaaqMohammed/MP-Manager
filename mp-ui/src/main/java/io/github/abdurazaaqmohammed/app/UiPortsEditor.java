package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceLocator.get(); ui files read domain ports here. */
public final class UiPortsEditor {
    private UiPortsEditor() {}
    public static io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataLoader arscDataLoader() { return ServiceLocator.get().arscDataLoader(); }
    public static io.github.abdurazaaqmohammed.domain.editor.arsc.ArscQueryParser arscQueryParser() { return ServiceLocator.get().arscQueryParser(); }
    public static io.github.abdurazaaqmohammed.domain.editor.dex.DexTreeFactory dexTreeFactory() { return ServiceLocator.get().dexTreeFactory(); }
    public static io.github.abdurazaaqmohammed.domain.editor.dex.DexWorkspaceRepository dexWorkspaceRepository() { return ServiceLocator.get().dexWorkspaceRepository(); }
    public static io.github.abdurazaaqmohammed.domain.editor.dex.DexImageRepository dexImageRepository(
            io.github.abdurazaaqmohammed.domain.editor.dex.DexTreePort compilerOwner, java.io.File outputRoot) { return ServiceLocator.get().dexImageRepository(compilerOwner, outputRoot); }
    public static io.github.abdurazaaqmohammed.domain.editor.EditorSessionFactory editorSessionFactory() { return ServiceLocator.get().editorSessionFactory(); }
    public static io.github.abdurazaaqmohammed.domain.editor.text.PagedDocumentFactory pagedDocumentFactory() { return ServiceLocator.get().pagedDocumentFactory(); }
    public static io.github.abdurazaaqmohammed.domain.editor.text.TranslationEntriesStore translationEntriesStore() { return ServiceLocator.get().translationEntriesStore(); }
    public static io.github.abdurazaaqmohammed.domain.editor.hex.HexFileStore hexFileStore() { return ServiceLocator.get().hexFileStore(); }
    public static io.github.abdurazaaqmohammed.domain.editor.hex.HexHistory hexHistory() { return ServiceLocator.get().hexHistory(); }
    public static io.github.abdurazaaqmohammed.domain.editor.DocumentRepository textDocumentRepository(java.nio.file.Path target, java.util.function.Supplier<io.github.abdurazaaqmohammed.util.misc.TextFileEncoding> encoding, java.util.function.BooleanSupplier genBackup, io.github.abdurazaaqmohammed.util.io.TransferControl control) { return ServiceLocator.get().textDocumentRepository(target, encoding, genBackup, control); }
    public static io.github.abdurazaaqmohammed.domain.editor.text.TextSessionRepository textSessionStore(java.io.File sessionDir, String sourceKey) { return ServiceLocator.get().textSessionStore(sessionDir, sourceKey); }
    public static io.github.abdurazaaqmohammed.domain.editor.so.SoHexCodec soHexCodec() { return ServiceLocator.get().soHexCodec(); }
    public static io.github.abdurazaaqmohammed.domain.editor.so.SoNumericRules soNumericRules() { return ServiceLocator.get().soNumericRules(); }
    public static io.github.abdurazaaqmohammed.domain.editor.image.NinePatchRules ninePatchRules() { return ServiceLocator.get().ninePatchRules(); }
    public static io.github.abdurazaaqmohammed.domain.editor.database.CellValueRules cellValueRules() { return ServiceLocator.get().cellValueRules(); }
    public static io.github.abdurazaaqmohammed.domain.editor.organizer.OrganizerRuleValidator organizerRuleValidator() { return ServiceLocator.get().organizerRuleValidator(); }
    public static io.github.abdurazaaqmohammed.domain.editor.organizer.OrganizerConditionMatcher organizerConditionMatcher() { return ServiceLocator.get().organizerConditionMatcher(); }
    public static io.github.abdurazaaqmohammed.domain.editor.bytecode.AccessFlagRules accessFlagRules() { return ServiceLocator.get().accessFlagRules(); }
    public static io.github.abdurazaaqmohammed.domain.editor.bytecode.AnnotationValueRules annotationValueRules() { return ServiceLocator.get().annotationValueRules(); }
    public static io.github.abdurazaaqmohammed.domain.editor.manifest.ManifestRules manifestRules() { return ServiceLocator.get().manifestRules(); }
    public static io.github.abdurazaaqmohammed.domain.editor.theme.ThemeColors themeColors() { return ServiceLocator.get().themeColors(); }
}
