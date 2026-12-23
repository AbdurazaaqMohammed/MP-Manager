package com.reandroid.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.reandroid.archive.ByteInputSource;
import com.reandroid.archive.ZipEntryMap;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ApkModuleDecoderProgressTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void tailProgressFollowsBytesNotEntryCount() throws Exception {
        ApkModule module = new ApkModule("test", new ZipEntryMap());
        // Two big entries and eight tiny ones. A count-based range reports 94
        // after the first eight completions; a byte-based range cannot.
        for (int i = 0; i < 2; i++) {
            module.getZipEntryMap().add(new ByteInputSource(new byte[1_000_000], "big" + i + ".bin"));
        }
        for (int i = 0; i < 8; i++) {
            module.getZipEntryMap().add(new ByteInputSource(new byte[]{1}, "small" + i + ".bin"));
        }

        List<Integer> progress = Collections.synchronizedList(new ArrayList<>());
        ApkModuleDecoder decoder = new ApkModuleDecoder(module) {
            @Override
            public void decodeResourceTable(File mainDirectory) {
            }

            @Override
            void decodeAndroidManifest(File mainDirectory) {
            }
        };
        decoder.setApkLogger(new APKLogger() {
            @Override public void logMessage(String msg) { }
            @Override public void logError(String msg, Throwable tr) { }
            @Override public void logVerbose(String msg) { }
            @Override public void onProgress(int done, int total) { progress.add(done); }
        });

        decoder.extractRootFiles(folder.newFolder("out"));

        assertFalse("count-based update leaked into the byte range", progress.contains(94));
        assertTrue("progress must stay in the tail range", progress.stream().allMatch(p -> p >= 80));
        assertEquals("the tail range must end just before 100", 98, (int) progress.get(progress.size() - 1));
    }
}
