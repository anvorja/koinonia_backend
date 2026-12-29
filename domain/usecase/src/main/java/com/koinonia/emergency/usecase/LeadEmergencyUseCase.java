package com.koinonia.emergency.usecase;

import com.koinonia.access.Community;
import com.koinonia.access.Identity;
import com.koinonia.emergency.model.Answer;
import com.koinonia.emergency.model.Bulletin;
import com.koinonia.emergency.model.Emergency;
import com.koinonia.emergency.model.EmergencyEvent;
import com.koinonia.emergency.model.EmergencyException;
import com.koinonia.emergency.model.Mission;
import com.koinonia.emergency.model.Offer;
import com.koinonia.emergency.model.gateways.EmergencyRepository;
import com.koinonia.emergency.model.gateways.HelpRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.shared.UnitOfWork;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/** For the pastors and those they authorize: start it, inform, see who needs help and send people. */
public class LeadEmergencyUseCase {
    private final KeepEmergencyUseCase keep;
    private final Community community;
    private final EmergencyRepository emergencies;
    private final HelpRepository help;
    private final UnitOfWork unitOfWork;

    public LeadEmergencyUseCase(KeepEmergencyUseCase keep, Community community, EmergencyRepository emergencies,
                                HelpRepository help, UnitOfWork unitOfWork) {
        this.keep = keep;
        this.community = community;
        this.emergencies = emergencies;
        this.help = help;
        this.unitOfWork = unitOfWork;
    }

    /** The ones this person leads. */
    public List<Emergency> led(String subject) {
        final UUID caller = keep.requireOpener(subject);
        return emergencies.findAll().stream().filter(each -> keep.isResponsible(caller, each.id())).toList();
    }

    public UUID open(String subject, String title, String zone, String closedZones, String message) {
        final UUID caller = keep.requireOpener(subject);
        final Emergency emergency = Emergency.open(title, zone, closedZones, caller, keep.now());
        final Bulletin first = Bulletin.write(emergency.id(), message, false, null, null, caller, keep.now());
        unitOfWork.run(() -> {
            if (emergencies.findAll().stream().filter(Emergency::isOpen).count() >= Emergency.MAX_OPEN) {
                throw EmergencyException.tooMany();
            }
            emergencies.add(emergency);
            emergencies.add(first);
            if (!keep.isPastor(caller)) {
                emergencies.addToTeam(emergency.id(), caller);
            }
            keep.log(emergency.id(), EmergencyEvent.Kind.OPENED, caller);
            keep.tell(NoticeKind.EMERGENCY, community.everyone(), caller);
            return emergency;
        });
        return emergency.id();
    }

    /** @param tellAll whether it is worth a notice for everyone */
    public void inform(String subject, UUID id, String text, boolean official, String source, String link,
                       boolean tellAll) {
        final UUID caller = keep.requireResponsible(subject, id);
        final Bulletin bulletin = Bulletin.write(id, text, official, source, link, caller, keep.now());
        unitOfWork.run(() -> {
            keep.change(id);
            emergencies.add(bulletin);
            keep.log(id, EmergencyEvent.Kind.PUBLISHED, caller);
            if (tellAll) {
                keep.tell(NoticeKind.EMERGENCY, community.everyone(), caller);
            }
            return bulletin;
        });
    }

    public void avoid(String subject, UUID id, String closedZones, int version) {
        final UUID caller = keep.requireResponsible(subject, id);
        unitOfWork.run(() -> {
            update(keep.change(id).avoid(closedZones, version));
            keep.log(id, EmergencyEvent.Kind.ZONES_CHANGED, caller);
            help.findMissions(id).stream().filter(Mission::isOpen)
                    .forEach(each -> keep.tell(NoticeKind.EMERGENCY_CHANGED, each.helpers(), caller));
            return id;
        });
    }

    public void close(String subject, UUID id, int version) {
        final UUID caller = keep.requireResponsible(subject, id);
        unitOfWork.run(() -> {
            final Emergency current = keep.change(id);
            final List<Answer> answers = help.findAnswers(id);
            update(current.close(new Emergency.Summary((int) answers.stream().filter(Answer::isWell).count(),
                    (int) answers.stream().filter(each -> !each.isWell()).count(),
                    (int) answers.stream().filter(Answer::helped).count(),
                    answers.stream().mapToInt(Answer::people).sum(), help.findOffers(id).size()), version,
                    keep.now()));
            help.findMissions(id).stream().filter(Mission::isOpen).forEach(each -> keep.cancel(each, caller));
            keep.log(id, EmergencyEvent.Kind.CLOSED, caller);
            return id;
        });
    }

