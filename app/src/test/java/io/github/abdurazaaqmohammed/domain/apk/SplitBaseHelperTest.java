package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import net.lingala.zip4j.model.FileHeader;
import io.github.abdu.domain.apk.SplitBaseHelper;

public class SplitBaseHelperTest {

    private static FileHeader header(String name, long size) {
        FileHeader fh = new FileHeader();
        fh.setFileName(name);
        fh.setUncompressedSize(size);
        return fh;
    }

    @Test
    public void base_split_exact_match() {
        List<FileHeader> headers = Arrays.asList(
                header("config.arm64_v8a.apk", 100),
                header("base.apk", 50),
                header("split_assets.apk", 900));
        assertEquals("base.apk", SplitBaseHelper.findBaseSplit(headers));
        List<FileHeader> upper = Arrays.asList(
                header("config.arm64_v8a.apk", 100),
                header("Base.APK", 50),
                header("split_assets.apk", 900));
        assertEquals("Base.APK", SplitBaseHelper.findBaseSplit(upper));
    }

    @Test
    public void biggest_split_fallback_and_no_split() {
        List<FileHeader> splits = Arrays.asList(
                header("split_a.apk", 100),
                header("split_b.apk", 999999));
        assertEquals("split_b.apk", SplitBaseHelper.findBaseSplit(splits));
        List<FileHeader> nonSplit = Arrays.asList(
                header("other.apk", 10),
                header("config.xxhdpi.apk", 5));
        assertEquals("other.apk", SplitBaseHelper.findBaseSplit(nonSplit));
        List<FileHeader> zero = Arrays.asList(
                header("split_a.apk", 0),
                header("split_b.apk", 0));
        assertEquals("split_a.apk", SplitBaseHelper.findBaseSplit(zero));
    }
}