package io.github.abdurazaaqmohammed.ui.files;

import static org.junit.Assert.assertArrayEquals;

import java.io.File;
import java.text.DateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import io.github.abdu.util.io.RecycleBin;
import org.junit.Test;
import io.github.abdu.ui.files.RecycleBinDialogHelper;

public class RecycleBinDialogHelperTest {

    @Test
    public void fullEntryWithTimeAndOrigin() {
        RecycleBin.Entry e = new RecycleBin.Entry(
                new File("a.apk"), "/sdcard/APK", 1700000000000L, null, 0L);
        DateFormat df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        CharSequence expected = "a.apk\n" + df.format(new Date(1700000000000L))
                + "\nDeleted from /sdcard/APK";
        assertArrayEquals(new CharSequence[]{expected},
                RecycleBinDialogHelper.buildEntryLabels(
                        Collections.singletonList(e), df, "Deleted from %s"));
    }

    @Test
    public void zeroDeletedAtOmitsTime() {
        RecycleBin.Entry e = new RecycleBin.Entry(new File("a"), "/x", 0L, null, 0L);
        DateFormat df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        assertArrayEquals(new CharSequence[]{"a\nDeleted from /x"},
                RecycleBinDialogHelper.buildEntryLabels(
                        Collections.singletonList(e), df, "Deleted from %s"));
    }

    @Test
    public void nullOriginOmitsOriginLine() {
        RecycleBin.Entry e = new RecycleBin.Entry(new File("a"), null, 1700000000000L, null, 0L);
        DateFormat df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        CharSequence expected = "a\n" + df.format(new Date(1700000000000L));
        assertArrayEquals(new CharSequence[]{expected},
                RecycleBinDialogHelper.buildEntryLabels(
                        Collections.singletonList(e), df, "Deleted from %s"));
    }

    @Test
    public void emptyOriginOmittedSameAsNull() {
        RecycleBin.Entry e = new RecycleBin.Entry(new File("a"), "", 1700000000000L, null, 0L);
        DateFormat df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        CharSequence expected = "a\n" + df.format(new Date(1700000000000L));
        assertArrayEquals(new CharSequence[]{expected},
                RecycleBinDialogHelper.buildEntryLabels(
                        Collections.singletonList(e), df, "Deleted from %s"));
    }

    @Test
    public void emptyList() {
        DateFormat df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        assertArrayEquals(new CharSequence[0],
                RecycleBinDialogHelper.buildEntryLabels(
                        Collections.<RecycleBin.Entry>emptyList(), df, "Deleted from %s"));
    }

    @Test
    public void orderMirrorsInput() {
        RecycleBin.Entry e1 = new RecycleBin.Entry(new File("one.apk"), null, 0L, null, 0L);
        RecycleBin.Entry e2 = new RecycleBin.Entry(new File("two.apk"), null, 0L, null, 0L);
        List<RecycleBin.Entry> in = List.of(e1, e2);
        DateFormat df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        CharSequence[] out = RecycleBinDialogHelper.buildEntryLabels(in, df, "Deleted from %s");
        assertArrayEquals(new CharSequence[]{"one.apk", "two.apk"}, out);
    }
}
