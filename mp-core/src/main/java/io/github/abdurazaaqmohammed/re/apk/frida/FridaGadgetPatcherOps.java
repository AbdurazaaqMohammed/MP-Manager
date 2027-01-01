package io.github.abdurazaaqmohammed.re.apk.frida;

import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.chunk.xml.ResXmlElement;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.util.io.FileUtils;

/** Same-package helpers extracted from {@link FridaGadgetPatcher}. */
public final class FridaGadgetPatcherOps {

    /** android.R.attr.extractNativeLibs — a binary manifest stores attributes by resource id. */
    private static final int ATTR_EXTRACT_NATIVE_LIBS = 0x010104ea;

    private FridaGadgetPatcherOps() {
    }

    /**
     * Returns a manifest replacement with {@code android:extractNativeLibs}
     * set to true, or null when the manifest already extracts native libs.
     */
    public static File patchExtractNativeLibs(File apk, File out) throws IOException {
        AndroidManifestBlock manifest;
        try (ZipFile zip = new ZipFile(apk)) {
            ZipEntry entry = zip.getEntry("AndroidManifest.xml");
            if (entry == null) throw new IOException("APK has no AndroidManifest.xml");
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try (InputStream is = zip.getInputStream(entry)) {
                FileUtils.copyFile(is, bos);
            }
            manifest = AndroidManifestBlock.load(new ByteArrayInputStream(bos.toByteArray()));
        }
        if (manifest.getPackageName() == null) {
            throw new IOException("APK has no readable AndroidManifest.xml");
        }
        ResXmlElement application = manifest.getOrCreateApplicationElement();
        ResXmlAttribute attribute = application.searchAttributeByResourceId(ATTR_EXTRACT_NATIVE_LIBS);
        if (attribute != null && attribute.getValueAsBoolean()) return null;
        application.getOrCreateAndroidAttribute("extractNativeLibs", ATTR_EXTRACT_NATIVE_LIBS)
                .setValueAsBoolean(true);
        manifest.refresh();
        manifest.writeBytes(out);
        return out;
    }
}