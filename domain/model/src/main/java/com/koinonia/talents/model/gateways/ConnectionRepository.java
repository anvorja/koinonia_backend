package com.koinonia.talents.model.gateways;

import com.koinonia.talents.model.Connection;
import com.koinonia.talents.model.ConnectionStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConnectionRepository {
    /** @return {@code false} when one of them was already waiting for the other */
    boolean add(Connection connection);

    /** @return {@code false}, without changing anything, when it no longer had that status */
    boolean update(Connection connection, ConnectionStatus expected);

    Optional<Connection> findById(UUID id);

    /** Newest first. */
    List<Connection> findByPerson(UUID accountId, int limit);

    /** In either direction. */
    List<Connection> findBetween(UUID one, UUID other);

    void deleteAll(UUID accountId);
}
