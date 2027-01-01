package io.github.abdurazaaqmohammed.app;
import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import io.github.abdurazaaqmohammed.data.editor.SearchHistoryStoreAdapter;
import io.github.abdurazaaqmohammed.data.editor.dex.ClassTreeDexImageRepository;
import io.github.abdurazaaqmohammed.data.editor.dex.DexImageCompiler;
import io.github.abdurazaaqmohammed.data.editor.dex.DexWorkspaceStoreAdapter;
import io.github.abdurazaaqmohammed.data.editor.dex.RootedDexWorkspaceLayout;
import io.github.abdurazaaqmohammed.data.editor.hex.HexFileStoreAdapter;
import io.github.abdurazaaqmohammed.data.editor.text.TextFileDocumentRepository;
import io.github.abdurazaaqmohammed.data.editor.text.TextSessionStoreAdapter;
import io.github.abdurazaaqmohammed.data.prefs.SearchHistoryHelper;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.domain.editor.DexImageRepository;
import io.github.abdurazaaqmohammed.domain.editor.DocumentRepository;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexWorkspaceRepository;
import io.github.abdurazaaqmohammed.domain.editor.hex.HexFileStore;
import io.github.abdurazaaqmohammed.domain.editor.text.TextSessionRepository;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexTreePort;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;
import io.github.abdurazaaqmohammed.domain.reader.rules.QuoteMarkupRules;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderDisplayRules;
/**
 * Minimal service locator (convention only, no DI framework per user choice).
 * Features fetch repositories here instead of `new`-ing utils everywhere.
 * Backed by existing utils classes until data/repo/* facades land.
 */
public final class ServiceLocator implements io.github.abdurazaaqmohammed.app.AppServices {

    private static volatile ServiceLocator instance;
    private final Context appContext;
    private volatile DexWorkspaceRepository dexWorkspaceRepository;
    private volatile SearchHistoryStore searchHistoryStore;
    private volatile DexImageRepository dexImageRepository;
    private volatile DexTreePort dexImageCompilerOwner;
    private volatile File dexImageOutputRoot;
    private volatile File textSessionDir;
    private volatile String textSessionSourceKey;
    private volatile TextSessionRepository textSessionStore;
    private volatile io.github.abdurazaaqmohammed.domain.apk.tools.ApkPackageSourcePort apkPackageSource;
    private volatile io.github.abdurazaaqmohammed.domain.apk.PermissionSourcePort permissionSource;

    private ServiceLocator(Context context) {
        this.appContext = context.getApplicationContext();
    }
    public static ServiceLocator init(Context context) {
        if (instance == null) {
            synchronized (ServiceLocator.class) {
                if (instance == null) instance = new ServiceLocator(context);
            }
        }
        io.github.abdurazaaqmohammed.util.misc.ErrorUtil.setModeLabelSupplier(() -> io.github.abdurazaaqmohammed.data.prefs.WorkingModePrefs.get(context).label);
        io.github.abdurazaaqmohammed.app.RbTextBindings.bind(context);
        io.github.abdurazaaqmohammed.app.RbTextBindingsT2.bind(context);
        io.github.abdurazaaqmohammed.app.FeaturePortsBindings.bind();
        return instance;
    }
    public static ServiceLocator get() {
        if (instance == null) throw new IllegalStateException("ServiceLocator.init() not called");
        return instance;
    }

    private final io.github.abdurazaaqmohammed.domain.editor.dex.ClassExportPort classExport = new io.github.abdurazaaqmohammed.data.editor.dex.ClassExportFileAdapter();
    public io.github.abdurazaaqmohammed.domain.editor.dex.ClassExportPort classExport() { return classExport; }
    public Context appContext() { return appContext; }
    public io.github.abdurazaaqmohammed.domain.settings.InstalledExtraPacks installedExtraPacks() { return new io.github.abdurazaaqmohammed.data.settings.InstalledExtraPacksFileAdapter(() -> io.github.abdurazaaqmohammed.feature.reader.DjvuPack.libdjvuFile(appContext).getParentFile(), () -> io.github.abdurazaaqmohammed.util.misc.AddonsDir.migrateDir(appContext, "native-re", new java.io.File(appContext.getNoBackupFilesDir(), "native-re")), io.github.abdurazaaqmohammed.feature.reader.DjvuPack.LIBDJVU_NAME, io.github.abdurazaaqmohammed.feature.reader.DjvuPack.JNI_NAME); }
    public io.github.abdurazaaqmohammed.domain.editor.text.TranslationEntriesStore translationEntriesStore() { return new io.github.abdurazaaqmohammed.data.editor.text.TranslationEntriesStoreAdapter(appContext.getContentResolver()); }
    public io.github.abdurazaaqmohammed.domain.system.linux.TerminalHistoryRepository terminalHistoryRepository() { return new io.github.abdurazaaqmohammed.data.system.linux.TerminalHistoryFileAdapter(appContext.getFilesDir()); }
    /** Icon style preference read at composition root; avoids ui -> data.prefs edges. */
    public String fileIconStyle() { return io.github.abdurazaaqmohammed.data.prefs.UiPrefs.fileIconStyle(appContext); }
    /** Tight-button font size preference read at composition root. */
    public boolean smallerFontInTightButtons() { return UiPrefs.smallerFontInTightButtons(appContext); }

    /** Signing keys directory resolved at composition root. */
    public java.io.File keysDir() { return UiPrefs.keysDir(appContext); }

