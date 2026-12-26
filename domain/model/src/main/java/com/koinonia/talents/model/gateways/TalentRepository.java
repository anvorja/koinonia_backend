package com.koinonia.talents.model.gateways;

import com.koinonia.talents.model.Talent;
import com.koinonia.talents.model.TalentReview;
import com.koinonia.talents.model.TalentSearch;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TalentRepository {
    void add(Talent talent);

    /** @return {@code false}, without changing anything, when it changed before */
    boolean update(Talent talent);

    void delete(UUID id);

    void deleteAll(UUID accountId);

    Optional<Talent> findById(UUID id);

    List<Talent> findByAccount(UUID accountId);

    /** In a fixed order that favors nobody. It does not know who may be seen: ask before showing them. */
    List<Talent> search(TalentSearch search, UUID after, int limit);

    /** Those that wait for the church. */
    List<Talent> findAsked(int limit);

    void record(TalentReview review);
}
