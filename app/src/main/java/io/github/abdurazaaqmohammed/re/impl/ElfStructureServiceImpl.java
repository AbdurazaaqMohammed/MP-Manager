package io.github.abdurazaaqmohammed.re.impl;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.util.List;

import io.github.abdurazaaqmohammed.re.api.ElfStructureService;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.re.api.ReHostHolder;
import io.github.abdurazaaqmohammed.re.elf.ElfCacheStore;
import io.github.abdurazaaqmohammed.re.api.ElfStructureData;
import io.github.abdurazaaqmohammed.re.api.ElfStructureReader;

/**
 * Default {@link ElfStructureService} backed by the re.elf reader and cache.
 * Header and category reads use the cache when a host shell is bound. The
 * other reads go straight to the reader.
 */
final class ElfStructureServiceImpl implements ElfStructureService {

    @Override
    public ElfStructureData.HeaderInfo readHeader(File file) throws IOException {
        ElfCacheStore cache = cache();
        if (cache != null) {
            ElfStructureData.HeaderInfo header = cache.getHeader(file);
            if (header != null) return header;
        }
        ElfStructureData.HeaderInfo header = new ElfStructureReader(file).readHeader();
        if (cache != null) cache.putHeader(file, header);
        return header;
    }

    @Override
    public List<ElfStructureData.Entry> loadCategory(File file, int category) throws IOException {
        ElfCacheStore cache = cache();
        if (cache != null) {
            List<ElfStructureData.Entry> entries = cache.getEntries(file, category);
            if (entries != null) return entries;
        }
        List<ElfStructureData.Entry> entries = new ElfStructureReader(file).loadCategory(category);
        if (cache != null) cache.putEntries(file, category, entries);
        return entries;
    }

    @Override
    public List<ElfStructureData.NoteEntry> notes(File file) throws IOException {
        return new ElfStructureReader(file).notes();
    }

    @Override
    public ElfStructureData.UnwindInfo unwind(File file) throws IOException {
        return new ElfStructureReader(file).unwind();
    }

    @Override
    public ElfStructureData.SecurityAudit securityAudit(File file) throws IOException {
        return new ElfStructureReader(file).securityAudit();
    }

    @Override
    public ElfStructureData.SnapshotInfo flutterSnapshot(File file) throws IOException {
        return new ElfStructureReader(file).flutterSnapshot();
    }

    @Override
    public List<ElfStructureData.DynamicTag> dynamicTags(File file) throws IOException {
        return new ElfStructureReader(file).dynamicTags();
    }

    /** Cache of the bound host shell, or null when no host has started. */
    private static ElfCacheStore cache() {
        Context context = hostContext();
        return context == null ? null : ElfCacheStore.get(context);
    }

    private static Context hostContext() {
        ReHost host = ReHostHolder.host();
        return host == null ? null : host.context();
    }
}
