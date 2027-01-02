package io.github.abdu.util.archive;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.util.archive.ArchiveStagingSession;

public class ArchiveStagingSessionTest {

    private static List<ArchiveStagingSession.EntrySnapshot> sampleBase() {
        return Arrays.asList(
                new ArchiveStagingSession.EntrySnapshot("keep.txt", false, 9L, 1000L),
                new ArchiveStagingSession.EntrySnapshot("edit.txt", false, 2L, 1000L),
                new ArchiveStagingSession.EntrySnapshot("delete_me.txt", false, 4L, 1000L),
                new ArchiveStagingSession.EntrySnapshot("rename_me.txt", false, 10L, 1000L),
                new ArchiveStagingSession.EntrySnapshot("swap_a.txt", false, 6L, 1000L),
                new ArchiveStagingSession.EntrySnapshot("swap_b.txt", false, 6L, 1000L),
                new ArchiveStagingSession.EntrySnapshot("dir/one.txt", false, 10L, 1000L),
                new ArchiveStagingSession.EntrySnapshot("dir/two.txt", false, 10L, 1000L),
                new ArchiveStagingSession.EntrySnapshot("dropdir/child.txt", false, 10L, 1000L)
        );
    }

    private static File writeFile(File dir, String name, String content) throws IOException {
        File f = new File(dir, name);
        Files.write(f.toPath(), content.getBytes(StandardCharsets.UTF_8));
        return f;
    }

    @Test
    public void failedManifestWriteKeepsPreviousPayloadAndRevision() throws Exception {
        File tmp = Files.createTempDirectory("archive_stage_fail_").toFile();
        try {
            File zip = writeFile(tmp, "sample.zip", "base");
            File dir = new File(tmp, "session");
            ArchiveStagingSession session = new ArchiveStagingSession(
                    zip, dir, zip.length(), zip.lastModified(), null, null);
            session.stageUpsertFile("edit.txt", writeFile(tmp, "first", "before"), true, null);
            long revision = session.revision();
            assertTrue(new File(dir, "session.manifest.tmp").mkdir());
            File replacement = writeFile(tmp, "second", "after");
            org.junit.Assert.assertThrows(IOException.class,
                    () -> session.stageUpsertFile("edit.txt", replacement, true, null));
            for (ArchiveStagingSession check : List.of(session, ArchiveStagingSession.readManifest(dir))) {
                assertEquals(revision, check.revision());
                assertEquals(1, check.pendingCount());
                assertEquals("before", Files.readString(check.resolveEntry(sampleBase(), "edit.txt").stagedPayloadFile().toPath()));
            }
        } finally {
            ArchiveStagingSession.deleteRecursive(tmp);
        }
    }

    @Test
    public void repeatedEditsToSameEntryCollapseAndResolveUpdatedPayload() throws Exception {
        File tmp = Files.createTempDirectory("archive_stage_dedup_").toFile();
        try {
            File zip = writeFile(tmp, "sample.zip", "dummy-zip-bytes");
            File sessionDir = new File(tmp, "session");
            ArchiveStagingSession session = new ArchiveStagingSession(
                    zip, sessionDir, zip.length(), zip.lastModified(), null, null);

            session.stageUpsertFile("edit.txt", writeFile(tmp, "v2.txt", "v2"), true, null);
            session.stageUpsertFile("edit.txt", writeFile(tmp, "v3.txt", "v3-final"), true, null);

            assertEquals(1, session.pendingCount());
            ArchiveStagingSession.ResolvedEntry resolved = session.resolveEntry(sampleBase(), "edit.txt");
            assertNotNull(resolved);
            assertNotNull(resolved.stagedPayloadFile());
            assertEquals("v3-final", Files.readString(resolved.stagedPayloadFile().toPath(), StandardCharsets.UTF_8));
        } finally {
            ArchiveStagingSession.deleteRecursive(tmp);
        }
    }

