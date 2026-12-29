package com.koinonia.emergency.usecase;

import com.koinonia.access.Identity;
import com.koinonia.emergency.model.Answer;
import com.koinonia.emergency.model.Emergency;
import com.koinonia.emergency.model.EmergencyEvent;
import com.koinonia.emergency.model.EmergencyException;
import com.koinonia.emergency.model.Mission;
import com.koinonia.emergency.model.gateways.EmergencyRepository;
import com.koinonia.emergency.model.gateways.HelpRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.shared.UnitOfWork;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** For who goes. They know whom and where only when everyone accepted, and until it ends. */
public class GoToHelpUseCase {
    private final KeepEmergencyUseCase keep;
    private final EmergencyRepository emergencies;
    private final HelpRepository help;
    private final UnitOfWork unitOfWork;

    public GoToHelpUseCase(KeepEmergencyUseCase keep, EmergencyRepository emergencies, HelpRepository help,
                           UnitOfWork unitOfWork) {
        this.keep = keep;
        this.emergencies = emergencies;
        this.help = help;
        this.unitOfWork = unitOfWork;
    }

    public List<Task> mine(String subject) {
        final UUID caller = keep.requireCommunity(subject);
        return help.findOpenMissionsOf(caller).stream().flatMap(mission ->
                emergencies.find(mission.emergencyId()).filter(Emergency::isOpen).stream().flatMap(emergency ->
                        help.findAnswer(emergency.id(), mission.accountId()).stream()
                                .map(answer -> new Task(emergency, mission, answer,
                                        mission.accepted().contains(caller), keep.names(Stream.concat(
                                                mission.helpers().stream(), Stream.of(mission.accountId()))
                                        .toList()))))).toList();
    }

    public void answer(String subject, UUID missionId, boolean going) {
        final UUID caller = keep.requireCommunity(subject);
        change(caller, missionId, mission -> {
            if (going) {
                final Mission accepted = mission.accept(caller);
                keep.save(accepted, EmergencyEvent.Kind.SENT, caller);
                if (accepted.isGoing()) {
                    keep.tell(NoticeKind.EMERGENCY_CHANGED, Stream.concat(accepted.helpers().stream(),
                            Stream.of(accepted.accountId())).toList(), caller);
                }
            } else {
                keep.cancel(mission, caller);
                keep.tell(NoticeKind.EMERGENCY_HELP, keep.responsible(mission.emergencyId()), caller);
            }
        });
    }

    /** Everyone must still be allowed to go. It leaves a trace. */
    public Answer place(String subject, UUID missionId) {
        final UUID caller = keep.requireCommunity(subject);
        return unitOfWork.run(() -> {
            final Mission mission = mine(caller, missionId);
            if (!mission.isGoing() || emergencies.find(mission.emergencyId()).filter(Emergency::isOpen).isEmpty()
                    || !mission.helpers().stream().sorted().allMatch(each ->
                            keep.mayGo(each, mission.accountId()))) {
                throw EmergencyException.notFound();
            }
            keep.log(mission.emergencyId(), EmergencyEvent.Kind.PLACE_READ, caller);
            return help.findAnswer(mission.emergencyId(), mission.accountId())
                    .orElseThrow(EmergencyException::notFound);
        });
    }

    public void finish(String subject, UUID missionId) {
        final UUID caller = keep.requireCommunity(subject);
        change(caller, missionId, mission -> {
            keep.save(mission.finish(caller), EmergencyEvent.Kind.DONE, caller);
            help.findAnswer(mission.emergencyId(), mission.accountId()).map(Answer::attended).ifPresent(help::save);
            keep.tell(NoticeKind.EMERGENCY_HELP, keep.responsible(mission.emergencyId()), caller);
        });
    }

    private void change(UUID caller, UUID missionId, Consumer<Mission> work) {
        unitOfWork.run(() -> {
            keep.change(mine(caller, missionId).emergencyId());
            // Again, now that nobody else changes it.
            work.accept(mine(caller, missionId));
            return missionId;
        });
    }

    private Mission mine(UUID caller, UUID missionId) {
        return help.findMission(missionId).filter(each -> each.isOpen() && each.helpers().contains(caller))
                .orElseThrow(EmergencyException::notFound);
    }

    /**
     * Before everyone accepts, show neither the name nor the place.
     *
     * @param accepted by the caller
     */
    public record Task(Emergency emergency, Mission mission, Answer answer, boolean accepted,
                       Map<UUID, Identity> names) {
    }
}
