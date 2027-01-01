package io.github.abdurazaaqmohammed.feature.reader.pack;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

import io.github.abdurazaaqmohammed.domain.reader.pack.TextCacheRepository;
import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;

/**
 * File-backed PDF page text cache. Keeps the exact cache directory layout,
 * id derivation, and form-feed separated UTF-8 format used by the reader.
 */
public final class TextCacheRepositoryImpl implements TextCacheRepository {

    private final File cacheDir;
    private final ReaderStore store;

    public TextCacheRepositoryImpl(Context context) {
        this(context.getCacheDir(), new File(context.getFilesDir(), "reader-store"));
    }

    public TextCacheRepositoryImpl(Context context, File cacheDir) {
        this(cacheDir, new File(context.getFilesDir(), "reader-store"));
    }

    /** Pure Java constructor for JVM tests; {@code cacheDir} replaces getCacheDir(). */
    public TextCacheRepositoryImpl(File cacheDir) {
        this(cacheDir, new File(cacheDir, "reader-store"));
    }

    private TextCacheRepositoryImpl(File cacheDir, File storeDir) {
        this.cacheDir = cacheDir;
        this.store = new ReaderStore(storeDir);
    }

    @Override
    public File cacheFile(File pdf) {
        String id = store.contentId(pdf);
        if (id == null) id = store.bookId(pdf);
        return new File(cacheDir, "reader-text/" + id + ".txt");
    }

    @Override
    public String[] loadPdfTexts(File pdf) {
        try {
            File file = cacheFile(pdf);
            if (!file.isFile()) return null;
            String joined = ReaderStore.readTextFile(file, 256L * 1024 * 1024);
            return joined.split("\f", -1);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public void savePdfTexts(File pdf, String[] texts) {
        try {
            File file = cacheFile(pdf);
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory()) parent.mkdirs();
            String joined = String.join("\f", texts);
            try (OutputStreamWriter out = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
                out.write(joined);
            }
        } catch (Exception ignored) {
        }
    }
}
