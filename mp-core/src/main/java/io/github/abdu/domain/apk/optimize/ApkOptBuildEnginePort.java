package io.github.abdu.domain.apk.optimize;

import com.reandroid.apk.APKLogger;

import com.reandroid.apkeditor.compile.BuildOptions;

import io.github.abdu.util.io.TransferControl;

import java.io.File;

/** Full-folder APK build entry of the AAPT2 build engine. */
public interface ApkOptBuildEnginePort {
    File buildApkEngine(BuildOptions options, APKLogger logger, TransferControl control)
            throws Exception;
}
