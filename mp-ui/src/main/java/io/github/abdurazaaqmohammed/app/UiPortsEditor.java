package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceBridge.services(); ui files read domain ports here. */
public final class UiPortsEditor {
    private UiPortsEditor() {}
    public static io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataLoader arscDataLoader() { return ServiceBridge.services().arscDataLoader(); }
    public static io.github.abdurazaaqmohammed.domain.editor.arsc.ArscQueryParser arscQueryParser() { return ServiceBridge.services().arscQueryParser(); }
    public static io.github.abdurazaaqmohammed.domain.editor.dex.DexTreeFactory dexTreeFactory() { return ServiceBridge.services().dexTreeFactory(); }
    public static io.github.abdurazaaqmohammed.domain.editor.dex.DexWorkspaceRepository dexWorkspaceRepository() { return ServiceBridge.services().dexWorkspaceRepository(); }
    public static io.github.abdurazaaqmohammed.domain.editor.DexImageRepository dexImageRepository(
            io.github.abdurazaaqmohammed.domain.editor.dex.DexTreePort compilerOwner, java.io.File outputRoot) { return ServiceBridge.services().dexImageRepository(compilerOwner, outputRoot); }
    public static io.github.abdurazaaqmohammed.domain.editor.EditorSessionFactory editorSessionFactory() { return ServiceBridge.services().editorSessionFactory(); }
    public static io.github.abdurazaaqmohammed.domain.editor.text.PagedDocumentFactory pagedDocumentFactory() { return ServiceBridge.services().pagedDocumentFactory(); }
    public static io.github.abdurazaaqmohammed.domain.editor.text.TranslationEntriesStore translationEntriesStore() { return ServiceBridge.services().translationEntriesStore(); }
    public static io.github.abdurazaaqmohammed.domain.editor.hex.HexFileStore hexFileStore() { return ServiceBridge.services().hexFileStore(); }
    public static io.github.abdurazaaqmohammed.domain.editor.hex.HexHistory hexHistory() { return ServiceBridge.services().hexHistory(); }
    public static io.github.abdurazaaqmohammed.domain.editor.DocumentRepository textDocumentRepository(java.nio.file.Path target, java.util.function.Supplier<io.github.abdurazaaqmohammed.util.misc.TextFileEncoding> encoding, java.util.function.BooleanSupplier genBackup, io.github.abdurazaaqmohammed.util.io.TransferControl control) { return ServiceBridge.services().textDocumentRepository(target, encoding, genBackup, control); }
    public static io.github.abdurazaaqmohammed.domain.editor.text.TextSessionRepository textSessionStore(java.io.File sessionDir, String sourceKey) { return ServiceBridge.services().textSessionStore(sessionDir, sourceKey); }
    public static io.github.abdurazaaqmohammed.domain.editor.so.SoHexCodec soHexCodec() { return ServiceBridge.services().soHexCodec(); }
    public static io.github.abdurazaaqmohammed.domain.editor.so.SoNumericRules soNumericRules() { return ServiceBridge.services().soNumericRules(); }
    public static io.github.abdurazaaqmohammed.domain.editor.image.NinePatchRules ninePatchRules() { return ServiceBridge.services().ninePatchRules(); }
    public static io.github.abdurazaaqmohammed.domain.editor.database.CellValueRules cellValueRules() { return ServiceBridge.services().cellValueRules(); }
    public static io.github.abdurazaaqmohammed.domain.editor.organizer.OrganizerRuleValidator organizerRuleValidator() { return ServiceBridge.services().organizerRuleValidator(); }
    public static io.github.abdurazaaqmohammed.domain.editor.organizer.OrganizerConditionMatcher organizerConditionMatcher() { return ServiceBridge.services().organizerConditionMatcher(); }
    public static io.github.abdurazaaqmohammed.domain.editor.bytecode.AccessFlagRules accessFlagRules() { return ServiceBridge.services().accessFlagRules(); }
    public static io.github.abdurazaaqmohammed.domain.editor.bytecode.AnnotationValueRules annotationValueRules() { return ServiceBridge.services().annotationValueRules(); }
    public static io.github.abdurazaaqmohammed.domain.editor.manifest.ManifestRules manifestRules() { return ServiceBridge.services().manifestRules(); }
    public static io.github.abdurazaaqmohammed.domain.editor.theme.ThemeColors themeColors() { return ServiceBridge.services().themeColors(); }
    public static io.github.abdurazaaqmohammed.domain.editor.dex.ClassExportPort classExport() { return ServiceBridge.services().classExport(); }
}
