package io.github.abdurazaaqmohammed.ui.system;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Handler;
import android.view.View;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.FileReader;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * Battery monitor logic, moved verbatim from MainActivity
 * (app/src/main/java/io/github/abdurazaaqmohammed/ui/main/MainActivity.java:
 * 287-297 ticker field, 5860-5937 start/stop/read/update battery cluster).
 */
public final class BatteryMonitorHelper {

    private static final String[] SYSFS_CURRENT_PATHS = {
            "/sys/class/power_supply/battery/current_now",
            "/sys/class/power_supply/bms/current_now"
    };

    private BatteryMonitorHelper() {
    }

    /**
     * Builds the 1s battery ticker. The drawer-alive guard
     * (origin isRightDrawerOpen && !isFinishing() && !isDestroyed()) folds into
     * drawerOpenAndAlive; the origin's null-handler guard and 1000ms reschedule
     * are kept verbatim.
     */
    public static Runnable createBatteryTicker(Context host, Handler handler, TextView batteryMonitorText,
                                               BooleanSupplier drawerOpenAndAlive) {
        return new Runnable() {
            @Override
            public void run() {
                if (drawerOpenAndAlive.getAsBoolean()) {
                    updateBatteryStatus(host, batteryMonitorText);
                    if (handler != null) {
                        handler.postDelayed(this, 1000);
                    }
                }
            }
        };
    }

    /**
     * Sysfs current read + mA normalize, carved verbatim from the origin
     * readBatteryCurrent body. Paths are params (origin hardcodes the two
     * power_supply paths). Values over 10000 scale by /1000; sign follows
     * isCharging.
     */
    public static int readCurrentMa(int bmCurrent, String[] sysfsCurrentPaths, boolean isCharging) {
        int cur = bmCurrent;
        if (cur == Integer.MIN_VALUE || cur == 0) {
            try (BufferedReader reader = new BufferedReader(new FileReader(sysfsCurrentPaths[0]))) {
                String line = reader.readLine();
                if (line != null) {
                    cur = Integer.parseInt(line.trim());
                }
            } catch (Exception ignored) {
                try (BufferedReader reader = new BufferedReader(new FileReader(sysfsCurrentPaths[1]))) {
                    String line = reader.readLine();
                    if (line != null) {
                        cur = Integer.parseInt(line.trim());
                    }
                } catch (Exception ignored2) {
                }
            }
        }
        int curMa = Math.abs(cur) > 10000 ? cur / 1000 : cur;
        return isCharging ? Math.abs(curMa) : -Math.abs(curMa);
    }

    /**
     * Reads the battery current via BatteryManager, falling back to the two
     * sysfs current_now paths and the shared mA normalize.
     */
    public static int readBatteryCurrent(BatteryManager bm, boolean isCharging) {
        int cur = 0;
        if (bm != null) {
            cur = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        }
        return readCurrentMa(cur, SYSFS_CURRENT_PATHS, isCharging);
    }

    /**
     * Refreshes the battery status line from the sticky battery intent, with
     * sysfs temp/voltage fallbacks, showing the TextView when hidden.
     * Origin this→host; BATTERY_SERVICE qualified as Context.BATTERY_SERVICE.
     */
    public static void updateBatteryStatus(Context host, TextView batteryMonitorText) {
        if (batteryMonitorText == null) return;
        try {
            Intent batteryIntent = host.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (batteryIntent == null) return;
            int rawTemp = batteryIntent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
            float tempC = rawTemp / 10.0f;
            if (tempC <= 0.0f) {
                try (BufferedReader reader = new BufferedReader(new FileReader("/sys/class/power_supply/battery/temp"))) {
                    String line = reader.readLine();
                    if (line != null) {
                        int t = Integer.parseInt(line.trim());
                        tempC = t > 100 ? t / 10.0f : (float) t;
                    }
                } catch (Exception ignored) {
                }
            }
            int voltMv = batteryIntent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
            if (voltMv > 100000) voltMv /= 1000;
            if (voltMv <= 0) {
                try (BufferedReader reader = new BufferedReader(new FileReader("/sys/class/power_supply/battery/voltage_now"))) {
                    String line = reader.readLine();
                    if (line != null) {
                        int v = Integer.parseInt(line.trim());
                        voltMv = v > 100000 ? v / 1000 : v;
                    }
                } catch (Exception ignored) {
                }
            }
            int status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
            boolean isCharging = (status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL);
            BatteryManager bm = (BatteryManager) host.getSystemService(Context.BATTERY_SERVICE);
            int curMa = readBatteryCurrent(bm, isCharging);
            String text = formatBatteryStatus(tempC, curMa, voltMv);
            batteryMonitorText.setText(text);
            if (batteryMonitorText.getVisibility() != View.VISIBLE) {
                batteryMonitorText.setVisibility(View.VISIBLE);
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Kicks off the ticker: removes any pending callback, refreshes once,
     * then reschedules at 1000ms. Verbatim from the origin startBatteryMonitor
     * body with the updateBatteryStatus call routed through the helper.
     */
    public static void startBatteryMonitor(Handler handler, Runnable batteryTicker,
                                           Context host, TextView batteryMonitorText) {
        if (handler != null) {
            handler.removeCallbacks(batteryTicker);
            updateBatteryStatus(host, batteryMonitorText);
            handler.postDelayed(batteryTicker, 1000);
        }
    }

    /** Removes the pending ticker callback. Verbatim from the origin body. */
    public static void stopBatteryMonitor(Handler handler, Runnable batteryTicker) {
        if (handler != null) {
            handler.removeCallbacks(batteryTicker);
        }
    }

    /**
     * Watts compute + status text format, carved verbatim from the origin
     * updateBatteryStatus body. voltMv 0 defaults to 4000.
     */
    public static String formatBatteryStatus(float tempC, int curMa, int voltMv) {
        float watts = (Math.abs(curMa) * (voltMv > 0 ? voltMv : 4000)) / 1000000.0f;
        return String.format(Locale.US, "%.1f\u00B0C  %d mA (%.1fW)", tempC, curMa, watts);
    }
}