    /** App-private dir roots resolved at the composition root. */
    public io.github.abdurazaaqmohammed.domain.files.FilesDirPort filesDirs() {
        return new io.github.abdurazaaqmohammed.data.files.FilesDirPortImpl(appContext);
    }

    /** Backup preference read at composition root. */
    public boolean genBackup() { return UiPrefs.genBackup(appContext); }

    /** Minimized-processes left-menu preference read at composition root. */
    public boolean minimizedProcessesInLeftMenu() { return UiPrefs.isMinimizedProcessesInLeftMenu(appContext); }

    /** Minimized-processes individual-rows preference read at composition root. */
    public boolean minimizedProcessesIndividual() { return UiPrefs.isMinimizedProcessesIndividual(appContext); }

    /** User app-data directory resolved at composition root. */
    public String appPathDir() { return UiPrefs.appPathDir(appContext, UiPrefs.defaultAppDir()); }

    /** Date formatting preference read at composition root. */
    public String formatDate(String pattern, long millis) { return UiPrefs.formatDate(pattern, millis); }

    /** ARSC data loader port; backed by the registered ARSC engine loader. */
    public io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataLoader arscDataLoader() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().arscDataLoader();
    }

    /** Lazy editor workspace store. The adapter is stateless and thread-safe. */
    public DexWorkspaceRepository dexWorkspaceRepository() {
        DexWorkspaceRepository repository = dexWorkspaceRepository;
        if (repository == null) {
            synchronized (this) {
                repository = dexWorkspaceRepository;
                if (repository == null) {
                    repository = new DexWorkspaceStoreAdapter();
                    dexWorkspaceRepository = repository;
                }
            }
        }
        return repository;
    }

    /** Factory for one hex undo history per editor instance. */
    public io.github.abdurazaaqmohammed.domain.editor.hex.HexHistory hexHistory() {
        return new io.github.abdurazaaqmohammed.ui.editor.hex.HexUndoHistory();
    }

    /** Lazy editor search history store. The adapter is stateless and thread-safe. */
    public SearchHistoryStore searchHistoryStore() {
        SearchHistoryStore store = searchHistoryStore;
        if (store == null) {
            synchronized (this) {
                store = searchHistoryStore;
                if (store == null) {
                    store = new SearchHistoryStoreAdapter(new SearchHistoryStoreAdapter.Ops() {
                        @Override public List<SearchHistoryHelper.Item> load(String key) { return SearchHistoryHelper.load(appContext, key); }
                        @Override public void save(String key, List<SearchHistoryHelper.Item> items) { SearchHistoryHelper.save(appContext, key, items); }
                        @Override public void push(String key, String query) { SearchHistoryHelper.push(appContext, key, query); }
                        @Override public String lastQuery(String key) { return SearchHistoryHelper.lastQuery(appContext, key); }
                    });
                    searchHistoryStore = store;
                }
            }
        }
        return store;
    }

    /**
     * Lazy editor DEX image repository. The layout root is supplied by
     * the caller from the original input parent; the factory never pins
     * an output root. A changed ClassTree rebinding swaps the compiler;
     * a changed root swaps the layout. No cache beyond the last binding.
     */
    public DexImageRepository dexImageRepository(DexTreePort compilerOwner, File outputRoot) {
        DexImageRepository repository = dexImageRepository;
        if (repository == null || dexImageCompilerOwner != compilerOwner
                || !Objects.equals(dexImageOutputRoot, outputRoot)) {
            synchronized (this) {
                repository = dexImageRepository;
                if (repository == null || dexImageCompilerOwner != compilerOwner
                        || !Objects.equals(dexImageOutputRoot, outputRoot)) {
                    repository = new ClassTreeDexImageRepository( compilerFor(compilerOwner), new RootedDexWorkspaceLayout(outputRoot));
                    dexImageCompilerOwner = compilerOwner;
                    dexImageOutputRoot = outputRoot;
                    dexImageRepository = repository;
                }
            }
        }
        return repository;
    }

    /**
     * Creates a plain text document repository for one target file.
     * Callers run saves on a background executor. Callers keep elevated fallbacks.
     */
    public DocumentRepository textDocumentRepository(Path target, Supplier<TextFileEncoding> encoding, BooleanSupplier genBackup, TransferControl control) {
        return new TextFileDocumentRepository(target, encoding, genBackup, control, null);
    }
    public io.github.abdurazaaqmohammed.domain.editor.text.PagedDocumentFactory pagedDocumentFactory() {
        return new io.github.abdurazaaqmohammed.domain.editor.text.PagedDocumentFactoryImpl();
    }

    /** Factory for hex file storage. Callers run saves on a background executor. */
    public HexFileStore hexFileStore() {
        return new HexFileStoreAdapter(this::genBackup, new HexFileStoreAdapter.Ops() {
            @Override
            public boolean fileOpsOn() {
                return PrivilegeManager.Files.fileOpsOn(appContext);
            }

            @Override
            public boolean exists(String path) {
                return PrivilegeManager.Files.exists(appContext, path);
            }

            @Override public void copyFile(String src, String dest) throws IOException { PrivilegeManager.Files.copyFile(appContext, src, dest, true); }

            @Override public void preserveTime(String src, String dest) { PrivilegeManager.Files.preserveTime(appContext, src, dest); }

            @Override
            public void writeBack(File staged, String originalAbsPath) throws IOException {
                PrivilegeManager.Staging.writeBack(appContext, staged, originalAbsPath);
            }

            @Override public boolean stagingNeedsWriteConfirm(String path) { return PrivilegeManager.Staging.needsWriteConfirm(path); }

            @Override
            public String atomicSaveFailedMessage() {
                return appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.hex_atomic_save_failed);
            }
        });
    }

    /**
     * Returns the text session store for one directory and source key.
     * One cached adapter per binding keeps FIFO order and reuses one worker.
     */
    public TextSessionRepository textSessionStore(File sessionDir, String sourceKey) {
        TextSessionRepository store = textSessionStore;
        if (store == null || !Objects.equals(textSessionDir, sessionDir)
                || !Objects.equals(textSessionSourceKey, sourceKey)) {
            synchronized (this) {
                store = textSessionStore;
                if (store == null || !Objects.equals(textSessionDir, sessionDir)
                        || !Objects.equals(textSessionSourceKey, sourceKey)) {
                    store = new TextSessionStoreAdapter(sessionDir, sourceKey);
                    textSessionDir = sessionDir;
                    textSessionSourceKey = sourceKey;
                    textSessionStore = store;
                }
            }
        }
        return store;
    }

    /** Compiler seam backed by the ClassTree compileDexImage generation check. */
    private static DexImageCompiler compilerFor(final DexTreePort tree) {
        return snapshot -> tree.compileDexImage(snapshot.dexFileName(), snapshot.generationSnapshot());
    }

    /** Stateless domain rule services: UI depends only on the interface. */
    public io.github.abdurazaaqmohammed.domain.editor.bytecode.AccessFlagRules accessFlagRules() {
        return new io.github.abdurazaaqmohammed.domain.editor.bytecode.AccessFlagRulesImpl();
    }
    public io.github.abdurazaaqmohammed.domain.editor.bytecode.AnnotationValueRules annotationValueRules() {
        return new io.github.abdurazaaqmohammed.domain.editor.bytecode.AnnotationValueRulesImpl();
    }
    public io.github.abdurazaaqmohammed.domain.editor.manifest.ManifestRules manifestRules() {
        return new io.github.abdurazaaqmohammed.domain.editor.manifest.ManifestRulesImpl();
    }
    public io.github.abdurazaaqmohammed.domain.editor.database.CellValueRules cellValueRules() {
        return new io.github.abdurazaaqmohammed.domain.editor.database.CellValueRulesImpl();
    }
    public io.github.abdurazaaqmohammed.domain.editor.organizer.OrganizerRuleValidator organizerRuleValidator() {
        return new io.github.abdurazaaqmohammed.domain.editor.organizer.OrganizerRuleValidatorImpl();
    }
    public io.github.abdurazaaqmohammed.domain.editor.organizer.OrganizerConditionMatcher organizerConditionMatcher() {
        return new io.github.abdurazaaqmohammed.domain.editor.organizer.OrganizerConditionMatcherImpl();
    }
    public io.github.abdurazaaqmohammed.domain.editor.image.NinePatchRules ninePatchRules() {
        return new io.github.abdurazaaqmohammed.domain.editor.image.NinePatchRulesImpl();
    }
    public io.github.abdurazaaqmohammed.domain.editor.theme.ThemeColors themeColors() {
        return new io.github.abdurazaaqmohammed.domain.editor.theme.ThemeColorsImpl();
    }
    public io.github.abdurazaaqmohammed.domain.editor.so.SoHexCodec soHexCodec() {
        return new io.github.abdurazaaqmohammed.domain.editor.so.SoHexCodecImpl();
    }

    public io.github.abdurazaaqmohammed.domain.editor.so.SoNumericRules soNumericRules() {
        return new io.github.abdurazaaqmohammed.domain.editor.so.SoNumericRulesImpl();
    }

    public io.github.abdurazaaqmohammed.domain.editor.arsc.ArscQueryParser arscQueryParser() {
        return new io.github.abdurazaaqmohammed.domain.editor.arsc.ArscQueryParserImpl();
    }

    public io.github.abdurazaaqmohammed.domain.editor.dex.DexTreeFactory dexTreeFactory() {
        return new io.github.abdurazaaqmohammed.domain.editor.dex.DexTreeFactory() {
            @Override
            public io.github.abdurazaaqmohammed.domain.editor.dex.DexTreePort create( java.util.List<String> dexPaths, String cacheDir) throws Exception {
                return new io.github.abdurazaaqmohammed.ui.editor.dex.utils.ClassTree(dexPaths, cacheDir);
            }
        };
    }
    public io.github.abdurazaaqmohammed.domain.reader.engine.ReaderEngineFactory readerEngineFactory() {
        return new io.github.abdurazaaqmohammed.feature.reader.engine.ReaderEngineFactoryImpl(appContext);
    }
    public io.github.abdurazaaqmohammed.domain.reader.rules.QuoteMarkupRules quoteMarkupRules() {
        return QuoteMarkupRules.defaultInstance();
    }
    public io.github.abdurazaaqmohammed.domain.reader.library.ReaderStoreRepository readerStoreRepository() {
        return new io.github.abdurazaaqmohammed.feature.reader.store.ReaderStoreRepositoryImpl(appContext);
    }
    /** Fresh per-screen library session (holds an in-memory index like ReaderLibraryStore). */
    public io.github.abdurazaaqmohammed.domain.reader.library.ReaderLibraryRepository readerLibraryRepository() {
        return new io.github.abdurazaaqmohammed.feature.reader.store.ReaderLibraryRepositoryImpl(appContext);
    }
    public io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository readerSettingsRepository() {
        return new io.github.abdurazaaqmohammed.feature.reader.settings.ReaderSettingsRepositoryImpl(appContext);
    }
    public io.github.abdurazaaqmohammed.domain.reader.settings.ReaderDisplayRules readerDisplayRules() {
        return ReaderDisplayRules.defaultInstance();
    }
    public io.github.abdurazaaqmohammed.domain.reader.pack.ReaderPackPort readerPack() {
        return new io.github.abdurazaaqmohammed.feature.reader.pack.ReaderPackPortImpl(appContext);
    }
    public io.github.abdurazaaqmohammed.domain.reader.pack.TextCacheRepository pdfTextCache() {
        return new io.github.abdurazaaqmohammed.feature.reader.pack.TextCacheRepositoryImpl(appContext);
    }
    /** Fresh read-aloud session per reader screen; never cache as a singleton. */
    public io.github.abdurazaaqmohammed.domain.reader.tts.ReadAloudPort readAloud() {
        return new io.github.abdurazaaqmohammed.feature.reader.tts.ReadAloudPortImpl(appContext);
    }
    public io.github.abdurazaaqmohammed.domain.reader.pdf.PdfRenderSessionFactory pdfRenderSessionFactory() {
        return new io.github.abdurazaaqmohammed.data.reader.pdf.PdfRenderSessionFactoryImpl();
    }
    public io.github.abdurazaaqmohammed.domain.reader.epub.EpubBookPortFactory epubBookPortFactory() {
        return new io.github.abdurazaaqmohammed.feature.reader.epub.EpubBookPortFactoryImpl();
    }
    public io.github.abdurazaaqmohammed.domain.reader.settings.KeyValuePrefs readerKeyValuePrefs() {
        return new io.github.abdurazaaqmohammed.data.reader.settings.KeyValuePrefsImpl(appContext);
    }
    public io.github.abdurazaaqmohammed.domain.editor.EditorSessionFactory editorSessionFactory() {
        return new io.github.abdurazaaqmohammed.domain.editor.EditorSessionFactoryImpl();
    }
    public io.github.abdurazaaqmohammed.domain.apk.extract.FrameworkResourcePort apkExtractFrameworkResources() {
        return new io.github.abdurazaaqmohammed.data.apk.extract.FrameworkResourceImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.ApkExtractEnginesAdapter(appContext));
    }
    public io.github.abdurazaaqmohammed.domain.apk.extract.ApkInstallAnalysisPort apkExtractInstallAnalysis() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().apkExtractInstallAnalysisPort(appContext);
    }
    public io.github.abdurazaaqmohammed.domain.apk.extract.ApkExtractPort apkExtractOperations() {
        return new io.github.abdurazaaqmohammed.data.apk.extract.ApkExtractImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.ApkOptEnginesAdapter(appContext, new io.github.abdurazaaqmohammed.data.apk.optimize.ApkMergeEngineImpl(appContext, () -> apkExtractOperations().getOutputFolder())), new io.github.abdurazaaqmohammed.feature.apk.ApkExtractEnginesAdapter(appContext), new io.github.abdurazaaqmohammed.feature.apk.ApkExtractEnginesAdapter(appContext), new io.github.abdurazaaqmohammed.feature.apk.ApkExtractEnginesAdapter(appContext));
    }
    public io.github.abdurazaaqmohammed.domain.apk.extract.PackageInstallQueryPort apkExtractPackageInstallQuery() {
        return new io.github.abdurazaaqmohammed.data.apk.extract.PackageInstallQueryImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.ApkExtractEnginesAdapter(appContext), new io.github.abdurazaaqmohammed.feature.apk.ApkExtractEnginesAdapter(appContext), new io.github.abdurazaaqmohammed.feature.apk.ApkExtractEnginesAdapter(appContext), new io.github.abdurazaaqmohammed.feature.apk.ApkExtractEnginesAdapter(appContext), PrivilegePortBindings.rootStatePort(appContext), PrivilegePortBindings.rootShellPort(appContext), PrivilegePortBindings.elevatedAppOpsPort(appContext));
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBinaryPort apkOptAapt2Binary() {
        return new io.github.abdurazaaqmohammed.data.apk.optimize.ApkOptBinaryImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.ApkOptEnginesAdapter(appContext, new io.github.abdurazaaqmohammed.data.apk.optimize.ApkMergeEngineImpl(appContext, () -> apkExtractOperations().getOutputFolder())));
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2BuildPort apkOptAapt2Build() {
        return new io.github.abdurazaaqmohammed.data.apk.optimize.ApkOptAapt2BuildImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.ApkOptEngineBridge(), new io.github.abdurazaaqmohammed.feature.apk.ApkOptEnginesAdapter(appContext, new io.github.abdurazaaqmohammed.data.apk.optimize.ApkMergeEngineImpl(appContext, () -> apkExtractOperations().getOutputFolder())));
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2DecompilePort apkOptAapt2Decompile() {
        return new io.github.abdurazaaqmohammed.data.apk.optimize.ApkOptAapt2DecompileImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.ApkOptEngineBridge(), new io.github.abdurazaaqmohammed.feature.apk.ApkOptEnginesAdapter(appContext, new io.github.abdurazaaqmohammed.data.apk.optimize.ApkMergeEngineImpl(appContext, () -> apkExtractOperations().getOutputFolder())));
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2OptimizePort apkOptAapt2Optimize() {
        return new io.github.abdurazaaqmohammed.data.apk.optimize.ApkOptAapt2OptimizeImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.ApkOptEnginesAdapter(appContext, new io.github.abdurazaaqmohammed.data.apk.optimize.ApkMergeEngineImpl(appContext, () -> apkExtractOperations().getOutputFolder())));
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfileStore apkOptAapt2Profiles() {
        return new io.github.abdurazaaqmohammed.data.apk.optimize.ApkOptProfileStoreImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.ApkOptProfileBackendBridge());
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2SpecPort apkOptAapt2Specs() {
        return new io.github.abdurazaaqmohammed.data.apk.optimize.ApkOptAapt2SpecImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.ApkOptEngineBridge());
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAbiRules apkOptAbiRules() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().apkOptAbiRules();
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptStagingPort apkOptDecompileStaging() {
        return new io.github.abdurazaaqmohammed.data.apk.optimize.ApkOptStagingImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.ApkOptEngineBridge());
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDeepOptimizePort apkOptDeepOptimize() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().apkOptDeepOptimize(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptFolderCompilePort apkOptFolderCompile() {
        return new io.github.abdurazaaqmohammed.data.apk.optimize.ApkOptFolderCompileImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.ApkOptEngineBridge(), new io.github.abdurazaaqmohammed.feature.apk.ApkOptEnginesAdapter(appContext, new io.github.abdurazaaqmohammed.data.apk.optimize.ApkMergeEngineImpl(appContext, () -> apkExtractOperations().getOutputFolder())));
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptMergePort apkOptMerge() {
        return new io.github.abdurazaaqmohammed.data.apk.optimize.ApkOptMergeImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.ApkOptEngineBridge(), new io.github.abdurazaaqmohammed.feature.apk.ApkOptEnginesAdapter(appContext, new io.github.abdurazaaqmohammed.data.apk.optimize.ApkMergeEngineImpl(appContext, () -> apkExtractOperations().getOutputFolder())), new io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptMergeTexts(appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.logger_cannot_create_tmp), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.logger_skip_entry), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.logger_extract_native_libs), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.logger_writing_apk)));
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptMultiSelectionFactory apkOptMultiSelectionFactory() {
        return new io.github.abdurazaaqmohammed.data.apk.optimize.ApkOptMultiSelectionFactoryImpl();
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptOptimizePort apkOptOptimize() {
        return new io.github.abdurazaaqmohammed.data.apk.optimize.ApkOptOptimizeImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.ApkOptEnginesAdapter(appContext, new io.github.abdurazaaqmohammed.data.apk.optimize.ApkMergeEngineImpl(appContext, () -> apkExtractOperations().getOutputFolder())));
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProtectPort apkOptProtect() {
        return new io.github.abdurazaaqmohammed.data.apk.optimize.ApkOptProtectImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.ApkOptEngineBridge(), new io.github.abdurazaaqmohammed.feature.apk.ApkOptEnginesAdapter(appContext, new io.github.abdurazaaqmohammed.data.apk.optimize.ApkMergeEngineImpl(appContext, () -> apkExtractOperations().getOutputFolder())));
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProtectionInspectPort apkOptProtectionInspect() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().apkOptProtectionInspect();
    }

    public io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSettings apkOptSettings() {
        return new io.github.abdurazaaqmohammed.feature.apk.optimize.ApkOptSettingsImpl(appContext);
    }

    /** Lazy APK package-source port. The adapter is stateless and thread-safe. */
    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkPackageSourcePort apkPackageSource() {
        io.github.abdurazaaqmohammed.domain.apk.tools.ApkPackageSourcePort source = apkPackageSource;
        if (source == null) {
            synchronized (this) {
                source = apkPackageSource;
                if (source == null) {
                    source = new io.github.abdurazaaqmohammed.data.apk.tools.ApkPackageSourceImpl(appContext);
                    apkPackageSource = source;
                }
            }
        }
        return source;
    }

    /** Lazy permission-source port. The adapter is stateless and thread-safe. */
    public io.github.abdurazaaqmohammed.domain.apk.PermissionSourcePort permissionSource() {
        io.github.abdurazaaqmohammed.domain.apk.PermissionSourcePort source = permissionSource;
        if (source == null) {
            synchronized (this) {
                source = permissionSource;
                if (source == null) {
                    source = new io.github.abdurazaaqmohammed.data.apk.tools.PermissionSourceImpl(appContext);
                    permissionSource = source;
                }
            }
        }
        return source;
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkArchiveWriteback apkToolsArchiveWriteback() {
        return new io.github.abdurazaaqmohammed.data.apk.tools.ApkArchiveWritebackImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkCloneTools apkToolsClone() {
        return new io.github.abdurazaaqmohammed.feature.apk.tools.ApkCloneToolsImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkCompareTools apkToolsCompare() {
        return new io.github.abdurazaaqmohammed.feature.apk.tools.ApkCompareToolsImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.DartStringsTool apkToolsDartStrings() {
        return new io.github.abdurazaaqmohammed.data.apk.tools.DartStringsToolImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkDeepOptimizeTools apkToolsDeepOptimize() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().apkToolsDeepOptimize(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkDexPatchTools apkToolsDexPatch() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().apkToolsDexPatch();
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkEditorSwitchTools apkToolsEditorSwitch() {
        return new io.github.abdurazaaqmohammed.feature.apk.tools.ApkEditorSwitchToolsImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkEndpointTools apkToolsEndpoints() {
        return new io.github.abdurazaaqmohammed.data.apk.tools.ApkEndpointToolsImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.FlutterInspect apkToolsFlutterInspect() {
        return new io.github.abdurazaaqmohammed.data.apk.tools.FlutterInspectImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.FlutterSslPatch apkToolsFlutterSsl() {
        return new io.github.abdurazaaqmohammed.data.apk.tools.FlutterSslPatchImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkFridaTools apkToolsFrida() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().apkToolsFrida(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkIconQuery apkToolsIconQuery() {
        return new io.github.abdurazaaqmohammed.feature.apk.tools.ApkIconQueryImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkIl2CppTools apkToolsIl2Cpp() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().apkToolsIl2Cpp(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkInfoCacheStore apkToolsInfoCache() {
        return new io.github.abdurazaaqmohammed.feature.apk.tools.ApkInfoCacheStoreImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkInfoQuery apkToolsInfoQuery() {
        return new io.github.abdurazaaqmohammed.feature.apk.tools.ApkInfoQueryImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkLogInjectTools apkToolsLogInject() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().apkToolsLogInject();
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkMoreMenuStore apkToolsMoreMenu() {
        return new io.github.abdurazaaqmohammed.feature.apk.tools.ApkMoreMenuStoreImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkNativeLibTools apkToolsNativeLib() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().apkToolsNativeLib();
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkOverlayInjector apkToolsOverlayInjector() {
        return new io.github.abdurazaaqmohammed.data.apk.tools.ApkOverlayInjectorImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.OverlayEngineAdapter(appContext), new io.github.abdurazaaqmohammed.data.apk.tools.ToastToolTextPortImpl(appContext, new io.github.abdurazaaqmohammed.domain.apk.tools.ToastToolTexts(appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.logger_patching), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.logger_saved_to), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.logger_injected_toast), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.logger_removed_toast), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.logger_modified_dex), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.logger_target_dex))));
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.OverlayProfileStore apkToolsOverlayProfiles() {
        return new io.github.abdurazaaqmohammed.data.apk.tools.OverlayProfileStoreImpl(appContext, new io.github.abdurazaaqmohammed.feature.apk.OverlayEngineAdapter(appContext));
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkPermissionQuery apkToolsPermissions() {
        return new io.github.abdurazaaqmohammed.feature.apk.tools.ApkPermissionQueryImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkPrivacyTools apkToolsPrivacy() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().apkToolsPrivacy();
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkResGuardTools apkToolsResGuard() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().apkToolsResGuard();
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkSecurityInspection apkToolsSecurityInspection() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().apkToolsSecurityInspection();
    }

    public io.github.abdurazaaqmohammed.domain.apk.tools.ApkSigningTools apkToolsSigning() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().apkToolsSigning(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.settings.theme.ThemePrefsPort themePrefs() {
        return new io.github.abdurazaaqmohammed.data.prefs.ThemePrefsPortImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.settings.theme.HapticsPrefsPort hapticsPrefs() {
        return new io.github.abdurazaaqmohammed.data.prefs.HapticsPrefsPortImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.settings.theme.ShortcutPrefsPort shortcutPrefs() {
        return new io.github.abdurazaaqmohammed.data.prefs.ShortcutPrefsPortImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort appSettingsPrefs() {
        return new io.github.abdurazaaqmohammed.data.settings.main.AppSettingsPrefsAdapter(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.settings.navigation.BookmarkPrefsPort bookmarkPrefs() {
        return new io.github.abdurazaaqmohammed.data.prefs.BookmarkPrefsPortImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort uiPrefs() {
        return new io.github.abdurazaaqmohammed.data.prefs.UiPrefsPortImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.settings.main.SearchHistoryPrefsPort searchHistoryPrefs() {
        return new io.github.abdurazaaqmohammed.data.prefs.SearchHistoryPrefsPortImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.privilege.api.WorkingModePrefsPort workingModePrefs() { return new io.github.abdurazaaqmohammed.data.prefs.WorkingModePrefsPortImpl(() -> io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager.Root.setWorkingMode(appContext, io.github.abdurazaaqmohammed.privilege.api.WorkingModePrefsPort.WorkingMode.ROOT));
    }

    public io.github.abdurazaaqmohammed.privilege.api.PrivilegeChannelPrefsPort privilegeChannelPrefs() {
        return new io.github.abdurazaaqmohammed.data.prefs.PrivilegeChannelPrefsPortImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItemsPort bottomBarItems() {
        return new io.github.abdurazaaqmohammed.data.prefs.BottomBarItemsPortImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutsPort bottomBarShortcuts() {
        return new io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcutsPortImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.settings.main.ListPrefsPort listPrefs() {
        return new io.github.abdurazaaqmohammed.data.prefs.ListPrefsPortImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.prefs.UiStorePort uiStore() {
        return new io.github.abdurazaaqmohammed.data.prefs.UiStorePortImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.settings.navigation.SidebarPinsPort sidebarPins() {
        return new io.github.abdurazaaqmohammed.data.prefs.SidebarPinsPortImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.files.DirSizeStore dirSizeStore() {
        return new io.github.abdurazaaqmohammed.data.files.DirSizeStoreAdapter(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.files.FolderPinsPort folderPins() {
        return new io.github.abdurazaaqmohammed.data.files.FolderPinsAdapter(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.files.ElevatedDirSizer elevatedDirSizer() {
        return new io.github.abdurazaaqmohammed.privilege.internal.ElevatedDirSizerPrivImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.compare.arsc.ArscComparePort compareArscDiff() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().compareArscDiff();
    }

    public io.github.abdurazaaqmohammed.domain.compare.axml.AxmlComparePort compareAxmlDiff() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().compareAxmlDiff();
    }

    public io.github.abdurazaaqmohammed.domain.compare.dex.DexComparePort compareDexDiff() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().compareDexDiff();
    }

    public io.github.abdurazaaqmohammed.domain.compare.dex.DexExportPort compareDexExport() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().compareDexExport();
    }

    public io.github.abdurazaaqmohammed.domain.compare.elf.ElfComparePort compareElfDiff() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().compareElfDiff();
    }

    public io.github.abdurazaaqmohammed.domain.compare.hex.HexComparePort compareHexDiff() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().compareHexDiff();
    }

    public io.github.abdurazaaqmohammed.domain.compare.rules.CompareRules compareRules() {
        return new io.github.abdurazaaqmohammed.domain.compare.rules.CompareRulesImpl();
    }

    public io.github.abdurazaaqmohammed.domain.compare.text.TextComparePort compareTextDiff() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().compareTextDiff(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.compare.zip.ZipComparePort compareZipDiff() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().compareZipDiff();
    }

    public io.github.abdurazaaqmohammed.domain.crypto.CryptoFilePort cryptoFilePort() {
        return new io.github.abdurazaaqmohammed.feature.crypto.CryptoFilePortAdapter(new io.github.abdurazaaqmohammed.domain.crypto.CryptoFileTexts(appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.crypto_entry_not_found), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.crypto_extract_blocked_entry)));
    }

    public io.github.abdurazaaqmohammed.domain.files.FolderSortPrefsPort folderSortPrefs() {
        return new io.github.abdurazaaqmohammed.data.prefs.ListPrefs(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.viewer.image.ImageViewerPort imageViewerPort() {
        return new io.github.abdurazaaqmohammed.ui.viewer.image.ImageViewerPortAdapter(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.mcp.tools.McpApkSignPort mcpToolApkSign() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().mcpToolApkSign(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.mcp.tools.McpApkSignaturePort mcpToolApkSignature() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().mcpToolApkSignature();
    }

    public io.github.abdurazaaqmohammed.domain.mcp.tools.McpJiaguToolPort mcpToolJiagu() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().mcpToolJiagu(appContext);
    }
    public io.github.abdurazaaqmohammed.domain.mcp.tools.McpNativeRePort mcpNativeRe() { return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().nativeRe(); }

    public io.github.abdurazaaqmohammed.domain.network.common.FtpProfilePort netFtpProfilePort() { return new io.github.abdurazaaqmohammed.data.network.common.FtpProfilePortImpl(appContext, new io.github.abdurazaaqmohammed.feature.ftp.FtpProfileStorePortAdapter(appContext)); }

    public io.github.abdurazaaqmohammed.domain.network.http.HttpFileServerPort netHttpFileServerPort() {
        return new io.github.abdurazaaqmohammed.data.network.http.HttpFileServerPortImpl(appContext, new io.github.abdurazaaqmohammed.ui.network.http.HttpFileServerRuntimePortAdapter(appContext), new io.github.abdurazaaqmohammed.domain.network.http.HttpServerTexts(appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.http_server_port_invalid), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.http_server_pin_invalid), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.http_server_root_writable_invalid), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.http_server_root_invalid)));
    }

    public io.github.abdurazaaqmohammed.domain.network.lan.LanTransferPort netLanTransferPort() {
        return new io.github.abdurazaaqmohammed.data.network.lan.LanTransferPortImpl(appContext, new io.github.abdurazaaqmohammed.feature.lan.LanNsdPortAdapter(appContext), new io.github.abdurazaaqmohammed.domain.network.lan.LanTransferTexts(appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.lan_bad_host), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.lan_bad_port), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.lan_bad_pin)));
    }

    public io.github.abdurazaaqmohammed.domain.network.common.NetworkConnectionPort netNetworkConnectionPort() {
        return new io.github.abdurazaaqmohammed.data.network.common.NetworkConnectionPortImpl(appContext, new io.github.abdurazaaqmohammed.feature.files.network.NetworkProtocolCatalogPortAdapter(appContext), new io.github.abdurazaaqmohammed.feature.files.network.NetworkProfileLogicPortAdapter(), new io.github.abdurazaaqmohammed.feature.files.network.NetworkProfileStorePortAdapter(appContext), new io.github.abdurazaaqmohammed.feature.files.network.NetworkDiscoveryPortAdapter(appContext), new io.github.abdurazaaqmohammed.domain.network.common.NetworkConnectionTexts(appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.network_invalid_port), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.network_invalid_host), java.util.Arrays.asList(appContext.getResources().getStringArray(io.github.abdurazaaqmohammed.MPManager.R.array.ftp_security_options))));
    }
    public io.github.abdurazaaqmohammed.domain.network.common.NetworkProfileStorePort netProfileStorePort() {
        return new io.github.abdurazaaqmohammed.feature.files.network.NetworkProfileStorePortAdapter(appContext);
    }
    public io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerPort netSftpServerPort() {
        return new io.github.abdurazaaqmohammed.data.network.sftp.SftpServerPortImpl(appContext, new io.github.abdurazaaqmohammed.ui.files.network.SftpServerRuntimePortAdapter(appContext), new io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerTexts(appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.sftp_server_port_invalid), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.sftp_server_username_invalid), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.sftp_server_password_invalid), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.sftp_server_share_all_message), appContext.getString(io.github.abdurazaaqmohammed.MPManager.R.string.sftp_server_root_invalid)));
    }
    public io.github.abdurazaaqmohammed.domain.network.common.RemoteClientPort netRemoteClientPort() { return new io.github.abdurazaaqmohammed.data.network.common.RemoteClientPortImpl(); }
    public io.github.abdurazaaqmohammed.domain.player.media.PlayerSessionPort playerSession() {
        return io.github.abdurazaaqmohammed.ui.viewer.PlayerManager.getInstance(appContext);
    }
    public io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinRepositoryPort recycleBinRepository() {
        return new io.github.abdurazaaqmohammed.data.recyclebin.RecycleBinRepositoryAdapter(appContext, PrivilegePortBindings.recycleBinElevatedPort(appContext));
    }
    public io.github.abdurazaaqmohammed.domain.viewer.rive.RiveViewerPort riveViewerPort() {
        return new io.github.abdurazaaqmohammed.feature.viewer.rive.RiveViewerPortImpl(appContext);
    }
    public io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsPort toolAppOpsPort() {
        return new io.github.abdurazaaqmohammed.feature.tools.appops.AppOpsPortImpl(appContext);
    }
    public io.github.abdurazaaqmohammed.domain.tools.registry.ToolCatalogPort toolCatalog() {
        return new io.github.abdurazaaqmohammed.data.tools.registry.ToolCatalogPortImpl(appContext, PrivilegePortBindings.rootStatePort(appContext));
    }
    public io.github.abdurazaaqmohammed.domain.tools.registry.SidebarToolSelectionPort toolCatalogSidebarSelection() {
        return new io.github.abdurazaaqmohammed.feature.tools.registry.SidebarToolSelectionPortImpl();
    }
    public io.github.abdurazaaqmohammed.domain.tools.logcat.LogcatPort toolLogcatPort() {
        return new io.github.abdurazaaqmohammed.data.system.LogcatPortImpl(appContext, () -> io.github.abdurazaaqmohammed.ui.system.LogcatService.determineMode(appContext));
    }

    public io.github.abdurazaaqmohammed.mcp.api.McpFeedbackPort mcpFeedbackPort() {
        return new io.github.abdurazaaqmohammed.ui.mcp.McpFeedbackPortAdapter(appContext);
    }

    public io.github.abdurazaaqmohammed.mcp.api.McpNotificationPort<android.app.Service> mcpNotificationPort() {
        return new io.github.abdurazaaqmohammed.ui.mcp.McpNotificationPortAdapter(appContext);
    }

    public io.github.abdurazaaqmohammed.mcp.api.McpPrefsPort mcpPrefs() { return new io.github.abdurazaaqmohammed.data.prefs.McpPrefsPortImpl(); }
    public io.github.abdurazaaqmohammed.domain.tools.ocr.OcrModelsPort toolOcrModels() {
        return new io.github.abdurazaaqmohammed.feature.tools.ocr.OcrModelsPortImpl(appContext);
    }
    public io.github.abdurazaaqmohammed.domain.tools.process.ForegroundTrackerPort toolProcessForegroundTracker() {
        return new io.github.abdurazaaqmohammed.feature.tools.process.ForegroundTrackerPortImpl();
    }
    public io.github.abdurazaaqmohammed.domain.tools.process.ProcessMetricsPort toolProcessMetrics() {
        return new io.github.abdurazaaqmohammed.feature.tools.process.ProcessMetricsPortImpl(appContext);
    }
    public io.github.abdurazaaqmohammed.domain.tools.shell.ShellCommandPort toolShellCommandPort() {
        return new io.github.abdurazaaqmohammed.feature.tools.shell.ShellCommandPortImpl();
    }
    public io.github.abdurazaaqmohammed.domain.tools.storage.CacheCleanerPort toolStorageCacheCleaner() {
        return new io.github.abdurazaaqmohammed.data.tools.storage.CacheCleanerPortImpl(appContext, PrivilegePortBindings.rootStatePort(appContext), PrivilegePortBindings.rootShellPort(appContext));
    }
    public io.github.abdurazaaqmohammed.domain.tools.storage.StorageStatsPort toolStorageStats() {
        return new io.github.abdurazaaqmohammed.data.tools.storage.StorageStatsPortImpl(appContext, PrivilegePortBindings.elevatedDeletePort(appContext));
    }
    public io.github.abdurazaaqmohammed.domain.viewer.bytecode.BytecodeInspectPort viewerReBytecodePort() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().viewerReBytecodePort();
    }
    public io.github.abdurazaaqmohammed.domain.viewer.dex.DexBrowsePort viewerReDexBrowsePort() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().viewerReDexBrowsePort(appContext);
    }
    public io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeInspectPort viewerReNativeInspectPort() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().viewerReNativeInspectPort();
    }
    public io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewConsolePort webPreviewConsolePort() {
        return new io.github.abdurazaaqmohammed.data.viewer.web.WebPreviewConsolePortImpl();
    }
    public io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewPort webPreviewPort() {
        return new io.github.abdurazaaqmohammed.data.viewer.web.WebPreviewPortImpl(appContext, new io.github.abdurazaaqmohammed.feature.webpreview.library.WebPreviewLibraryPortAdapter(appContext),
                new io.github.abdurazaaqmohammed.feature.webpreview.importer.WebProjectImporterPortAdapter(appContext), new io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetectorPortAdapter());
    }
    public io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewViewportPort webPreviewViewportPort() {
        return new io.github.abdurazaaqmohammed.data.viewer.web.WebPreviewViewportPortImpl();
    }
}
