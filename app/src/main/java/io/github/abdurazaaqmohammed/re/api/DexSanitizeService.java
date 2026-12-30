package io.github.abdurazaaqmohammed.re.api;

import com.android.tools.smali.dexlib2.iface.ClassDef;

import java.io.File;

/**
 * Low-level DEX sanitization API over the dex patch engines.
 *
 * <p>Business code obtains one instance through {@link ReGateway} and calls
 * these methods instead of the engine classes.
 * The engines stay inside the re domain.
 */
public interface DexSanitizeService {

    /** Detects the dex layout API level from the header magic bytes. */
    int detectDexApi(byte[] magic, int length);

    /** Repairs the dex header of the file in place. */
    boolean repairHeader(File dexFile) throws Exception;

    /** Strips debug information from one class definition. */
    ClassDef strip(ClassDef delegate);
}