    @Test
    public void chainedOpsAddRenameEditAndDirectoryRenameMapCorrectly() throws Exception {
        File tmp = Files.createTempDirectory("archive_stage_chain_").toFile();
        try {
            File zip = writeFile(tmp, "chain.zip", "dummy");
            ArchiveStagingSession session = new ArchiveStagingSession(
                    zip, new File(tmp, "s"), zip.length(), zip.lastModified(), null, null);

            session.stageUpsertFile("notes/draft.txt", writeFile(tmp, "d1.txt", "first"), false, null);
            session.stageRename("notes/draft.txt", "notes/final.txt", false);
            session.stageUpsertFile("notes/final.txt", writeFile(tmp, "d2.txt", "second"), false, null);
            session.stageRename("dir/", "dir_new/", true);

            List<ArchiveStagingSession.EntrySnapshot> overlay = session.applyOverlay(sampleBase());
            boolean sawFinal = false;
            boolean sawMovedChild = false;
            for (ArchiveStagingSession.EntrySnapshot s : overlay) {
                if ("notes/final.txt".equals(s.path())) sawFinal = true;
                if ("dir_new/one.txt".equals(s.path())) sawMovedChild = true;
                assertFalse("Old path dir/one.txt should not remain", "dir/one.txt".equals(s.path()));
                assertFalse("Old path notes/draft.txt should not remain", "notes/draft.txt".equals(s.path()));
            }
            assertTrue(sawFinal);
            assertTrue(sawMovedChild);

            ArchiveStagingSession.ResolvedEntry rFinal = session.resolveEntry(sampleBase(), "notes/final.txt");
            assertNotNull(rFinal);
            assertEquals("second", Files.readString(rFinal.stagedPayloadFile().toPath(), StandardCharsets.UTF_8));

            ArchiveStagingSession.ResolvedEntry rChild = session.resolveEntry(sampleBase(), "dir_new/one.txt");
            assertNotNull(rChild);
            assertEquals("dir/one.txt", rChild.originBasePath());
            assertNull(rChild.stagedPayloadFile());
        } finally {
            ArchiveStagingSession.deleteRecursive(tmp);
        }
    }

    @Test
    public void diskManifestAndOpenPanesSurviveResetUntilCacheDeleted() throws Exception {
        File tmp = Files.createTempDirectory("archive_stage_persist_").toFile();
        try {
            File root = new File(tmp, "archive_staging");
            File zip = writeFile(tmp, "persist.zip", "dummy");
            File outer = writeFile(tmp, "outer.zip", "outer");
            File sessionDir = new File(root, "abc123");

            ArchiveStagingSession session = new ArchiveStagingSession(
                    zip, sessionDir, zip.length(), zip.lastModified(),
                    outer.getAbsolutePath(), "nested/persist.zip");
            session.stageUpsertFile("added/new.txt", writeFile(tmp, "n.txt", "staged-bytes"), false, Boolean.TRUE);
            session.stageMkdir("empty_sub/");

            ArchiveStagingSession.writeOpenPanes(root, new ArchiveStagingSession.OpenPanesSnapshot(
                    zip.getAbsolutePath(), "added/", null, "", 1));

            ArchiveStagingSession restored = ArchiveStagingSession.readManifest(sessionDir);
            assertNotNull(restored);
            assertEquals(2, restored.pendingCount());
            assertEquals(outer.getAbsolutePath(), restored.outerArchivePath());
            assertEquals("nested/persist.zip", restored.outerEntryPath());
            assertTrue(restored.verifyPayloadsExist());

            ArchiveStagingSession.OpenPanesSnapshot open = ArchiveStagingSession.readOpenPanes(root);
            assertNotNull(open);
            assertEquals(zip.getAbsolutePath(), open.pane1ArchivePath());
            assertEquals("added/", open.pane1ZipPath());
            assertEquals(1, open.activePane());

            ArchiveStagingSession.deleteRecursive(root);
            assertNull(ArchiveStagingSession.readManifest(sessionDir));
            assertNull(ArchiveStagingSession.readOpenPanes(root));
        } finally {
            ArchiveStagingSession.deleteRecursive(tmp);
        }
    }

