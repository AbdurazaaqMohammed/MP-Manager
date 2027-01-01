package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceLocator.get(); ui files read domain ports here. */
public final class UiPortsCompare {
    private UiPortsCompare() {}
    public static io.github.abdurazaaqmohammed.domain.compare.rules.CompareRules compareRules() { return ServiceLocator.get().compareRules(); }
    public static io.github.abdurazaaqmohammed.domain.compare.dex.DexExportPort compareDexExport() { return ServiceLocator.get().compareDexExport(); }
    public static io.github.abdurazaaqmohammed.domain.compare.zip.ZipComparePort compareZipDiff() { return ServiceLocator.get().compareZipDiff(); }
    public static io.github.abdurazaaqmohammed.domain.compare.elf.ElfComparePort compareElfDiff() { return ServiceLocator.get().compareElfDiff(); }
    public static io.github.abdurazaaqmohammed.domain.compare.dex.DexComparePort compareDexDiff() { return ServiceLocator.get().compareDexDiff(); }
    public static io.github.abdurazaaqmohammed.domain.compare.text.TextComparePort compareTextDiff() { return ServiceLocator.get().compareTextDiff(); }
    public static io.github.abdurazaaqmohammed.domain.compare.hex.HexComparePort compareHexDiff() { return ServiceLocator.get().compareHexDiff(); }
    public static io.github.abdurazaaqmohammed.domain.compare.arsc.ArscComparePort compareArscDiff() { return ServiceLocator.get().compareArscDiff(); }
    public static io.github.abdurazaaqmohammed.domain.compare.axml.AxmlComparePort compareAxmlDiff() { return ServiceLocator.get().compareAxmlDiff(); }
}