    /** Only a pastor decides who else sees who asked for help. */
    public void letIn(String subject, UUID id, UUID accountId) {
        final UUID caller = keep.requirePastor(subject);
        unitOfWork.run(() -> {
            keep.change(id);
            if (!keep.isTrusted(accountId)) {
                throw EmergencyException.invalid("Primero autoriza a esa persona en «Tareas delicadas».");
            }
            if (emergencies.addToTeam(id, accountId)) {
                keep.log(id, EmergencyEvent.Kind.TEAM_ADDED, caller);
                keep.tell(NoticeKind.EMERGENCY_HELP, List.of(accountId), caller);
            }
            return id;
        });
    }

    public void takeOut(String subject, UUID id, UUID accountId) {
        final UUID caller = keep.requirePastor(subject);
        unitOfWork.run(() -> {
            keep.change(id);
            if (emergencies.removeFromTeam(id, accountId)) {
                keep.log(id, EmergencyEvent.Kind.TEAM_REMOVED, caller);
            }
            return id;
        });
    }

    public Board board(String subject, UUID id) {
        final UUID caller = keep.requireResponsible(subject, id);
        final Emergency emergency = emergencies.find(id).orElseThrow(EmergencyException::notFound);
        final List<Answer> answers = help.findAnswers(id);
        final List<Offer> offers = help.findOffers(id);
        final List<Mission> missions = help.findMissions(id);
        final List<UUID> team = emergencies.findTeam(id);
        final boolean open = emergency.isOpen();
        final boolean pastor = keep.isPastor(caller);
        final List<UUID> helpers = open ? keep.helpers() : List.of();
        final List<UUID> trusted = open && pastor ? keep.trusted() : List.of();
        return new Board(emergency, emergencies.findBulletins(List.of(id)), answers, offers, missions, team, helpers,
                trusted, pastor, keep.names(Stream.of(answers.stream().map(Answer::accountId),
                        offers.stream().map(Offer::accountId), missions.stream().flatMap(each ->
                                each.helpers().stream()), team.stream(), helpers.stream(), trusted.stream())
                .flatMap(each -> each).toList()));
    }

    /** @param safe the place is not in a closed zone */
    public void send(String subject, UUID id, UUID accountId, Collection<UUID> helpers, boolean safe) {
        final UUID caller = keep.requireResponsible(subject, id);
        final Mission mission = Mission.send(id, accountId, helpers == null ? null : List.copyOf(helpers), safe,
                keep.now());
        unitOfWork.run(() -> {
            // First the clearances, always in the same order: taking one away waits, and nobody waits for ever.
            if (!mission.helpers().stream().sorted().allMatch(each -> keep.mayGo(each, accountId))) {
                throw EmergencyException.cannotGo();
            }
            keep.change(id);
            help.findAnswer(id, accountId).filter(Answer::waits).orElseThrow(EmergencyException::changed);
            if (keep.openMission(id, accountId).isPresent()) {
                throw EmergencyException.alreadySent();
            }
            help.add(mission);
            keep.log(id, EmergencyEvent.Kind.SENT, caller);
            keep.tell(NoticeKind.EMERGENCY_TASK, mission.helpers(), caller);
            return mission;
        });
    }

    public void callOff(String subject, UUID id, UUID missionId) {
        final UUID caller = keep.requireResponsible(subject, id);
        unitOfWork.run(() -> {
            keep.change(id);
            final Mission mission = help.findMission(missionId).filter(each -> each.emergencyId().equals(id))
                    .orElseThrow(EmergencyException::notFound);
            keep.cancel(mission, caller);
            if (mission.isGoing()) {
                keep.tell(NoticeKind.EMERGENCY_CHANGED, List.of(mission.accountId()), caller);
            }
            return id;
        });
    }

    /** @return how many emergencies forgot what people wrote */
    public int eraseOld() {
        final List<UUID> old = emergencies.findToErase(keep.now().minus(Emergency.KEPT));
        old.forEach(id -> unitOfWork.run(() -> {
            help.erase(id);
            keep.log(id, EmergencyEvent.Kind.ERASED, null);
            return id;
        }));
        return old.size();
    }

    private void update(Emergency emergency) {
        if (!emergencies.update(emergency)) {
            throw EmergencyException.changed();
        }
    }

    /**
     * @param helpers who may be sent
     * @param trusted who a pastor may let in; empty for the rest
     * @param pastor  whether the caller decides about the team
     */
    public record Board(Emergency emergency, List<Bulletin> bulletins, List<Answer> answers, List<Offer> offers,
                        List<Mission> missions, List<UUID> team, List<UUID> helpers, List<UUID> trusted,
                        boolean pastor, Map<UUID, Identity> names) {
    }
}
