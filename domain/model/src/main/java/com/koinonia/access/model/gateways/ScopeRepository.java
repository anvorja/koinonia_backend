package com.koinonia.access.model.gateways;

import com.koinonia.access.model.Scope;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Only open scopes are found: a closed one stays stored for the record of roles. */
public interface ScopeRepository {
    List<Scope> findAll();

    List<Scope> findAll(Collection<UUID> ids);

    /** Fails when another open one of the same kind has that name. */
    void save(Scope scope, UUID createdBy, Instant when);

    /** Fails like {@link #save}. */
    void rename(UUID id, String name);

    void close(UUID id, UUID closedBy, Instant when);
}
