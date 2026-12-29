package com.koinonia.emergency.usecase;

import com.koinonia.emergency.model.Aid;
import com.koinonia.emergency.model.Answer;
import com.koinonia.emergency.model.Bulletin;
import com.koinonia.emergency.model.Emergency;
import com.koinonia.emergency.model.Need;
import com.koinonia.emergency.model.Offer;
import com.koinonia.emergency.model.gateways.EmergencyRepository;
import com.koinonia.emergency.model.gateways.HelpRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.privacy.PersonalDataHolder;
import com.koinonia.shared.UnitOfWork;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** For the community: what the church and the authorities say, and one's own answer. Nobody sees those of others. */
public class FollowEmergencyUseCase implements PersonalDataHolder {
    private final KeepEmergencyUseCase keep;
    private final EmergencyRepository emergencies;
    private final HelpRepository help;
    private final UnitOfWork unitOfWork;

    public FollowEmergencyUseCase(KeepEmergencyUseCase keep, EmergencyRepository emergencies, HelpRepository help,
                                  UnitOfWork unitOfWork) {
        this.keep = keep;
        this.emergencies = emergencies;
        this.help = help;
        this.unitOfWork = unitOfWork;
    }

    public Current current(String subject) {
        final UUID caller = keep.requireCommunity(subject);
        final List<Emergency> open = emergencies.findAll().stream().filter(Emergency::isOpen).toList();
        final List<Bulletin> bulletins = emergencies.findBulletins(open.stream().map(Emergency::id).toList());
        return new Current(open.stream().map(each -> new Own(each,
                bulletins.stream().filter(one -> one.emergencyId().equals(each.id())).toList(),
                help.findAnswer(each.id(), caller).orElse(null), help.findOffer(each.id(), caller).orElse(null),
                keep.openMission(each.id(), caller).filter(one -> one.isGoing()).isPresent())).toList(),
                keep.need(caller).orElse(null), keep.mayOpen(caller));
    }

    public void sayWell(String subject, UUID emergencyId, int people) {
        final UUID caller = keep.requireReady(subject);
        save(caller, Answer.well(emergencyId, caller, people, keep.now()));
    }

    public void askHelp(String subject, UUID emergencyId, Set<Need> needs, int people, String place, String note) {
        final UUID caller = keep.requireReady(subject);
        save(caller, Answer.needHelp(emergencyId, caller, needs, people, place, note, keep.now()));
    }

    private void save(UUID caller, Answer answer) {
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            keep.change(answer.emergencyId());
            final boolean waited = help.findAnswer(answer.emergencyId(), caller).filter(Answer::waits).isPresent();
            help.save(answer);
            if (answer.isWell()) {
                keep.openMission(answer.emergencyId(), caller).ifPresent(each -> keep.cancel(each, caller));
            } else if (!waited) {
                keep.tell(NoticeKind.EMERGENCY_HELP, keep.responsible(answer.emergencyId()), caller);
            }
            return answer;
        });
    }

    /** Takes the answer back. Whoever was going does not go. */
    public void forget(String subject, UUID emergencyId) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            keep.change(emergencyId);
            keep.openMission(emergencyId, caller).ifPresent(each -> keep.cancel(each, caller));
            help.deleteAnswer(emergencyId, caller);
            return emergencyId;
        });
    }

    public void offer(String subject, UUID emergencyId, Set<Aid> aids, String details) {
        final UUID caller = keep.requireReady(subject);
        final Offer offer = Offer.give(emergencyId, caller, aids, details, keep.now());
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            keep.change(emergencyId);
            help.save(offer);
            return offer;
        });
    }

    public void withdrawOffer(String subject, UUID emergencyId) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            keep.change(emergencyId);
            help.deleteOffer(emergencyId, caller);
            return emergencyId;
        });
    }

    @Override
    public void erase(UUID accountId) {
        help.findEmergenciesOf(accountId).stream().sorted().forEach(id -> {
            final boolean open = emergencies.findForChange(id).filter(Emergency::isOpen).isPresent();
            help.findMissions(id).stream().filter(each -> each.isOpen()
                    && (each.accountId().equals(accountId) || each.helpers().contains(accountId))).forEach(each -> {
                        keep.cancel(each, accountId);
                        if (open && !each.accountId().equals(accountId)) {
                            keep.tell(NoticeKind.EMERGENCY_HELP, keep.responsible(id), accountId);
                        }
                    });
        });
        help.eraseAccount(accountId);
    }

    /**
     * @param need    what is missing before answering; {@code null} when nothing
     * @param mayOpen may start an emergency
     */
    public record Current(List<Own> open, KeepEmergencyUseCase.Need need, boolean mayOpen) {
    }

    /**
     * @param answer {@code null} when this person said nothing
     * @param offer  the same
     * @param coming someone is on the way
     */
    public record Own(Emergency emergency, List<Bulletin> bulletins, Answer answer, Offer offer, boolean coming) {
    }
}
