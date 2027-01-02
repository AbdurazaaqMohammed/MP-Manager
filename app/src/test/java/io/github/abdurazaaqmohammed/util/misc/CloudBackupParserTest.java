package io.github.abdurazaaqmohammed.util.misc;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.util.misc.CloudBackupParser;

public class CloudBackupParserTest {

    private static final String PKG = "io.github.abdurazaaqmohammed.MPManager";

    @Test
    public void buildCommandUsesUserZeroWithoutFlag() {
        assertEquals(
                "bmgr backupnow io.github.abdurazaaqmohammed.MPManager",
                CloudBackupParser.buildCommand(PKG, 0));
    }

    @Test
    public void buildCommandAddsUserFlagForSecondaryUser() {
        assertEquals(
                "bmgr --user 10 backupnow io.github.abdurazaaqmohammed.MPManager",
                CloudBackupParser.buildCommand(PKG, 10));
    }

    @Test
    public void buildCommandQuotesUnsafePackageChars() {
        assertEquals(
                "bmgr backupnow 'bad pkg;rm'",
                CloudBackupParser.buildCommand("bad pkg;rm", 0));
    }

    @Test
    public void parsesSuccessfulPackageResult() {
        String out = "Running incremental backup for 1 requested packages.\n"
                + "Package @pm@ with result: Success\n"
                + "Package io.github.abdurazaaqmohammed.MPManager with result: Success\n"
                + "Backup finished with result: Success\n";
        CloudBackupParser.Outcome outcome = CloudBackupParser.parseBmgrOutput(PKG, 0, out, "");
        assertEquals(CloudBackupParser.Status.SUCCESS, outcome.status);
    }

    @Test
    public void doesNotTreatPmSuccessAsAppSuccessWhenTargetHasTransportError() {
        String out = "Running incremental backup for 1 requested packages.\n"
                + "Package @pm@ with result: Success\n"
                + "Package io.github.abdurazaaqmohammed.MPManager with result: Transport error\n"
                + "Backup finished with result: Transport error\n";
        CloudBackupParser.Outcome outcome = CloudBackupParser.parseBmgrOutput(PKG, 0, out, "");
        assertEquals(CloudBackupParser.Status.TRANSPORT_ERROR, outcome.status);
        assertEquals("Transport error", outcome.detail);
    }

    @Test
    public void parsesTransportRejected() {
        String out = "Package @pm@ with result: Success\n"
                + "Package io.github.abdurazaaqmohammed.MPManager with result: Transport rejected package\n";
        CloudBackupParser.Outcome outcome = CloudBackupParser.parseBmgrOutput(PKG, 0, out, "");
        assertEquals(CloudBackupParser.Status.TRANSPORT_REJECTED, outcome.status);
    }

    @Test
    public void parsesQuotaExceeded() {
        String out = "Package io.github.abdurazaaqmohammed.MPManager with result: Size quota exceeded\n";
        CloudBackupParser.Outcome outcome = CloudBackupParser.parseBmgrOutput(PKG, 0, out, "");
        assertEquals(CloudBackupParser.Status.QUOTA_EXCEEDED, outcome.status);
    }

    @Test
    public void parsesBackupNotAllowed() {
        String out = "Package io.github.abdurazaaqmohammed.MPManager with result: Backup is not allowed\n";
        CloudBackupParser.Outcome outcome = CloudBackupParser.parseBmgrOutput(PKG, 0, out, "");
        assertEquals(CloudBackupParser.Status.NOT_ALLOWED, outcome.status);
    }

    @Test
    public void parsesBackupManagerDisabled() {
        String out = "Backup Manager currently disabled\n";
        CloudBackupParser.Outcome outcome = CloudBackupParser.parseBmgrOutput(PKG, 0, out, "");
        assertEquals(CloudBackupParser.Status.BACKUP_DISABLED, outcome.status);
    }

    @Test
    public void parsesBmgrUsageAsUnsupportedOnOlderAndroid() {
        String out = "usage: bmgr [backup|restore|list|transport|run]\n";
        CloudBackupParser.Outcome outcome = CloudBackupParser.parseBmgrOutput(PKG, 1, out, "");
        assertEquals(CloudBackupParser.Status.FAILED, outcome.status);
        assertEquals("bmgr backupnow is not supported on this Android version", outcome.detail);
    }

    @Test
    public void fallsBackToStderrWhenExitNonZeroWithoutKnownLines() {
        CloudBackupParser.Outcome outcome = CloudBackupParser.parseBmgrOutput(
                PKG, 1, "", "SecurityException: caller does not hold BACKUP permission\n");
        assertEquals(CloudBackupParser.Status.FAILED, outcome.status);
        assertEquals("SecurityException: caller does not hold BACKUP permission", outcome.detail);
    }
}
