package io.github.abdu.domain.network.lan;

/** Byte progress callback for blocking LAN transfers (invoked on the calling worker). */
public interface LanProgressListener {
    void onProgress(long done, long total);
}
