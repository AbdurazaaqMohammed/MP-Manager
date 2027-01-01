package io.github.abdurazaaqmohammed.domain.compare.hex;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Byte-level file alignment port backed by the hex diff engine. */
public interface HexComparePort {

    interface ProgressListener {
        void onProgress(long done, long total);
    }

    HexDiffResult compareFiles(File left, File right) throws IOException;

    HexDiffResult compareFiles(File left, File right, TransferControl control,
                               ProgressListener progress) throws IOException;
}
