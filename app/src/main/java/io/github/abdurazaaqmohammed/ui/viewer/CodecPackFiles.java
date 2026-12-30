package io.github.abdurazaaqmohammed.ui.viewer;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.security.MessageDigest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Pure-Java verification/extraction boundary for the optional native codec pack. */
final class CodecPackFiles {
    static final String VERSION = "3.7.8";
    static final String ARCHIVE_SHA256 = "ee3392ee90b8dc36bee683191aed1c77a250e8329b8688630d05f8f9486ed726";
    static final long ARCHIVE_BYTES = 92582960L;
    static final String[] LIBRARIES = {"libc++_shared.so", "libvlc.so", "libvlcjni.so"};
    static final String[] ABIS = {"arm64-v8a", "armeabi-v7a", "x86", "x86_64"};
    private static final String[][] HASHES = {
            {"0c52cfab2df0d957d8b346a2bdc5ae8d71feca2591924d77e1cd724d5bf74352", "ff467e3014a794bd97e59bf0088180588014b76bad8e40cc08aa32df22fe9d45", "956cc34ec81f798accb84fce707267d0247821a29af64ab20e129ff320f90c4c"},
            {"092a44574c247982e265743acb1227e11a2f079a765814fef1b627dbfb2b79d5", "297cc63d89d42767608d9f917af3cc62dbb68dc131b902409b181a10d61e2905", "55122290e190d8b3dd5578fc50cd5583a38e16313c44715a82618a3224610ef1"},
            {"3051dd001301b81024779099e11f657f10e983d02aa1b16f18e711ec33685314", "39adcdb7702d14bcbc171438d256c65ea4e117b33284faef9b8ae03212e044a2", "85c141b4acd3670f92432e879b4dede5d9f02b848db9fe2d669262a87f3b35da"},
            {"e28cb9e0f456caf8498d0e8562b3ac3f73bf78c07555a52b5602396f240abec3", "0d09fc40ebef0a5b083f4f0d1924910dba29648e2747a9f24442aadbc9a44bf4", "d3b67d1baa91feacd0fc6cf8f6d054ecc3240693e5bb03c20ec46584a9542322"}
    };

    private CodecPackFiles() {}

    static String chooseAbi(String[] supported, boolean is64Bit) {
        for (String abi : supported) {
            if (is64Bit != (abi.equals("arm64-v8a") || abi.equals("x86_64"))) continue;
            for (String known : ABIS) if (known.equals(abi)) return abi;
        }
        return null;
    }

    static boolean verified(File directory, String abi) {
        int index = -1;
        for (int i = 0; i < ABIS.length; i++) if (ABIS[i].equals(abi)) index = i;
        if (index < 0) return false;
        for (int i = 0; i < LIBRARIES.length; i++) {
            if (!matches(new File(directory, LIBRARIES[i]), HASHES[index][i])) return false;
        }
        return true;
    }

    static boolean matches(File file, String expected) {
        if (!file.isFile()) return false;
        try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[65536];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Codec download cancelled");
                digest.update(buffer, 0, count);
            }
            StringBuilder result = new StringBuilder(64);
            for (byte b : digest.digest()) result.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
            return expected.equals(result.toString());
        } catch (InterruptedIOException e) {
            throw new RuntimeException(e);
        } catch (Exception e) { return false; }
    }

    static void extract(File archive, File directory, String abi, CodecPackManager.Progress progress) throws IOException {
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cannot create codec directory");
        boolean[] found = new boolean[LIBRARIES.length];
        long extracted = 0L;
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(new FileInputStream(archive)))) {
            ZipEntry entry;
            byte[] buffer = new byte[65536];
            while ((entry = zip.getNextEntry()) != null) {
                checkInterrupted();
                for (int i = 0; i < LIBRARIES.length; i++) {
                    // Exact allowlist: never use an archive-supplied path as an output path.
                    if (!entry.getName().equals("jni/" + abi + "/" + LIBRARIES[i])) continue;
                    if (found[i] || entry.isDirectory()) throw new IOException("Duplicate or invalid codec library");
                    found[i] = true;
                    File target = new File(directory, LIBRARIES[i]);
                    try (FileOutputStream output = new FileOutputStream(target)) {
                        long size = 0;
                        int count;
                        while ((count = zip.read(buffer)) != -1) {
                            checkInterrupted();
                            size += count;
                            extracted += count;
                            if (size > 64L * 1024 * 1024) throw new IOException("Codec library exceeds size limit");
                            output.write(buffer, 0, count);
                            if (progress != null) progress.update(extracted, -1L);
                        }
                        output.getFD().sync();
                    }
                }
            }
        }
        for (boolean present : found) if (!present) throw new IOException("Codec pack is incomplete for " + abi);
    }

    private static void checkInterrupted() throws IOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Codec download cancelled");
    }

    static void delete(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) delete(child);
        file.delete();
    }
}
