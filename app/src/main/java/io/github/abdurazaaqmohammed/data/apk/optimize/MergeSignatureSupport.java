package io.github.abdurazaaqmohammed.data.apk.optimize;

import com.reandroid.apk.ApkBundle;
import com.reandroid.apk.ApkModule;
import com.reandroid.apk.UncompressedFiles;
import com.reandroid.archive.InputSource;
import com.reandroid.archive.ZipEntryMap;
import com.reandroid.archive.block.ApkSignatureBlock;
import java.util.regex.Pattern;

/**
 * Restores the base split's original signature block and signature metadata entries when auto-sign
 * is disabled so unsigned merged APKs remain usable in Core Patch / root workflows.
 */
public final class MergeSignatureSupport {
    private static final Pattern SIGNATURE_ENTRY_PATTERN = Pattern.compile(
            "(?i)^META-INF/(?:MANIFEST\\.MF|[^/]+\\.(?:SF|RSA|DSA|EC)|SIG-[^/]+)$");

    private MergeSignatureSupport() {}

    /**
     * Copies the base split's signature block and signature metadata entries onto the merged module.
     * Call while {@code bundle} is still open so copied {@link InputSource} entries stay readable.
     */
    public static void preserveOriginalSignatures(ApkBundle bundle, ApkModule mergedModule) {
        if (bundle == null || mergedModule == null) return;
        ApkModule base = bundle.getBaseModule();
        if (base == null) {
            int maxChunkSize = -1;
            for (ApkModule module : bundle.getApkModuleList()) {
                if (module == null || !module.hasTableBlock()) continue;
                int size = module.getTableBlock().getHeaderBlock().getChunkSize();
                if (base == null || size > maxChunkSize) {
                    maxChunkSize = size;
                    base = module;
                }
            }
        }
        ApkSignatureBlock sigBlock = base != null ? base.getApkSignatureBlock() : null;
        if (sigBlock == null) {
            for (ApkModule module : bundle.getApkModuleList()) {
                if (module != null && module.getApkSignatureBlock() != null) {
                    sigBlock = module.getApkSignatureBlock();
                    break;
                }
            }
        }
        if (sigBlock != null) {
            mergedModule.setApkSignatureBlock(sigBlock);
        }
        if (base == null) return;
        ZipEntryMap dest = mergedModule.getZipEntryMap();
        UncompressedFiles uncompressed = mergedModule.getUncompressedFiles();
        for (InputSource source : base.getInputSources()) {
            String alias = source.getAlias();
            if (alias == null) alias = source.getName();
            if (alias == null) continue;
            if (("stamp-cert-sha256".equals(alias)
                    || SIGNATURE_ENTRY_PATTERN.matcher(alias).matches())
                    && !dest.contains(alias)) {
                dest.add(source);
                if (source.isUncompressed()) {
                    uncompressed.addPath(alias);
                }
            }
        }
    }
}
