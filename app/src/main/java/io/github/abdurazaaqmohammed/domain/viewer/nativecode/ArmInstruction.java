package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

/** One decoded ARM/Thumb instruction with raw bytes and branch target. */
public final class ArmInstruction {
    public final long address;
    public final long fileOffset;
    public final int opcode;
    public final byte[] rawBytes;
    public final String mnemonic;
    public final String fullAsm;
    public final boolean isThumb;
    /** Resolved direct branch or call target, or -1 when not a literal branch. */
    public final long branchTarget;
    public final String hexBytes;

    public ArmInstruction(long address, long fileOffset, int opcode, byte[] rawBytes,
                          String mnemonic, String fullAsm, boolean isThumb,
                          long branchTarget, String hexBytes) {
        this.address = address;
        this.fileOffset = fileOffset;
        this.opcode = opcode;
        this.rawBytes = rawBytes == null ? null : rawBytes.clone();
        this.mnemonic = mnemonic;
        this.fullAsm = fullAsm;
        this.isThumb = isThumb;
        this.branchTarget = branchTarget;
        this.hexBytes = hexBytes == null ? "" : hexBytes;
    }

    public String getHexBytes() {
        return hexBytes;
    }
}
