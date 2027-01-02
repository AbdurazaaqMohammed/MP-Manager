/*
 * Privilege layer — service provider interface.
 */
package io.github.abdu.privilege.spi;

import io.github.abdu.privilege.api.InstallerSession;
import android.content.Context;

/** Backend can silently install packages. */
public interface InstallerCap extends Capability {
    InstallerSession openInstaller(Context context);
}
