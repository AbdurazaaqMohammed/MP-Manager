package io.github.abdurazaaqmohammed.re.impl;

import android.content.Context;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.re.api.ArscWriteBackService;
import io.github.abdurazaaqmohammed.re.apk.ArscWriteBack;

/** Default {@link ArscWriteBackService} backed by the re.apk engine. */
public final class ArscWriteBackServiceImpl implements ArscWriteBackService {

    @Override
    public void writeBack(Context context, File staged, String sourceFilePath) throws IOException {
        ArscWriteBack.writeBack(context, staged, sourceFilePath);
    }
}
