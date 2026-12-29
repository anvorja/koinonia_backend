package com.koinonia.access;

import java.util.List;
import java.util.UUID;

/** Public API of the access module: everyone who belongs to the community, for what nobody should miss. */
public interface Community {
    List<UUID> everyone();
}
