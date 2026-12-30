package io.github.abdurazaaqmohammed.re.apk;

import static org.junit.Assert.assertTrue;

import com.reandroid.arsc.chunk.TableBlock;

import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.domain.apk.ArscHeapGuard;

public class FrameworkTableInstrumentedTest {
    @Test public void readDeviceFrameworkAndCountEntries() throws Exception {
        File apk = new File("/system/framework/framework-res.apk");
        long size = ArscHeapGuard.tableBytes(apk);
        ArscHeapGuard.ensureLoadable(size);
        try (ZipFile zip = new ZipFile(apk);
             InputStream input = zip.getInputStream(zip.getEntry("resources.arsc"))) {
            TableBlock table = TableBlock.load(input, (int) size);
            long slots = 0, entries = 0;
            boolean foundAndroid = false;
            for (var pkg : table.listPackages()) {
                foundAndroid |= "android".equals(pkg.getName());
                for (var spec : pkg.listSpecTypePairs()) {
                    var types = spec.getTypeBlocks();
                    while (types.hasNext()) {
                        var type = types.next();
                        slots += type.size();
                        entries += type.realSize();
                    }
                }
            }
            android.util.Log.i("FrameworkTableTest", "bytes=" + size + " slots=" + slots + " entries=" + entries);
            assertTrue(foundAndroid);
            assertTrue(entries > 0 && entries <= slots);
        }
    }
}
