package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceLocator.get(); ui files read domain ports here. */
public final class UiPortsReader {
    private UiPortsReader() {}
    public static io.github.abdurazaaqmohammed.domain.reader.settings.ReaderDisplayRules readerDisplayRules() { return ServiceLocator.get().readerDisplayRules(); }
    public static io.github.abdurazaaqmohammed.domain.reader.settings.KeyValuePrefs readerKeyValuePrefs() { return ServiceLocator.get().readerKeyValuePrefs(); }
    public static io.github.abdurazaaqmohammed.domain.reader.pack.ReaderPackPort readerPack() { return ServiceLocator.get().readerPack(); }
    public static io.github.abdurazaaqmohammed.domain.reader.library.ReaderStoreRepository readerStoreRepository() { return ServiceLocator.get().readerStoreRepository(); }
    public static io.github.abdurazaaqmohammed.domain.reader.library.ReaderLibraryRepository readerLibraryRepository() { return ServiceLocator.get().readerLibraryRepository(); }
    public static io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository readerSettingsRepository() { return ServiceLocator.get().readerSettingsRepository(); }
    public static io.github.abdurazaaqmohammed.domain.reader.engine.ReaderEngineFactory readerEngineFactory() { return ServiceLocator.get().readerEngineFactory(); }
    public static io.github.abdurazaaqmohammed.domain.reader.rules.QuoteMarkupRules quoteMarkupRules() { return ServiceLocator.get().quoteMarkupRules(); }
    public static io.github.abdurazaaqmohammed.domain.reader.pack.TextCacheRepository pdfTextCache() { return ServiceLocator.get().pdfTextCache(); }
    public static io.github.abdurazaaqmohammed.domain.reader.pdf.PdfRenderSessionFactory pdfRenderSessionFactory() { return ServiceLocator.get().pdfRenderSessionFactory(); }
    public static io.github.abdurazaaqmohammed.domain.reader.epub.EpubBookPortFactory epubBookPortFactory() { return ServiceLocator.get().epubBookPortFactory(); }
    public static io.github.abdurazaaqmohammed.domain.reader.tts.ReadAloudPort readAloud() { return ServiceLocator.get().readAloud(); }
}
