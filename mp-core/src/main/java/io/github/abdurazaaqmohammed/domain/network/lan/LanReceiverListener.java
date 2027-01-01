package io.github.abdurazaaqmohammed.domain.network.lan;

/** Notifies that a peer upload was saved by the local LAN receiver (worker thread). */
public interface LanReceiverListener {
    void onUploadSaved(String fileName, String filePath);
}
