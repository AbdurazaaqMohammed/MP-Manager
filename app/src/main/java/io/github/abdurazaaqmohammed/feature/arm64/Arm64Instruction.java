package io.github.abdurazaaqmohammed.feature.arm64;

import java.util.Arrays;

public class Arm64Instruction {
    public long address;
    public long fileOffset;
    public int opcode;
    public byte[] rawBytes;
    public byte[] originalBytes;
    public String mnemonic;
    public String fullAsm;
    public boolean isModified;
    public boolean isThumb;

    public String getHexBytes() {
        if (rawBytes == null || rawBytes.length < 2) return "?? ?? ?? ??";
        return Elf32DisasmSupport.formatHexBytes(rawBytes);
    }

    public String getOriginalHexBytes() {
        if (originalBytes == null || originalBytes.length < 2) return getHexBytes();
        return Elf32DisasmSupport.formatHexBytes(originalBytes);
    }

    public boolean hasPendingChanges() {
        if (originalBytes == null || rawBytes == null) return false;
        return !Arrays.equals(rawBytes, originalBytes);
    }
}
