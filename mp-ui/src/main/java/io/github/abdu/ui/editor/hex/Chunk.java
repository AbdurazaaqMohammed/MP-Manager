package io.github.abdu.ui.editor.hex;



/**
 * Virtual file model used after structural edits: the content is a sequence of
 * chunks, each either a range of the original file or an in-memory byte array.
 * A deletion removes chunks, a paste of any length splices a memory chunk in,
 * so the virtual size can grow and shrink freely.
 */
final class Chunk {
    final boolean memory;
    long origOffset;   // file chunk: offset in the original file
    long length;
    byte[] data;       // memory chunk
    int dataOffset;

    Chunk(long origOffset, long length) {
        this.memory = false;
        this.origOffset = origOffset;
        this.length = length;
    }

    Chunk(byte[] data) {
        this.memory = true;
        this.data = data;
        this.length = data.length;
    }
}
