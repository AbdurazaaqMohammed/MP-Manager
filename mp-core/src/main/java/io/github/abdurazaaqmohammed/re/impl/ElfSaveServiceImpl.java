package io.github.abdurazaaqmohammed.re.impl;

import java.io.File;
import java.io.IOException;
import java.util.List;

import io.github.abdurazaaqmohammed.re.api.ElfSaveService;
import io.github.abdurazaaqmohammed.re.api.ElfPatch;
import io.github.abdurazaaqmohammed.re.elf.ElfSavePipeline;

/** Default {@link ElfSaveService} backed by the re.elf save pipeline. */
final class ElfSaveServiceImpl implements ElfSaveService {

    @Override
    public File buildPatchedCopy(File source, List<ElfPatch> patches, File workDir) throws IOException {
        return ElfSavePipeline.buildPatchedCopy(source, patches, workDir);
    }

    @Override
    public Result saveWithBackup(File target, List<ElfPatch> patches, File backupDir) throws IOException {
        ElfSavePipeline.Result r = ElfSavePipeline.saveWithBackup(target, patches, backupDir);
        Result out = new Result();
        out.target = r.target;
        out.backup = r.backup;
        out.appliedCount = r.appliedCount;
        out.sha256Before = r.sha256Before;
        out.sha256After = r.sha256After;
        return out;
    }

    @Override
    public File backupFileFor(File target, File backupDir) {
        return ElfSavePipeline.backupFileFor(target, backupDir);
    }
}
