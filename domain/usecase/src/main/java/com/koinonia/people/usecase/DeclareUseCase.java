package com.koinonia.people.usecase;

import com.koinonia.access.People;
import com.koinonia.access.VerificationDesk;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.people.model.Declaration;
import com.koinonia.people.model.PeopleException;
import com.koinonia.people.model.RecordFacts;
import com.koinonia.people.model.gateways.DeclarationRepository;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** Someone who registered by themselves asks the church to recognize them, new or of many years. */
public class DeclareUseCase {
    private final People people;
    private final VerificationDesk desk;
    private final Consents consents;
    private final DeclarationRepository declarations;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public DeclareUseCase(People people, VerificationDesk desk, Consents consents,
                          DeclarationRepository declarations, Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.desk = desk;
        this.consents = consents;
        this.declarations = declarations;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public Optional<Declaration> view(String subject) {
        return declarations.find(people.caller(subject).id());
    }

    public Declaration send(String subject, RecordFacts facts, String phone, String reference) {
        final UUID accountId = people.caller(subject).id();
        desk.ask(subject);
        return unitOfWork.run(() -> {
            // It also makes two simultaneous sendings of one person wait for each other.
            if (!consents.givenUntilCommit(accountId).contains(Purpose.PERSONAL_DATA)) {
                throw PeopleException.consentNeeded();
            }
            if (people.isInCommunity(accountId)) {
                throw PeopleException.alreadyInCommunity();
            }
            final Instant now = clock.instant();
            final Declaration previous = declarations.find(accountId).orElse(null);
            final Declaration sent = Declaration.send(accountId, facts, phone, reference, previous,
                    LocalDate.ofInstant(now, ViewCommunityProfileUseCase.CHURCH_ZONE), now);
            if (!declarations.save(sent)) {
                throw PeopleException.declarationChanged();
            }
            // Correcting one that already waits is no news for the office.
            if (previous == null || previous.status() != Declaration.Status.OPEN) {
                notices.send(NoticeKind.VERIFICATION_WAITING,
                        desk.attendants().stream().filter(id -> !id.equals(accountId)).toList());
            }
            return sent;
        });
    }

    /** The person changed their mind, and nothing of it is kept. */
    public void withdraw(String subject) {
        declarations.delete(people.caller(subject).id());
    }
}