    @Test
    public void buildCommitPlanCapturesDeletesCollisionsSwapsAndPrunesNonEmptyMkdirs() throws Exception {
        File tmp = Files.createTempDirectory("archive_stage_plan_").toFile();
        try {
            File zip = writeFile(tmp, "plan.zip", "dummy");
            ArchiveStagingSession session = new ArchiveStagingSession(
                    zip, new File(tmp, "s"), zip.length(), zip.lastModified(), null, null);

            session.stageUpsertFile("edit.txt", writeFile(tmp, "e2.txt", "v2"), true, null);
            session.stageDelete("delete_me.txt", false);
            session.stageDelete("dropdir/", true);
            session.stageRename("rename_me.txt", "renamed_to.txt", false);
            session.stageUpsertFile("rename_me.txt", writeFile(tmp, "rec.txt", "fresh"), false, null);
            session.stageRename("swap_a.txt", "__tmp_swap.txt", false);
            session.stageRename("swap_b.txt", "swap_a.txt", false);
            session.stageRename("__tmp_swap.txt", "swap_b.txt", false);
            session.stageRename("dir/", "dir_renamed/", true);
            session.stageUpsertFile("dir_renamed/two.txt", writeFile(tmp, "two2.txt", "two-v2"), false, null);
            session.stageMkdir("brand_empty/");
            session.stageMkdir("non_empty_dir/");
            session.stageUpsertFile("non_empty_dir/child.txt", writeFile(tmp, "c.txt", "child"), false, null);

            ArchiveStagingSession.CommitPlan plan = session.buildCommitPlan(sampleBase());
            assertFalse(plan.isEmpty());
            assertTrue(plan.deletes().contains("delete_me.txt"));
            assertTrue(plan.deletes().contains("dropdir/child.txt"));
            assertTrue(plan.deletes().contains("dir/two.txt"));
            assertFalse("In-place edited file should not be in deletes", plan.deletes().contains("edit.txt"));

            assertEquals("renamed_to.txt", plan.renames().get("rename_me.txt"));
            assertEquals("dir_renamed/one.txt", plan.renames().get("dir/one.txt"));
            assertEquals("swap_a.txt", plan.renames().get("swap_b.txt"));
            assertEquals("swap_b.txt", plan.renames().get("swap_a.txt"));

            assertTrue(plan.upserts().containsKey("edit.txt"));
            assertTrue(plan.upserts().containsKey("rename_me.txt"));
            assertTrue(plan.upserts().containsKey("dir_renamed/two.txt"));
            assertTrue(plan.upserts().containsKey("non_empty_dir/child.txt"));

            assertTrue(plan.emptyDirs().contains("brand_empty/"));
            assertFalse("Dir with child must not emit emptyDir", plan.emptyDirs().contains("non_empty_dir/"));
        } finally {
            ArchiveStagingSession.deleteRecursive(tmp);
        }
    }

    @Test
    public void undoAndNetNoopLeavePlanEmpty() throws Exception {
        File tmp = Files.createTempDirectory("archive_stage_undo_").toFile();
        try {
            File zip = writeFile(tmp, "noop.zip", "dummy");
            ArchiveStagingSession session = new ArchiveStagingSession(
                    zip, new File(tmp, "s"), zip.length(), zip.lastModified(), null, null);

            ArchiveStagingSession.StagedOp addOp = session.stageUpsertFile(
                    "temp.txt", writeFile(tmp, "t.txt", "abc"), false, null);
            session.stageDelete("temp.txt", false);
            assertEquals(2, session.pendingCount());

            ArchiveStagingSession.CommitPlan plan = session.buildCommitPlan(sampleBase());
            assertTrue(plan.isEmpty());

            assertTrue(session.removeOpById(addOp.id()));
            assertEquals(1, session.pendingCount());
            session.clearAll();
            assertTrue(session.isEmpty());
        } finally {
            ArchiveStagingSession.deleteRecursive(tmp);
        }
    }
}
