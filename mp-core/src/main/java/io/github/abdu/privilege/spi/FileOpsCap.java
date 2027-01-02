/*
 * Privilege layer — service provider interface.
 */
package io.github.abdu.privilege.spi;

import io.github.abdu.privilege.api.FileOpsSession;
import android.content.Context;

/** Backend can perform elevated file operations. */
public interface FileOpsCap extends Capability {
    FileOpsSession openFileOps(Context context);
}
