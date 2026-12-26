package com.koinonia.talents.usecase;

import com.koinonia.access.People;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.talents.model.Talent;
import com.koinonia.talents.model.TalentException;
import com.koinonia.talents.model.gateways.TalentRepository;
import java.util.List;
import java.util.UUID;

/** Each person writes their own talents, and nobody else does it for them. */
public class ManageTalentsUseCase {
    private final People people;
    private final Consents consents;
    private final TalentRepository talents;
    private final FindTalentsUseCase findTalents;
    private final UnitOfWork unitOfWork;

    public ManageTalentsUseCase(People people, Consents consents, TalentRepository talents,
                                FindTalentsUseCase findTalents, UnitOfWork unitOfWork) {
        this.people = people;
        this.consents = consents;
        this.talents = talents;
        this.findTalents = findTalents;
        this.unitOfWork = unitOfWork;
    }

    public Own list(String subject) {
        final UUID caller = people.caller(subject).id();
        return new Own(talents.findByAccount(caller), findTalents.shown(caller).isPresent());
    }

    public void add(String subject, Talent.Draft draft) {
        final UUID caller = people.caller(subject).id();
        final Talent talent = Talent.write(caller, draft);
        unitOfWork.run(() -> {
            requireConsent(caller);
            if (talents.findByAccount(caller).size() >= Talent.MAX_PER_PERSON) {
                throw TalentException.tooMany();
            }
            talents.add(talent);
            return talent;
        });
    }

    public void edit(String subject, UUID id, Talent.Draft draft, int version) {
        final UUID caller = people.caller(subject).id();
        unitOfWork.run(() -> {
            requireConsent(caller);
            final Talent current = own(caller, id);
            if (current.version() != version) {
                throw TalentException.changed();
            }
            return save(current.edit(draft));
        });
    }

    public void askReview(String subject, UUID id) {
        final UUID caller = people.caller(subject).id();
        unitOfWork.run(() -> {
            requireConsent(caller);
            return save(own(caller, id).askReview());
        });
    }

    public void delete(String subject, UUID id) {
        talents.delete(own(people.caller(subject).id(), id).id());
    }

    private Talent save(Talent talent) {
        if (!talents.update(talent)) {
            throw TalentException.changed();
        }
        return talent;
    }

    private Talent own(UUID caller, UUID id) {
        return talents.findById(id).filter(talent -> talent.accountId().equals(caller))
                .orElseThrow(TalentException::notFound);
    }

    private void requireConsent(UUID caller) {
        if (!consents.givenUntilCommit(caller).contains(Purpose.PERSONAL_DATA)) {
            throw TalentException.consentNeeded();
        }
    }

    /** @param shown whether the community sees them now */
    public record Own(List<Talent> talents, boolean shown) {
    }
}
