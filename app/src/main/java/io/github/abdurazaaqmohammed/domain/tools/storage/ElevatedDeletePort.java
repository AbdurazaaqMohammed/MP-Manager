package io.github.abdurazaaqmohammed.domain.tools.storage;

import java.io.IOException;

/** Elevated delete op. The composition root binds the privilege-backed impl. */
public interface ElevatedDeletePort {
    void deleteElevated(String path) throws IOException;
}