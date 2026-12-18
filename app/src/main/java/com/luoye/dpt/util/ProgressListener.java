package com.luoye.dpt.util;

/** Receives coarse stage progress and a short stage label from 0 to 100. */
public interface ProgressListener {
    void onProgress(int percent, String message);
}
