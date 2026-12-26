package com.koinonia.people.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.people.HomeAddresses;
import com.koinonia.people.model.Age;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.PersonalData;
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

/** What the person wrote counts more than what the church kept: they know where they live now. */
public class FindHomeAddressUseCase implements HomeAddresses {
    private final People people;
    private final Consents consents;
    private final PersonalDataRepository personalData;
    private final OfficialRecordRepository records;
    private final Clock clock;

    public FindHomeAddressUseCase(People people, Consents consents, PersonalDataRepository personalData,
                                  OfficialRecordRepository records, Clock clock) {
        this.people = people;
        this.consents = consents;
        this.personalData = personalData;
        this.records = records;
        this.clock = clock;
    }

    @Override
    public Optional<Resident> find(UUID accountId, UUID recordId) {
        final Optional<OfficialRecord> official = recordId == null
                ? records.findByAccount(accountId) : records.findById(recordId);
        final UUID account = official.map(OfficialRecord::accountId).orElse(accountId);
        final Optional<PersonalData> own = account == null ? Optional.empty() : personalData.find(account);
        final Optional<RecordFacts> facts = official.map(OfficialRecord::facts);
        final Optional<String> name = facts.map(RecordFacts::legalName).or(() -> displayName(account));
        final LocalDate birthDate = facts.map(RecordFacts::birthDate).or(() -> own.map(PersonalData::birthDate))
                .orElse(null);
        final LocalDate today = LocalDate.ofInstant(clock.instant(), ViewCommunityProfileUseCase.CHURCH_ZONE);
        return name.map(known -> new Resident(account, official.map(OfficialRecord::id).orElse(null), known,
                own.map(PersonalData::address).or(() -> facts.map(RecordFacts::address)).orElse(null),
                own.map(PersonalData::phone).filter(phone -> mayCall(account)).orElse(null),
                birthDate == null || Age.isAdult(birthDate, today)));
    }

    private boolean mayCall(UUID account) {
        return consents.given(account).contains(Purpose.CHURCH_CONTACT);
    }

    private Optional<String> displayName(UUID account) {
        return account == null ? Optional.empty() : people.findAll(List.of(account)).stream()
                .map(Identity::displayName).filter(name -> name != null).findFirst();
    }
}
