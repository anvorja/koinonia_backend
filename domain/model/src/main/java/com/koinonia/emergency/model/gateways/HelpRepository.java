package com.koinonia.emergency.model.gateways;

import com.koinonia.emergency.model.Answer;
import com.koinonia.emergency.model.Mission;
import com.koinonia.emergency.model.Offer;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** What people wrote in an emergency. All of it is erased some days after it ends. */
public interface HelpRepository {
    void save(Answer answer);

    Optional<Answer> findAnswer(UUID emergencyId, UUID accountId);

    /** Oldest first. */
    List<Answer> findAnswers(UUID emergencyId);

    void deleteAnswer(UUID emergencyId, UUID accountId);

    void save(Offer offer);

    Optional<Offer> findOffer(UUID emergencyId, UUID accountId);

    List<Offer> findOffers(UUID emergencyId);

    void deleteOffer(UUID emergencyId, UUID accountId);

    void add(Mission mission);

    boolean update(Mission mission);

    Optional<Mission> findMission(UUID id);

    List<Mission> findMissions(UUID emergencyId);

    List<Mission> findOpenMissionsOf(UUID helperId);

    /** Answers, offers, missions and who was in the team. */
    void erase(UUID emergencyId);

    /** Everything about one person, in every emergency. */
    void eraseAccount(UUID accountId);

    /** Emergencies where this person wrote something or goes to help. */
    List<UUID> findEmergenciesOf(UUID accountId);
}
