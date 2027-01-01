package io.github.abdurazaaqmohammed.app;

/** Bind-point holder for ui/ families: static read-only access to family port getters. Composition root stays ServiceBridge.services(); ui files read domain ports here. */
public final class UiPortsCompare {
    private UiPortsCompare() {}
    public static io.github.abdurazaaqmohammed.domain.compare.rules.CompareRules compareRules() { return ServiceBridge.services().compareRules(); }
    public static io.github.abdurazaaqmohammed.domain.compare.dex.DexExportPort compareDexExport() { return ServiceBridge.services().compareDexExport(); }
    public static io.github.abdurazaaqmohammed.domain.compare.zip.ZipComparePort compareZipDiff() { return ServiceBridge.services().compareZipDiff(); }
    public static io.github.abdurazaaqmohammed.domain.compare.elf.ElfComparePort compareElfDiff() { return ServiceBridge.services().compareElfDiff(); }
    public static io.github.abdurazaaqmohammed.domain.compare.dex.DexComparePort compareDexDiff() { return ServiceBridge.services().compareDexDiff(); }
    public static io.github.abdurazaaqmohammed.domain.compare.text.TextComparePort compareTextDiff() { return ServiceBridge.services().compareTextDiff(); }
    public static io.github.abdurazaaqmohammed.domain.compare.hex.HexComparePort compareHexDiff() { return ServiceBridge.services().compareHexDiff(); }
    public static io.github.abdurazaaqmohammed.domain.compare.arsc.ArscComparePort compareArscDiff() { return ServiceBridge.services().compareArscDiff(); }
    public static io.github.abdurazaaqmohammed.domain.compare.axml.AxmlComparePort compareAxmlDiff() { return ServiceBridge.services().compareAxmlDiff(); }
}
