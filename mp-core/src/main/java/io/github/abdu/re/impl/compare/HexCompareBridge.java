package io.github.abdu.re.impl.compare;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.github.abdu.domain.compare.hex.HexComparePort;
import io.github.abdu.domain.compare.hex.HexDiffResult;
import io.github.abdu.domain.compare.hex.HexRun;
import io.github.abdu.re.diff.FileHexSource;
import io.github.abdu.re.diff.HexDiffEngine;
import io.github.abdu.re.diff.HexSource;
import io.github.abdu.util.io.TransferControl;

/** Bridge from {@link HexComparePort} to {@link HexDiffEngine} and {@link FileHexSource}. */
public class HexCompareBridge implements HexComparePort {

    public HexCompareBridge() {
    }

    public HexCompareBridge(Context context) {
    }

    @Override
    public HexDiffResult compareFiles(File left, File right) throws IOException {
        return compareFiles(left, right, null, null);
    }

    @Override
    public HexDiffResult compareFiles(File left, File right, TransferControl control,
                                      ProgressListener progress) throws IOException {
        try (HexSource leftSource = FileHexSource.open(left);
             HexSource rightSource = FileHexSource.open(right)) {
            HexDiffEngine.ProgressListener engineProgress = progress == null
                    ? null : progress::onProgress;
            HexDiffEngine.Result result = HexDiffEngine.compare(
                    leftSource, rightSource, control, engineProgress);
            List<HexRun> runs = new ArrayList<>();
            for (HexDiffEngine.Run run : result.runs()) {
                runs.add(new HexRun(run.type, run.aStart, run.bStart, run.aLength, run.bLength));
            }
            return new HexDiffResult(result.leftSize(), result.rightSize(), runs);
        }
    }
}
