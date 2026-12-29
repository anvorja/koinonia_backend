package com.koinonia.learning.model.gateways;

import com.koinonia.learning.model.Mentor;
import com.koinonia.learning.model.Mentoring;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MentorRepository {
    /** Creates it or replaces it. @return {@code false} when it changed after the previous version */
    boolean save(Mentor mentor);

    Optional<Mentor> find(UUID accountId);

    /** Nobody else changes it until the transaction ends. */
    Optional<Mentor> findForChange(UUID accountId);

    /** The oldest first. */
    List<Mentor> findAll();

    void delete(UUID accountId);

    void add(Mentoring mentoring);

    /** @return {@code false} when it changed after the previous version */
    boolean update(Mentoring mentoring);

    Optional<Mentoring> findMentoring(UUID id);

    /** As a mentor or as who asked. The newest first. */
    List<Mentoring> findMentoringsOf(UUID accountId);

    /** For the office. The oldest first. */
    List<Mentoring> findOpenMentorings();

    /** With their trace. */
    void deleteMentoringsOf(UUID accountId);

    /** Those that closed before leave only quantities by month. @return how many */
    int forgetBefore(Instant limit);
}
