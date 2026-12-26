package com.koinonia.family.usecase;

import com.koinonia.family.model.FamilyException;
import com.koinonia.family.model.Minor;
import com.koinonia.family.model.MinorEvent;
import com.koinonia.family.model.MinorStatus;
import com.koinonia.family.model.TieKind;
import com.koinonia.family.model.gateways.MinorRepository;
import com.koinonia.people.MinorRecord;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** An adult authorizes the use of the data of a minor they represent, and reads it once the office confirms it. */
public class ManageMinorsUseCase {
    /** Birthdays start with the clock of the church. */
    static final ZoneId CHURCH_ZONE = ZoneId.of("America/Bogota");

    private final MeetFamilyUseCase meet;
    private final Consents consents;
    private final MinorRepository minors;
    private final MinorRecords records;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ManageMinorsUseCase(MeetFamilyUseCase meet, Consents consents, MinorRepository minors,
                               MinorRecords records, UnitOfWork unitOfWork, Clock clock) {
        this.meet = meet;
        this.consents = consents;
        this.minors = minors;
        this.records = records;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** From the day the minor is 18, the adult sees nothing. */
    public List<Represented> list(String subject) {
        return minors.findByRepresentative(meet.caller(subject)).stream()
                .map(each -> new Represented(each, Optional.ofNullable(each.recordId()).flatMap(records::find)))
                .filter(each -> each.minor().status() != MinorStatus.CONFIRMED || each.record().isPresent()).toList();
    }

    /** @param seenPolicy version of the policy that the adult read before authorizing */
    public void declare(String subject, TieKind kind, String legalName, LocalDate birthDate, boolean authorized,
                        int seenPolicy) {
        final UUID caller = meet.requireReady(subject);
        if (!authorized) {
            throw FamilyException.invalid("Para registrarlo, autoriza el uso de sus datos.");
        }
        unitOfWork.run(() -> {
            meet.holdConsents(caller);
            if (consents.policyVersion() != seenPolicy) {
                throw FamilyException.policyChanged();
            }
            if (minors.findByRepresentative(caller).size() >= Minor.MAX_PER_PERSON) {
                throw FamilyException.tooMany(Minor.MAX_PER_PERSON);
            }
            final Instant now = clock.instant();
            final Minor minor = Minor.declare(caller, kind, legalName, birthDate, seenPolicy,
                    LocalDate.ofInstant(now, CHURCH_ZONE), now);
            minors.add(minor);
            minors.record(MinorEvent.of(minor, MinorEvent.Action.AUTHORIZED, null, caller, now));
            return minor;
        });
    }

    public void withdraw(String subject, UUID id) {
        final UUID caller = meet.caller(subject);
        unitOfWork.run(() -> {
            forget(minors.findById(id).filter(each -> each.representative().equals(caller))
                    .orElseThrow(FamilyException::notFound));
            return id;
        });
    }

    /** In the current transaction. The official record stays, and its deletion is asked to the church. */
    void forgetAll(UUID accountId) {
        minors.findByRepresentative(accountId).forEach(this::forget);
    }

    private void forget(Minor minor) {
        minors.delete(minor.id());
        minors.record(MinorEvent.of(minor, MinorEvent.Action.WITHDRAWN, null, minor.representative(),
                clock.instant()));
    }

    /** @param record only when it is confirmed */
    public record Represented(Minor minor, Optional<MinorRecord> record) {
    }
}
