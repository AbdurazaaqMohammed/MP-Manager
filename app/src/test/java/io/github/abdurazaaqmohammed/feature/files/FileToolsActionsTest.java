package io.github.abdurazaaqmohammed.feature.files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.feature.files.FileToolsActions;

public class FileToolsActionsTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void swapExchangesBothNamesAndContents() throws Exception {
        File first = write("alpha.txt", "first");
        File second = write("beta.txt", "second");
        FileToolsActions.swapFileNames(first, second);
        File alpha = new File(temp.getRoot(), "alpha.txt");
        File beta = new File(temp.getRoot(), "beta.txt");
        assertTrue(alpha.isFile());
        assertTrue(beta.isFile());
        assertEquals("second", Files.readString(alpha.toPath(), StandardCharsets.UTF_8));
        assertEquals("first", Files.readString(beta.toPath(), StandardCharsets.UTF_8));
    }

    @Test
    public void swapRefusesDifferentFolders() throws Exception {
        File folder = temp.newFolder("other");
        File a = write("a.txt", "a");
        File b = new File(folder, "b.txt");
        Files.write(b.toPath(), "b".getBytes(StandardCharsets.UTF_8));
        try {
            FileToolsActions.swapFileNames(a, b);
            fail("Cross-folder swap must be rejected");
        } catch (Exception expected) {
            assertTrue(a.isFile());
            assertTrue(b.isFile());
        }
    }

    @Test
    public void exportWritesFoldersAndFiles() throws Exception {
        File child = temp.newFolder("child");
        File file = write("payload.txt", "hello");
        List<File> entries = Arrays.asList(child, file);
        File listing = FileToolsActions.exportFileList(temp.getRoot(), entries);
        assertTrue(listing.isFile());
        String body = Files.readString(listing.toPath(), StandardCharsets.UTF_8);
        assertTrue(body.contains("payload.txt"));
        assertTrue(body.contains("child"));
        assertTrue(body.startsWith("MP Manager file list"));
    }

    @Test
    public void exportTreeWritesNestedFoldersAndFiles() throws Exception {
        File child = temp.newFolder("child");
        File nested = new File(child, "nested.txt");
        Files.write(nested.toPath(), "hi".getBytes(StandardCharsets.UTF_8));
        File file = write("payload.txt", "hello");

        File listing = FileToolsActions.exportFileList(
                temp.getRoot(),
                Arrays.asList(child, file),
                FileToolsActions.ExportFormat.TREE);
        assertTrue(listing.isFile());
        String body = Files.readString(listing.toPath(), StandardCharsets.UTF_8);
        assertTrue(body.contains("├── child/"));
        assertTrue(body.contains("│   └── nested.txt"));
        assertTrue(body.contains("└── payload.txt"));
    }

    @Test
    public void exportArchiveTableAndTree() throws Exception {
        File archive = new File(temp.getRoot(), "sample.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(archive))) {
            zos.putNextEntry(new ZipEntry("dir/sub/b.txt"));
            zos.write("bbb".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("dir/a.txt"));
            zos.write("a".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("root.txt"));
            zos.write("root".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        File table = FileToolsActions.exportArchiveFileList(
                archive, temp.getRoot(), FileToolsActions.ExportFormat.TABLE);
        assertTrue(table.isFile());
        String tableBody = Files.readString(table.toPath(), StandardCharsets.UTF_8);
        assertTrue(tableBody.startsWith("MP Manager archive file list"));
        assertTrue(tableBody.contains("dir/sub/b.txt\tFile\t"));
        assertTrue(tableBody.contains("dir/a.txt\tFile\t"));
        assertTrue(tableBody.contains("root.txt\tFile\t"));

        File tree = FileToolsActions.exportArchiveFileList(
                archive, temp.getRoot(), FileToolsActions.ExportFormat.TREE);
        assertTrue(tree.isFile());
        String treeBody = Files.readString(tree.toPath(), StandardCharsets.UTF_8);
        assertTrue(treeBody.contains("sample.zip"));
        assertTrue(treeBody.contains("├── dir/"));
        assertTrue(treeBody.contains("│   ├── sub/"));
        assertTrue(treeBody.contains("│   │   └── b.txt"));
        assertTrue(treeBody.contains("│   └── a.txt"));
        assertTrue(treeBody.contains("└── root.txt"));
    }

    @Test
    public void exportArchiveTreeKeepsEntriesThatDifferOnlyByCase() throws Exception {
        File archive = new File(temp.getRoot(), "case.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(archive))) {
            zos.putNextEntry(new ZipEntry("case/A.txt"));
            zos.write("upper".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("case/a.txt"));
            zos.write("lower".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        File tree = FileToolsActions.exportArchiveFileList(
                archive, temp.getRoot(), FileToolsActions.ExportFormat.TREE);
        String treeBody = Files.readString(tree.toPath(), StandardCharsets.UTF_8);
        assertTrue(treeBody.contains("├── A.txt"));
        assertTrue(treeBody.contains("└── a.txt"));
    }

    private File write(String name, String body) throws Exception {
        File file = new File(temp.getRoot(), name);
        Files.write(file.toPath(), body.getBytes(StandardCharsets.UTF_8));
        return file;
    }
}
