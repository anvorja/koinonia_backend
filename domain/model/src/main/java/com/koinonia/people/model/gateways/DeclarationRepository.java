package com.koinonia.people.model.gateways;

import com.koinonia.people.model.Declaration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeclarationRepository {
    Optional<Declaration> find(UUID accountId);

    /** Oldest first, so nobody is left behind. */
    List<Declaration> findOpen(int limit);

    /** @return {@code false} when it is not the next version of the stored one */
    boolean save(Declaration declaration);

    /** @return {@code false} when it was answered or sent again in the meantime */
    boolean reject(Declaration declaration, UUID answeredBy);

    /** The office accepted it. @return {@code false} when it was answered or sent again in the meantime */
    boolean accept(Declaration declaration);

    void delete(UUID accountId);
}
