package io.github.abdurazaaqmohammed.domain.crypto;

/** Immutable view of one scanned content finding. */
public interface CryptoFinding {
    String path();

    String name();

    String container();

    String type();

    String encoding();

    String cipher();

    String status();

    String detail();

    String archivePath();

    String entryName();

    String textPreview();

    /** Category name such as TEXT, ENCODING, COMPRESSION, ENCRYPTION, ARCHIVE, BINARY or UNKNOWN. */
    String kind();

    long size();

    double entropy();

    int confidence();

    boolean encoded();

    boolean compressed();

    boolean encrypted();

    boolean needsKey();

    boolean zipEncrypted();

    boolean tooLarge();

    boolean interesting();

    String shortLabel();
}
