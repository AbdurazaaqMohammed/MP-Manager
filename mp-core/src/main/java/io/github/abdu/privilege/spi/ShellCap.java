/*
 * Privilege layer — service provider interface.
 */
package io.github.abdu.privilege.spi;

import io.github.abdu.privilege.api.ShellSession;

/** Backend can execute shell commands. */
public interface ShellCap extends Capability {
    ShellSession openShell();
}
