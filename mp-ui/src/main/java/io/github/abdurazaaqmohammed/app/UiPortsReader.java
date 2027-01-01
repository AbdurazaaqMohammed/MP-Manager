package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceBridge.services(); ui files read domain ports here. */
public final class UiPortsReader {
    private UiPortsReader() {}
    public static io.github.abdurazaaqmohammed.domain.reader.settings.ReaderDisplayRules readerDisplayRules() { return ServiceBridge.services().readerDisplayRules(); }
    public static io.github.abdurazaaqmohammed.domain.reader.settings.KeyValuePrefs readerKeyValuePrefs() { return ServiceBridge.services().readerKeyValuePrefs(); }
    public static io.github.abdurazaaqmohammed.domain.reader.pack.ReaderPackPort readerPack() { return ServiceBridge.services().readerPack(); }
    public static io.github.abdurazaaqmohammed.domain.reader.library.ReaderStoreRepository readerStoreRepository() { return ServiceBridge.services().readerStoreRepository(); }
    public static io.github.abdurazaaqmohammed.domain.reader.library.ReaderLibraryRepository readerLibraryRepository() { return ServiceBridge.services().readerLibraryRepository(); }
    public static io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository readerSettingsRepository() { return ServiceBridge.services().readerSettingsRepository(); }
    public static io.github.abdurazaaqmohammed.domain.reader.engine.ReaderEngineFactory readerEngineFactory() { return ServiceBridge.services().readerEngineFactory(); }
    public static io.github.abdurazaaqmohammed.domain.reader.rules.QuoteMarkupRules quoteMarkupRules() { return ServiceBridge.services().quoteMarkupRules(); }
    public static io.github.abdurazaaqmohammed.domain.reader.pack.TextCacheRepository pdfTextCache() { return ServiceBridge.services().pdfTextCache(); }
    public static io.github.abdurazaaqmohammed.domain.reader.pdf.PdfRenderSessionFactory pdfRenderSessionFactory() { return ServiceBridge.services().pdfRenderSessionFactory(); }
    public static io.github.abdurazaaqmohammed.domain.reader.epub.EpubBookPortFactory epubBookPortFactory() { return ServiceBridge.services().epubBookPortFactory(); }
    public static io.github.abdurazaaqmohammed.domain.reader.tts.ReadAloudPort readAloud() { return ServiceBridge.services().readAloud(); }
}
