package io.github.abdurazaaqmohammed.ui.system;

import static org.junit.Assert.assertEquals;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import io.github.abdu.ui.system.BatteryMonitorHelper;

public class BatteryMonitorHelperTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private String missing() throws Exception {
        return new java.io.File(folder.getRoot(), "missing_" + Math.random()).getAbsolutePath();
    }

    private String withContent(String name, String content) throws Exception {
        java.io.File f = new java.io.File(folder.getRoot(), name);
        java.nio.file.Files.write(f.toPath(), content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return f.getAbsolutePath();
    }

    @Test
    public void bmValueUsedNoSysfs() throws Exception {
        int result = BatteryMonitorHelper.readCurrentMa(
                -1234567, new String[]{missing(), missing()}, true);
        assertEquals(1234, result);
    }

    @Test
    public void bmValueNegativeSignWhenDischarging() throws Exception {
        int result = BatteryMonitorHelper.readCurrentMa(
                -1234567, new String[]{missing(), missing()}, false);
        assertEquals(-1234, result);
    }

    @Test
    public void charging20mA4350mV() {
        assertEquals("34.5\u00B0C  20 mA (0.1W)",
                BatteryMonitorHelper.formatBatteryStatus(34.5f, 20, 4350));
    }

    @Test
    public void voltZeroDefaults4000mV() {
        assertEquals("25.0\u00B0C  100 mA (0.4W)",
                BatteryMonitorHelper.formatBatteryStatus(25.0f, 100, 0));
    }

    @Test
    public void sysfsFallbackWhenZero() throws Exception {
        int result = BatteryMonitorHelper.readCurrentMa(
                0, new String[]{withContent("cur0", "20000\n"), missing()}, true);
        assertEquals(20, result);
    }

    @Test
    public void sysfsFallbackWhenMinValue() throws Exception {
        int result = BatteryMonitorHelper.readCurrentMa(
                Integer.MIN_VALUE, new String[]{missing(), withContent("cur1", "987654")}, false);
        assertEquals(-987, result);
    }

    @Test
    public void smallValueNoScale() throws Exception {
        int result = BatteryMonitorHelper.readCurrentMa(
                500, new String[]{missing(), missing()}, true);
        assertEquals(500, result);
    }

    @Test
    public void unreadablePathsYieldZero() throws Exception {
        int result = BatteryMonitorHelper.readCurrentMa(
                0, new String[]{missing(), missing()}, false);
        assertEquals(0, result);
    }

    @Test
    public void whitespaceTrimmed() throws Exception {
        int result = BatteryMonitorHelper.readCurrentMa(
                0, new String[]{withContent("cur2", "  15000 \n"), missing()}, false);
        assertEquals(-15, result);
    }

    @Test
    public void sysfsValueOver10000ScaledFromSysfs() throws Exception {
        int result = BatteryMonitorHelper.readCurrentMa(
                0, new String[]{withContent("cur3", "98765"), missing()}, true);
        assertEquals(98, result);
    }

    @Test
    public void largeVoltNoWattsOverflow() {
        assertEquals("40.0\u00B0C  5000 mA (21.8W)",
                BatteryMonitorHelper.formatBatteryStatus(40.0f, 5000, 4350));
    }
}
