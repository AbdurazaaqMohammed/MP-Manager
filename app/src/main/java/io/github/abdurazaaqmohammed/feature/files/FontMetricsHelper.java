package io.github.abdurazaaqmohammed.feature.files;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Locale;

/**
 * Pure-Java SFNT (TTF / OTF) header and {@code head} / {@code hhea} metrics reader.
 */
public final class FontMetricsHelper {

    public static final class SfntInfo {
        @NonNull public final String format;
        public final int tableCount;
        public final int unitsPerEm;
        public final int hheaAscent;
        public final int hheaDescent;
        public final int hheaLineGap;

        public SfntInfo(@NonNull String format,
                        int tableCount,
                        int unitsPerEm,
                        int hheaAscent,
                        int hheaDescent,
                        int hheaLineGap) {
            this.format = format;
            this.tableCount = tableCount;
            this.unitsPerEm = unitsPerEm;
            this.hheaAscent = hheaAscent;
            this.hheaDescent = hheaDescent;
            this.hheaLineGap = hheaLineGap;
        }
    }

    private FontMetricsHelper() {
    }

    @Nullable
    public static SfntInfo readSfntInfo(@Nullable File fontFile) {
        if (fontFile == null || !fontFile.isFile() || fontFile.length() < 12) {
            return null;
        }
        try (RandomAccessFile raf = new RandomAccessFile(fontFile, "r")) {
            byte[] header = new byte[12];
            raf.readFully(header);
            ByteBuffer hb = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN);
            int sfntVersion = hb.getInt();
            int numTables = hb.getShort() & 0xFFFF;

            String format;
            if (sfntVersion == 0x00010000 || sfntVersion == 0x74727565) {
                format = "TrueType (TTF)";
            } else if (sfntVersion == 0x4F54544F) {
                format = "OpenType CFF (OTF)";
            } else {
                return null;
            }

            int unitsPerEm = 0;
            int ascent = 0;
            int descent = 0;
            int lineGap = 0;

            int maxRecords = Math.min(numTables, 64);
            byte[] records = new byte[maxRecords * 16];
            raf.readFully(records);
            ByteBuffer rb = ByteBuffer.wrap(records).order(ByteOrder.BIG_ENDIAN);
            for (int i = 0; i < maxRecords; i++) {
                int tag = rb.getInt();
                rb.getInt(); // checksum
                long offset = rb.getInt() & 0xFFFFFFFFL;
                long length = rb.getInt() & 0xFFFFFFFFL;

                if (tag == 0x68656164 && length >= 20 && offset + 20 <= raf.length()) { // 'head'
                    raf.seek(offset + 18);
                    unitsPerEm = raf.readUnsignedShort();
                } else if (tag == 0x68686561 && length >= 10 && offset + 10 <= raf.length()) { // 'hhea'
                    raf.seek(offset + 4);
                    ascent = raf.readShort();
                    descent = raf.readShort();
                    lineGap = raf.readShort();
                }
            }
            return new SfntInfo(format, numTables, unitsPerEm, ascent, descent, lineGap);
        } catch (IOException ignored) {
            return null;
        }
    }

    @NonNull
    public static String formatPaintAndSfntMetrics(@Nullable SfntInfo sfnt,
                                                   float sizeSp,
                                                   float top,
                                                   float ascent,
                                                   float descent,
                                                   float bottom,
                                                   float leading) {
        return formatPaintAndSfntMetrics(
                sfnt,
                "Preview %1$dsp | top: %2$.1f  ascent: %3$.1f  descent: %4$.1f  bottom: %5$.1f  leading: %6$.1f",
                "%1$s · %2$d tables · %3$d UPM · hhea(%4$d / %5$d / gap %6$d)",
                sizeSp, top, ascent, descent, bottom, leading);
    }

    @NonNull
    public static String formatPaintAndSfntMetrics(@Nullable SfntInfo sfnt,
                                                   @NonNull String previewFmt,
                                                   @NonNull String sfntFmt,
                                                   float sizeSp,
                                                   float top,
                                                   float ascent,
                                                   float descent,
                                                   float bottom,
                                                   float leading) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, previewFmt,
                Math.round(sizeSp), top, ascent, descent, bottom, leading));
        if (sfnt != null) {
            sb.append('\n').append(String.format(Locale.US, sfntFmt,
                    sfnt.format, sfnt.tableCount, sfnt.unitsPerEm,
                    sfnt.hheaAscent, sfnt.hheaDescent, sfnt.hheaLineGap));
        }
        return sb.toString();
    }
}
