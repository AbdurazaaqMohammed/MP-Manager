package io.github.abdurazaaqmohammed.domain.files;

/** A file entry backed by a remote connection instead of local storage. */
public interface RemoteEntry {
    String displayPath();
}