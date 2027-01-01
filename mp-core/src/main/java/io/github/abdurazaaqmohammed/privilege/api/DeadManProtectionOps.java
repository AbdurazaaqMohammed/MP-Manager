package io.github.abdurazaaqmohammed.privilege.api;

import androidx.annotation.NonNull;
import io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager.OperationType;

/** Text builders for Dead Man risk summaries and operation descriptions. */
public final class DeadManProtectionOps {

    private DeadManProtectionOps() {
    }

    @NonNull
    public static String buildSummaryText(@NonNull OperationType op,
                                           boolean dfrootCritical,
                                           @NonNull Iterable<String> reasons) {
        StringBuilder sb = new StringBuilder();
        if (dfrootCritical) {
            sb.append("CRITICAL SYSTEM PROTECTION (DFRoot / Dead Man)\n");
        } else {
            sb.append("DEAD MAN SAFETY WARNING\n");
        }
        sb.append("Action: ").append(describeOp(op)).append('\n');
        int count = 0;
        for (String r : reasons) {
            if (count >= 4) {
                sb.append("• Additional risk rules triggered...\n");
                break;
            }
            sb.append("• ").append(r).append('\n');
            count++;
        }
        return sb.toString().trim();
    }

    @NonNull
    public static String describeOp(@NonNull OperationType op) {
        return switch (op) {
            case DELETE -> "Delete / wipe critical path";
            case WRITE_OR_MODIFY -> "Write / overwrite protected file";
            case RENAME_OR_MOVE -> "Move / rename protected path";
            case PERMISSIONS_OR_OWNER -> "Change permissions / ownership on protected path";
            case FLASH_PARTITION -> "Flash image to raw block partition";
            case MOUNT_SYSTEM -> "Mount / remount system or image";
            case REBOOT_CRITICAL -> "Device reboot / power state change";
            case SHELL_COMMAND -> "Execute high-risk shell command or script";
        };
    }
}