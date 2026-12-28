package com.koinonia.people.usecase;

import com.koinonia.access.AccountOpener;
import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.people.model.Age;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.PeopleException;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Gives people of the church their account, already joined to their record. It publishes nothing about them. */
public class GiveAccessUseCase {
    private final People people;
    private final AccountOpener accounts;
    private final OfficialRecordRepository records;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public GiveAccessUseCase(People people, AccountOpener accounts, OfficialRecordRepository records,
                             UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.accounts = accounts;
        this.records = records;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** Each person on their own: what fails with one does not lose the passwords of the others. */
    public List<Given> give(String subject, List<UUID> recordIds) {
        final Identity keeper = people.recordKeeper(subject);
        return recordIds.stream().distinct().map(id -> {
            final OfficialRecord record = records.findById(id).orElse(null);
            if (record == null) {
                return new Given(id, null, null, null, null, PeopleException.notFound().getMessage());
            }
            try {
                return given(record, unitOfWork.run(() -> open(subject, keeper, record)), null);
            } catch (DomainException refused) {
                return given(record, null, refused.getMessage());
            }
        }).toList();
    }

    /** {@code false} also while the person has no account. */
    public boolean hasOwnPassword(String subject, UUID recordId) {
        people.recordKeeper(subject);
        final UUID accountId = records.findById(recordId).orElseThrow(PeopleException::notFound).accountId();
        return accountId != null && accounts.hasOwnPassword(subject, accountId);
    }

    private AccountOpener.Opened open(String subject, Identity keeper, OfficialRecord record) {
        if (keeper.id().equals(record.accountId())) {
            throw PeopleException.ownRecord();
        }
        if (record.accountId() != null) {
            return accounts.renew(subject, record.accountId());
        }
        final Instant now = clock.instant();
        if (!Age.isAdult(record.facts().birthDate(),
                LocalDate.ofInstant(now, ViewCommunityProfileUseCase.CHURCH_ZONE))) {
            throw PeopleException.adultsOnly();
        }
        if (record.facts().email() == null) {
            throw PeopleException.emailNeeded();
        }
        final AccountOpener.Opened opened =
                accounts.open(subject, record.facts().email(), record.facts().legalName());
        if (!records.link(record.id(), opened.accountId(), now)) {
            throw PeopleException.alreadyLinked();
        }
        return opened;
    }

    private static Given given(OfficialRecord record, AccountOpener.Opened opened, String problem) {
        return new Given(record.id(), record.facts().legalName(), record.facts().email(),
                opened == null ? null : opened.temporaryPassword(), opened == null ? null : opened.expiresAt(),
                problem);
    }

    /** @param problem why there is no password, in words for the keeper */
    public record Given(UUID recordId, String name, String email, String temporaryPassword, Instant expiresAt,
                        String problem) {
        @Override
        public String toString() {
            return "Given[" + recordId + "]";
        }
    }
}
