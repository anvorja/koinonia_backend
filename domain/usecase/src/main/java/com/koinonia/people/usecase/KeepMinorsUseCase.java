package com.koinonia.people.usecase;

import com.koinonia.people.MinorRecord;
import com.koinonia.people.MinorRecords;
import com.koinonia.people.model.Age;
import com.koinonia.people.model.Baptism;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.Names;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.PeopleException;
import com.koinonia.people.model.PersonalData;
import com.koinonia.people.model.RecordChange;
import com.koinonia.people.model.RecordFacts;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import com.koinonia.people.model.gateways.PersonalDataRepository;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** What the family module may know and do with the records of minors. */
public class KeepMinorsUseCase implements MinorRecords {
    static final int SUGGESTED = 10;

    private final Consents consents;
    private final PersonalDataRepository personalData;
    private final OfficialRecordRepository records;
    private final Clock clock;

    public KeepMinorsUseCase(Consents consents, PersonalDataRepository personalData, OfficialRecordRepository records,
                             Clock clock) {
        this.consents = consents;
        this.personalData = personalData;
        this.records = records;
        this.clock = clock;
    }

    @Override
    public boolean isAdult(UUID accountId) {
        return Age.isAdult(records.findByAccount(accountId).map(record -> record.facts().birthDate())
                .or(() -> consents.given(accountId).contains(Purpose.PERSONAL_DATA)
                        ? personalData.find(accountId).map(PersonalData::birthDate) : Optional.empty())
                .orElse(null), today());
    }

    @Override
    public Optional<MinorRecord> find(UUID recordId) {
        return records.findById(recordId).filter(this::isMinor).map(KeepMinorsUseCase::seen);
    }

    @Override
    public List<MinorRecord> similar(String legalName, LocalDate birthDate, UUID readBy) {
        final RecordFacts facts = facts(legalName, birthDate);
        final List<OfficialRecord> found = records.findCandidates(List.of(), List.of(facts)).stream()
                .filter(this::isMinor).filter(record -> Names.couldBe(record.facts(), facts)).limit(SUGGESTED)
                .toList();
        found.forEach(record -> records.registerAccess(record.id(), record.accountId(), readBy, clock.instant()));
        return found.stream().map(KeepMinorsUseCase::seen).toList();
    }

    @Override
    public UUID register(String legalName, LocalDate birthDate, String support, UUID keeper, boolean anyway) {
        final RecordFacts facts = facts(legalName, birthDate).validate(today());
        if (!anyway && records.findCandidates(List.of(), List.of(facts)).stream()
                .anyMatch(record -> Names.maybeSame(record.facts(), facts))) {
            throw PeopleException.possibleDuplicate();
        }
        final OfficialRecord created = OfficialRecord.empty(null, null).next(facts);
        if (!records.save(new RecordChange(created, support, keeper, clock.instant()), 0)) {
            throw PeopleException.recordChanged();
        }
        return created.id();
    }

    private boolean isMinor(OfficialRecord record) {
        return record.facts().birthDate() != null && !Age.isAdult(record.facts().birthDate(), today());
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), ViewCommunityProfileUseCase.CHURCH_ZONE);
    }

    private static RecordFacts facts(String legalName, LocalDate birthDate) {
        return new RecordFacts(legalName, birthDate, Membership.NEWCOMER, null, null, Baptism.UNVERIFIED, null, null,
                null, null, null, null);
    }

    private static MinorRecord seen(OfficialRecord record) {
        final RecordFacts facts = record.facts();
        return new MinorRecord(record.id(), facts.legalName(), facts.birthDate(), facts.attendingSince(),
                facts.baptizedOn());
    }
}
