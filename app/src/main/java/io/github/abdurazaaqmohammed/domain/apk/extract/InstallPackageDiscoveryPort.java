package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.util.List;

/** Install package discovery entries of the scanner engine. */
public interface InstallPackageDiscoveryPort {
    List<InstallPackageInfo> scanInstallPackages();

    InstallPackageInfo.Format detectPackageFormat(String fileName);
}
