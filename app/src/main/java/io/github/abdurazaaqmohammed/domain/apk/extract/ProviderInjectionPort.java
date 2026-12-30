package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.io.File;
import java.io.IOException;

/** Documents-provider injection entries of the provider engine. */
public interface ProviderInjectionPort {
    String authorityFor(String packageName);

    boolean hasProvider(File apkFile, String authority);

    File buildProviderDex(File workDir) throws IOException;

    File buildProviderDexFrom(File sourceApk, File workDir) throws IOException;

    File patchManifest(File apkFile, String authority, File outFile) throws IOException;

    String nextDexEntryName(File apkFile) throws IOException;

    String providerClassName();
}
