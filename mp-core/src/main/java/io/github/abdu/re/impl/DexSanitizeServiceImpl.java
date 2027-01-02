package io.github.abdu.re.impl;

import com.android.tools.smali.dexlib2.iface.ClassDef;

import io.github.abdu.re.apk.DexDebugStripper;
import io.github.abdu.re.apk.DexRepairEngine;
import io.github.abdu.re.apk.FastDexPatch;
import io.github.abdu.re.api.DexSanitizeService;

import java.io.File;

/** Adapter over the dex patch engines. */
final class DexSanitizeServiceImpl implements DexSanitizeService {

    @Override
    public int detectDexApi(byte[] magic, int length) {
        return FastDexPatch.detectDexApi(magic, length);
    }

    @Override
    public boolean repairHeader(File dexFile) throws Exception {
        return DexRepairEngine.repairHeader(dexFile);
    }

    @Override
    public ClassDef strip(ClassDef delegate) {
        return DexDebugStripper.strip(delegate);
    }
}
