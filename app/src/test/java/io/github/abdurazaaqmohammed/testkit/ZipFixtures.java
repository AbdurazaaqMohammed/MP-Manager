package io.github.abdurazaaqmohammed.testkit;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Builds ZIP fixtures in memory with deterministic timestamps.
 *
 * <p>Compression method is per fixture ({@link Builder#stored()} or
 * {@link Builder#deflated()}), so archive tests can choose the layout that
 * exercises their code path. The default timestamp keeps two builds of the
 * same content byte-identical, which matters for golden archive tests.
 *
 * <pre>{@code
 * byte[] zip = ZipFixtures.builder()
 *         .addText("AndroidManifest.xml", "<manifest/>")
 *         .add("payload.bin", ByteFixtures.pseudoRandom(4096, 7))
 *         .stored()
 *         .bytes();
 * }</pre>
 */
public final class ZipFixtures {

    /** 2020-01-01 00:00:00 in DOS time, stable across JVM time zones. */
    public static final long FIXED_TIME = 1577836800000L;

    private ZipFixtures() {
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private final List<Entry> entries = new ArrayList<>();
        private final Set<String> names = new HashSet<>();
        private int method = ZipEntry.DEFLATED;
        private long time = FIXED_TIME;
        private String comment;

        private Builder() {
        }

        /** Adds a raw byte entry; the name must be unique and non-empty. */
        public Builder add(String name, byte[] data) throws IOException {
            validateName(name);
            if (!names.add(name)) throw new IllegalArgumentException("Duplicate entry: " + name);
            entries.add(new Entry(name, data));
            return this;
        }

        /** Adds a UTF-8 text entry. */
        public Builder addText(String name, String text) throws IOException {
            return add(name, ByteFixtures.utf8(text));
        }

        /** Adds an empty directory entry; keep the trailing slash in {@code name}. */
        public Builder addDirectory(String name) throws IOException {
            return add(name.endsWith("/") ? name : name + "/", new byte[0]);
        }

        /** Compresses entries with DEFLATE (the default). */
        public Builder deflated() {
            this.method = ZipEntry.DEFLATED;
            return this;
        }

        /** Stores entries without compression, exercising the raw copy path. */
        public Builder stored() {
            this.method = ZipEntry.STORED;
            return this;
        }

        /** Overrides the DOS timestamp applied to every entry. */
        public Builder time(long epochMillis) {
            this.time = epochMillis;
            return this;
        }

        /** Optional archive comment. */
        public Builder comment(String comment) {
            this.comment = comment;
            return this;
        }

        /** Builds the archive in memory. */
        public byte[] bytes() throws IOException {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            writeTo(buffer);
            return buffer.toByteArray();
        }

        /** Builds the archive and writes it to {@code file}. */
        public File writeTo(File file) throws IOException {
            File parent = file.getParentFile();
            if (parent != null) Files.createDirectories(parent.toPath());
            try (OutputStream out = Files.newOutputStream(file.toPath())) {
                writeTo(out);
            }
            return file;
        }

        private void writeTo(OutputStream out) throws IOException {
            try (ZipOutputStream zip = new ZipOutputStream(out)) {
                if (comment != null) zip.setComment(comment);
                for (Entry entry : entries) {
                    ZipEntry zipEntry = new ZipEntry(entry.name);
                    zipEntry.setTime(time);
                    if (method == ZipEntry.STORED) {
                        zipEntry.setMethod(ZipEntry.STORED);
                        zipEntry.setSize(entry.data.length);
                        zipEntry.setCompressedSize(entry.data.length);
                        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
                        crc.update(entry.data);
                        zipEntry.setCrc(crc.getValue());
                    } else {
                        zipEntry.setMethod(ZipEntry.DEFLATED);
                    }
                    zip.putNextEntry(zipEntry);
                    zip.write(entry.data);
                    zip.closeEntry();
                }
            }
        }

        private static void validateName(String name) {
            if (name == null || name.isEmpty())
                throw new IllegalArgumentException("Entry name is required");
        }
    }

    private static final class Entry {
        final String name;
        final byte[] data;

        Entry(String name, byte[] data) {
            this.name = name;
            this.data = data == null ? new byte[0] : data;
        }
    }
}
