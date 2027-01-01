package io.github.abdurazaaqmohammed.domain.network.common;

import java.util.List;

/** Catalog of the registered remote-filesystem protocols. */
public interface NetworkProtocolCatalogPort {

    /** Returns the registered protocol ids in display order. */
    List<String> ids();

    /** Returns the display info for one protocol id, or null when unknown. */
    NetworkProtocolInfo info(String protocolId);
}
