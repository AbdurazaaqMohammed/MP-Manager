package io.github.abdurazaaqmohammed.re.api;

import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmFunction;

import java.util.Locale;

public class Arm64Function {
    public String name;
    public String demangledName;
    public long vaddr;
    public long fileOffset;
    public long size;
    public String bindName;
    public boolean isExported;
    public boolean isArm32;
    public boolean isThumb;
    public boolean hasSymbol;
    public boolean isPltStub;

    public int getInstructionCount() {
        int divisor = isThumb ? 2 : 4;
        return (int) (Math.max(0, size) / divisor);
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
        return new ArmFunction(name, demangledName, vaddr, fileOffset, size, bindName,
                isExported, isArm32, isThumb, hasSymbol, isPltStub).getSubtitle();
    }
}
