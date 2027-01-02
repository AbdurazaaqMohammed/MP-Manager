package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import io.github.abdu.domain.files.BackupOpenPolicy;

/** Unit tests for BackupOpenPolicy backup-name and original-format predicates. */
public class BackupOpenPolicyTest {

    @Test
    public void backup_name_recognition() {
        assertEquals(true, BackupOpenPolicy.isBackupName("app.bak"));
        assertEquals(true, BackupOpenPolicy.isBackupName("app.BAK"));
        assertEquals(false, BackupOpenPolicy.isBackupName("app.zip"));
        assertEquals(false, BackupOpenPolicy.isBackupName(null));
        assertEquals("com.example.app", BackupOpenPolicy.originalName("com.example.app.bak"));
        assertEquals("x.zip", BackupOpenPolicy.originalName("x.zip"));
        assertEquals("noext", BackupOpenPolicy.originalName("noext"));
    }

    @Test
    public void original_format_detection() {
        assertEquals(true, BackupOpenPolicy.hasOriginalFormat("app.apk"));
        assertEquals(true, BackupOpenPolicy.hasOriginalFormat("module.dex"));
        assertEquals(true, BackupOpenPolicy.hasOriginalFormat("app.txt"));
        assertEquals(true, BackupOpenPolicy.hasOriginalFormat("backup.bak"));
        assertEquals(false, BackupOpenPolicy.hasOriginalFormat("app.unknownxyz"));
    }
}
