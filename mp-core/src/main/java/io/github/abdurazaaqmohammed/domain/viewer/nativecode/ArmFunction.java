package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import java.util.Locale;

/** ARM or Thumb function entry with symbol and file-offset metadata. */
public final class ArmFunction {
    public final String name;
    public final String demangledName;
    public final long vaddr;
    public final long fileOffset;
    public final long size;
    public final String bindName;
    public final boolean isExported;
    public final boolean isArm32;
    public final boolean isThumb;
    public final boolean hasSymbol;
    public final boolean isPltStub;

    public ArmFunction(String name, String demangledName, long vaddr, long fileOffset,
                       long size, String bindName, boolean isExported, boolean isArm32,
                       boolean isThumb, boolean hasSymbol, boolean isPltStub) {
        this.name = name;
        this.demangledName = demangledName;
        this.vaddr = vaddr;
        this.fileOffset = fileOffset;
        this.size = size;
        this.bindName = bindName;
        this.isExported = isExported;
        this.isArm32 = isArm32;
        this.isThumb = isThumb;
        this.hasSymbol = hasSymbol;
        this.isPltStub = isPltStub;
    }

    /** Builds a synthetic unnamed or symbol-only function entry. */
    public ArmFunction(long vaddr, long fileOffset, long size, String name) {
        this(name, null, vaddr, fileOffset, size, "LOCAL",
                false, false, false, false, false);
    }

    public int getInstructionCount() {
        int divisor = isThumb ? 2 : 4;
        return (int) (Math.max(0L, size) / divisor);
    }

    public String getFormattedAddress() {
        return String.format(Locale.ROOT, "0x%08X", vaddr);
    }

    public String getFormattedOffset() {
        return String.format(Locale.ROOT, "0x%08X", fileOffset);
    }

    public String getDisplayName() {
        return (demangledName != null && !demangledName.isEmpty()) ? demangledName : name;
    }

    public String getSubtitle() {
        String archMode = isArm32 ? (isThumb ? " · Thumb" : " · A32") : "";
        String base = String.format(Locale.ROOT, "%s · Off: %s · %d B%s · %s",
                getFormattedAddress(), getFormattedOffset(), size, archMode,
                bindName != null ? bindName : "LOCAL");
        if (demangledName != null && !demangledName.equals(name)) {
            return name + "\n" + base;
        }
        return base;
    }
}
