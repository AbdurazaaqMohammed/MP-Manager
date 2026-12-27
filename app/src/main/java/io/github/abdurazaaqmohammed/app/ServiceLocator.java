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

/**
 * Minimal service locator (convention only, no DI framework per user choice).
 * Features fetch repositories here instead of `new`-ing utils everywhere.
 * Backed by existing utils classes until data/repo/* facades land.
 */
public final class ServiceLocator {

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

    private ServiceLocator(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public static ServiceLocator init(Context context) {
        if (instance == null) {
            synchronized (ServiceLocator.class) {
                if (instance == null) instance = new ServiceLocator(context);
            }
        }
        return instance;
    }

    public static ServiceLocator get() {
        if (instance == null) throw new IllegalStateException("ServiceLocator.init() not called");
        return instance;
    }

    public Context appContext() {
        return appContext;
    }

    /** Icon style preference read at composition root; avoids ui -> data.prefs edges. */
    public String fileIconStyle() {
        return io.github.abdurazaaqmohammed.data.prefs.UiPrefs.fileIconStyle(appContext);
    }

    /** Tight-button font size preference read at composition root. */
    public boolean smallerFontInTightButtons() {
        return UiPrefs.smallerFontInTightButtons(appContext);
    }

    /** Signing keys directory resolved at composition root. */
    public java.io.File keysDir() {
        return UiPrefs.keysDir(appContext);
    }

    /** Backup preference read at composition root. */
    public boolean genBackup() {
        return UiPrefs.genBackup(appContext);
    }

    /** Lazy editor workspace store. The adapter is stateless and thread-safe. */
    /** ARSC data loader port; backed by the registered ARSC engine loader. */
    public io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataLoader arscDataLoader() {
        return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway().arscDataLoader();
    }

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
                        @Override
                        public List<SearchHistoryHelper.Item> load(String key) {
                            return SearchHistoryHelper.load(appContext, key);
                        }

                        @Override
                        public void save(String key, List<SearchHistoryHelper.Item> items) {
                            SearchHistoryHelper.save(appContext, key, items);
                        }

                        @Override
                        public void push(String key, String query) {
                            SearchHistoryHelper.push(appContext, key, query);
                        }

                        @Override
                        public String lastQuery(String key) {
                            return SearchHistoryHelper.lastQuery(appContext, key);
                        }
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
                    repository = new ClassTreeDexImageRepository(
                            compilerFor(compilerOwner), new RootedDexWorkspaceLayout(outputRoot));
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
    public DocumentRepository textDocumentRepository(Path target, Supplier<TextFileEncoding> encoding,
                                                     BooleanSupplier genBackup, TransferControl control) {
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

            @Override
            public void copyFile(String src, String dest) throws IOException {
                PrivilegeManager.Files.copyFile(appContext, src, dest, true);
            }

            @Override
            public void preserveTime(String src, String dest) {
                PrivilegeManager.Files.preserveTime(appContext, src, dest);
            }

            @Override
            public void writeBack(File staged, String originalAbsPath) throws IOException {
                PrivilegeManager.Staging.writeBack(appContext, staged, originalAbsPath);
            }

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
            public io.github.abdurazaaqmohammed.domain.editor.dex.DexTreePort create(
                    java.util.List<String> dexPaths, String cacheDir) throws Exception {
                return new io.github.abdurazaaqmohammed.ui.editor.dex.utils.ClassTree(dexPaths, cacheDir);
            }
        };
    }

    public io.github.abdurazaaqmohammed.domain.reader.engine.ReaderEngineFactory readerEngineFactory() {
        return new io.github.abdurazaaqmohammed.data.reader.engine.ReaderEngineFactoryImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.reader.rules.QuoteMarkupRules quoteMarkupRules() {
        return io.github.abdurazaaqmohammed.domain.reader.rules.QuoteMarkupRules.defaultInstance();
    }

    public io.github.abdurazaaqmohammed.domain.reader.library.ReaderStoreRepository readerStoreRepository() {
        return new io.github.abdurazaaqmohammed.data.reader.store.ReaderStoreRepositoryImpl(appContext);
    }

    /** Fresh per-screen library session (holds an in-memory index like ReaderLibraryStore). */
    public io.github.abdurazaaqmohammed.domain.reader.library.ReaderLibraryRepository readerLibraryRepository() {
        return new io.github.abdurazaaqmohammed.data.reader.store.ReaderLibraryRepositoryImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository readerSettingsRepository() {
        return new io.github.abdurazaaqmohammed.data.reader.settings.ReaderSettingsRepositoryImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.reader.settings.ReaderDisplayRules readerDisplayRules() {
        return io.github.abdurazaaqmohammed.domain.reader.settings.ReaderDisplayRules.defaultInstance();
    }

    public io.github.abdurazaaqmohammed.domain.reader.pack.ReaderPackPort readerPack() {
        return new io.github.abdurazaaqmohammed.data.reader.pack.ReaderPackPortImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.reader.pack.TextCacheRepository pdfTextCache() {
        return new io.github.abdurazaaqmohammed.data.reader.pack.TextCacheRepositoryImpl(appContext);
    }

    /** Fresh read-aloud session per reader screen; never cache as a singleton. */
    public io.github.abdurazaaqmohammed.domain.reader.tts.ReadAloudPort readAloud() {
        return new io.github.abdurazaaqmohammed.data.reader.tts.ReadAloudPortImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.reader.pdf.PdfRenderSessionFactory pdfRenderSessionFactory() {
        return new io.github.abdurazaaqmohammed.data.reader.pdf.PdfRenderSessionFactoryImpl();
    }

    public io.github.abdurazaaqmohammed.domain.reader.epub.EpubBookPortFactory epubBookPortFactory() {
        return new io.github.abdurazaaqmohammed.data.reader.epub.EpubBookPortFactoryImpl();
    }

    public io.github.abdurazaaqmohammed.domain.reader.settings.KeyValuePrefs readerKeyValuePrefs() {
        return new io.github.abdurazaaqmohammed.data.reader.settings.KeyValuePrefsImpl(appContext);
    }

    public io.github.abdurazaaqmohammed.domain.editor.EditorSessionFactory editorSessionFactory() {
        return new io.github.abdurazaaqmohammed.domain.editor.EditorSessionFactoryImpl();
    }

}
