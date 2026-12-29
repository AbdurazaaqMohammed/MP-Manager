package io.github.abdurazaaqmohammed.feature.reader.store;

import android.content.Context;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.domain.reader.library.Bookmark;
import io.github.abdurazaaqmohammed.domain.reader.library.BookState;
import io.github.abdurazaaqmohammed.domain.reader.library.Quote;
import io.github.abdurazaaqmohammed.domain.reader.library.ReaderStoreRepository;
import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;

/**
 * File-backed adapter for ReaderStoreRepository delegating to ReaderStore.
 * Uses the exact legacy directory, file names and on-disk line format.
 */
public final class ReaderStoreRepositoryImpl implements ReaderStoreRepository {

    private final ReaderStore store;

    /** Composition root / Android entry point: uses filesDir/reader-store. */
    public ReaderStoreRepositoryImpl(Context context) {
        this(new File(context.getFilesDir(), "reader-store"));
    }

    /** Explicit directory entry point (also pure-JVM unit-test friendly). */
    public ReaderStoreRepositoryImpl(File dir) {
        this.store = new ReaderStore(dir);
    }

    @Override
    public String bookId(File file) {
        return store.bookId(file);
    }

    @Override
    public String contentId(File file) {
        return store.contentId(file);
    }

    @Override
    public File stateFile(File book) {
        return store.stateFile(book);
    }

    @Override
    public BookState load(File book) {
        return toDomain(store.load(book));
    }

    @Override
    public void save(File book, BookState state) {
        if (state == null) return;
        store.save(book, toStore(state));
    }

    @Override
    public BookState read(File file) {
        ReaderStore.BookState state = store.read(file);
        return state == null ? null : toDomain(state);
    }

    @Override
    public void write(File file, BookState state) {
        if (state == null) return;
        store.write(file, toStore(state));
    }

    @Override
    public BookState updatePosition(File book, int unit, float fraction) {
        ReaderStore.BookState state = store.load(book);
        state.unit = unit;
        state.fraction = fraction;
        store.save(book, state);
        return toDomain(state);
    }

    @Override
    public BookState addBookmark(File book, Bookmark bookmark) {
        ReaderStore.BookState state = store.load(book);
        if (bookmark != null) state.bookmarks.add(toStore(bookmark));
        store.save(book, state);
        return toDomain(state);
    }

    @Override
    public BookState updateBookmark(File book, int index, Bookmark bookmark) {
        ReaderStore.BookState state = store.load(book);
        if (bookmark != null && index >= 0 && index < state.bookmarks.size()) {
            state.bookmarks.set(index, toStore(bookmark));
            store.save(book, state);
        }
        return toDomain(state);
    }

    @Override
    public BookState removeBookmark(File book, int index) {
        ReaderStore.BookState state = store.load(book);
        if (index >= 0 && index < state.bookmarks.size()) {
            state.bookmarks.remove(index);
            store.save(book, state);
        }
        return toDomain(state);
    }

    @Override
    public BookState addQuote(File book, Quote quote) {
        ReaderStore.BookState state = store.load(book);
        if (quote != null) state.quotes.add(toStore(quote));
        store.save(book, state);
        return toDomain(state);
    }

    @Override
    public BookState removeQuote(File book, int index) {
        ReaderStore.BookState state = store.load(book);
        if (index >= 0 && index < state.quotes.size()) {
            state.quotes.remove(index);
            store.save(book, state);
        }
        return toDomain(state);
    }

    @Override
    public String readTextFile(File file, long maxBytes) throws IOException {
        return ReaderStore.readTextFile(file, maxBytes);
    }

    @Override
    public void deleteTree(File file) {
        ReaderStore.deleteTree(file);
    }

    private static BookState toDomain(ReaderStore.BookState source) {
        BookState out = new BookState();
        out.unit = source.unit;
        out.fraction = source.fraction;
        out.lastOpenedAt = source.lastOpenedAt;
        for (ReaderStore.Bookmark b : source.bookmarks) {
            out.bookmarks.add(toDomain(b));
        }
        for (ReaderStore.Quote q : source.quotes) {
            out.quotes.add(toDomain(q));
        }
        return out;
    }

    private static ReaderStore.BookState toStore(BookState source) {
        ReaderStore.BookState out = new ReaderStore.BookState();
        out.unit = source.unit;
        out.fraction = source.fraction;
        out.lastOpenedAt = source.lastOpenedAt;
        for (Bookmark b : source.bookmarks) {
            if (b != null) out.bookmarks.add(toStore(b));
        }
        for (Quote q : source.quotes) {
            if (q != null) out.quotes.add(toStore(q));
        }
        return out;
    }

    private static Bookmark toDomain(ReaderStore.Bookmark b) {
        return new Bookmark(b.unit, b.fraction, b.label, b.createdAt);
    }

    private static ReaderStore.Bookmark toStore(Bookmark b) {
        return new ReaderStore.Bookmark(b.unit, b.fraction, b.label, b.createdAt);
    }

    private static Quote toDomain(ReaderStore.Quote q) {
        return new Quote(q.unit, q.text, q.note, q.colorIndex, q.createdAt,
                q.prefix, q.suffix, q.rect());
    }

    private static ReaderStore.Quote toStore(Quote q) {
        return new ReaderStore.Quote(q.unit, q.text, q.note, q.colorIndex, q.createdAt,
                q.prefix, q.suffix, q.rect());
    }

    @Override
    public byte[] readHead(java.io.File file, int maxBytes) throws java.io.IOException {
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            byte[] buf = new byte[Math.max(0, maxBytes)];
            int off = 0;
            while (off < buf.length) {
                int n = in.read(buf, off, buf.length - off);
                if (n < 0) break;
                off += n;
            }
            if (off == buf.length) return buf;
            byte[] out = new byte[off];
            System.arraycopy(buf, 0, out, 0, off);
            return out;
        }
    }

    @Override
    public byte[] readBytes(java.io.File file) throws java.io.IOException {
        return java.nio.file.Files.readAllBytes(file.toPath());
    }

    @Override
    public java.io.File writeUtf8VariantIfAbsent(java.io.File target, String content) throws java.io.IOException {
        if (target.isFile()) return target;
        java.io.File tmp = new java.io.File(target.getAbsolutePath() + ".part");
        try (java.io.OutputStreamWriter writer = new java.io.OutputStreamWriter(
                new java.io.FileOutputStream(tmp), java.nio.charset.StandardCharsets.UTF_8)) {
            writer.write(content);
        }
        if (!tmp.renameTo(target)) {
            tmp.delete();
            return null;
        }
        return target;
    }
}
