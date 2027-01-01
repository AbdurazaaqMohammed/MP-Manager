package io.github.abdurazaaqmohammed.domain.apk.optimize;

/** Reports byte or unit progress; total &lt;= 0 means indeterminate unless documented. */
public interface ApkOptProgressCallback {
    void onProgress(long done, long total);
}
