package com.koinonia.emergency.usecase;

import com.koinonia.emergency.model.Answer;
import com.koinonia.emergency.model.Bulletin;
import com.koinonia.emergency.model.Emergency;
import com.koinonia.emergency.model.EmergencyEvent;
import com.koinonia.emergency.model.Mission;
import com.koinonia.emergency.model.Offer;
import com.koinonia.emergency.model.gateways.EmergencyRepository;
import com.koinonia.emergency.model.gateways.HelpRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

final class InMemoryEmergencies implements EmergencyRepository, HelpRepository {
    final Map<UUID, Emergency> kept = new LinkedHashMap<>();
    final List<Bulletin> bulletins = new ArrayList<>();
    final List<Key> team = new ArrayList<>();
    final List<EmergencyEvent> events = new ArrayList<>();
    final Map<Key, Answer> answers = new LinkedHashMap<>();
    final Map<Key, Offer> offers = new LinkedHashMap<>();
    final Map<UUID, Mission> missions = new LinkedHashMap<>();

    @Override
    public void add(Emergency emergency) {
        kept.put(emergency.id(), emergency);
    }

    @Override
    public boolean update(Emergency emergency) {
        return kept.replace(emergency.id(), emergency).version() == emergency.version() - 1;
    }

    @Override
    public Optional<Emergency> find(UUID id) {
        return Optional.ofNullable(kept.get(id));
    }

    @Override
    public Optional<Emergency> findForChange(UUID id) {
        return find(id);
    }

    @Override
    public List<Emergency> findAll() {
        return List.copyOf(kept.values());
    }

    @Override
    public void add(Bulletin bulletin) {
        bulletins.add(bulletin);
    }

    @Override
    public List<Bulletin> findBulletins(Collection<UUID> emergencyIds) {
        return bulletins.stream().filter(each -> emergencyIds.contains(each.emergencyId())).toList();
    }

    @Override
    public List<UUID> findTeam(UUID emergencyId) {
        return team.stream().filter(each -> each.emergency().equals(emergencyId)).map(Key::account).toList();
    }

    @Override
    public boolean addToTeam(UUID emergencyId, UUID accountId) {
        final Key key = new Key(emergencyId, accountId);
        return !team.contains(key) && team.add(key);
    }

    @Override
    public boolean removeFromTeam(UUID emergencyId, UUID accountId) {
        return team.remove(new Key(emergencyId, accountId));
    }

    @Override
    public void log(EmergencyEvent event) {
        events.add(event);
    }

    @Override
    public List<UUID> findToErase(Instant closedBefore) {
        return kept.values().stream().filter(each -> !each.isOpen() && each.closedAt().isBefore(closedBefore))
                .map(Emergency::id).filter(id -> !findAnswers(id).isEmpty()).toList();
    }

    @Override
    public void save(Answer answer) {
        answers.put(new Key(answer.emergencyId(), answer.accountId()), answer);
    }

    @Override
    public Optional<Answer> findAnswer(UUID emergencyId, UUID accountId) {
        return Optional.ofNullable(answers.get(new Key(emergencyId, accountId)));
    }

    @Override
    public List<Answer> findAnswers(UUID emergencyId) {
        return answers.values().stream().filter(each -> each.emergencyId().equals(emergencyId)).toList();
    }

    @Override
    public void deleteAnswer(UUID emergencyId, UUID accountId) {
        answers.remove(new Key(emergencyId, accountId));
    }

    @Override
    public void save(Offer offer) {
        offers.put(new Key(offer.emergencyId(), offer.accountId()), offer);
    }

    @Override
    public Optional<Offer> findOffer(UUID emergencyId, UUID accountId) {
        return Optional.ofNullable(offers.get(new Key(emergencyId, accountId)));
    }

    @Override
    public List<Offer> findOffers(UUID emergencyId) {
        return offers.values().stream().filter(each -> each.emergencyId().equals(emergencyId)).toList();
    }

    @Override
    public void deleteOffer(UUID emergencyId, UUID accountId) {
        offers.remove(new Key(emergencyId, accountId));
    }

    @Override
    public void add(Mission mission) {
        missions.put(mission.id(), mission);
    }

    @Override
    public boolean update(Mission mission) {
        return missions.replace(mission.id(), mission).version() == mission.version() - 1;
    }

    @Override
    public Optional<Mission> findMission(UUID id) {
        return Optional.ofNullable(missions.get(id));
    }

    @Override
    public List<Mission> findMissions(UUID emergencyId) {
        return missions.values().stream().filter(each -> each.emergencyId().equals(emergencyId)).toList();
    }

    @Override
    public List<Mission> findOpenMissionsOf(UUID helperId) {
        return missions.values().stream().filter(each -> each.isOpen() && each.helpers().contains(helperId)).toList();
    }

    @Override
    public void erase(UUID emergencyId) {
        answers.keySet().removeIf(each -> each.emergency().equals(emergencyId));
        offers.keySet().removeIf(each -> each.emergency().equals(emergencyId));
        missions.values().removeIf(each -> each.emergencyId().equals(emergencyId));
        team.removeIf(each -> each.emergency().equals(emergencyId));
    }

    @Override
    public void eraseAccount(UUID accountId) {
        answers.keySet().removeIf(each -> each.account().equals(accountId));
        offers.keySet().removeIf(each -> each.account().equals(accountId));
        missions.values().removeIf(each -> isIn(each, accountId));
        team.removeIf(each -> each.account().equals(accountId));
    }

    @Override
    public List<UUID> findEmergenciesOf(UUID accountId) {
        return Stream.concat(Stream.concat(answers.keySet().stream(), offers.keySet().stream())
                        .filter(each -> each.account().equals(accountId)).map(Key::emergency),
                missions.values().stream().filter(each -> isIn(each, accountId)).map(Mission::emergencyId))
                .distinct().toList();
    }

    private static boolean isIn(Mission mission, UUID accountId) {
        return mission.accountId().equals(accountId) || mission.helpers().contains(accountId);
    }

    record Key(UUID emergency, UUID account) {
    }
}
