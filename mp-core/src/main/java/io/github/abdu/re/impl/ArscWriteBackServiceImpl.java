package io.github.abdu.re.impl;

import android.content.Context;

import java.io.File;
import java.io.IOException;

import io.github.abdu.re.api.ArscWriteBackService;
import io.github.abdu.re.api.ArscWriteBack;

/** Default {@link ArscWriteBackService} backed by the re.apk engine. */
final class ArscWriteBackServiceImpl implements ArscWriteBackService {

    @Override
    public void writeBack(Context context, File staged, String sourceFilePath) throws IOException {
        ArscWriteBack.writeBack(context, staged, sourceFilePath);
    }
}
