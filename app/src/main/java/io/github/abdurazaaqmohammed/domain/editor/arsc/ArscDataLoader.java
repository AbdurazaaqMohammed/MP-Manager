package io.github.abdurazaaqmohammed.domain.editor.arsc;

import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.container.SpecTypePair;
import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.value.Entry;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** Domain port for loading ARSC sessions and calling engine label/value helpers. */
public interface ArscDataLoader {

    ArscDataPort load(File arsc, File apk, String entryPath) throws IOException;

    String configLabel(TypeBlock tb);

    List<ResourceEntry> resourcesOf(SpecTypePair spec);

    List<ResourceEntry> resourcesOf(TypeBlock tb);

    String typeIdHex(PackageBlock pkg, SpecTypePair spec);

    String entryValue(Entry e);

    String entryIdHex(Entry e);

    static void register(ArscDataLoader loader) {
        Holder.loader = loader;
    }

    static ArscDataLoader registered() {
        ArscDataLoader loader = Holder.loader;
        if (loader == null) {
            throw new IllegalStateException("ArscDataLoader is not registered");
        }
        return loader;
    }

    final class Holder {
        private Holder() {
        }

        private static volatile ArscDataLoader loader;
    }
}
