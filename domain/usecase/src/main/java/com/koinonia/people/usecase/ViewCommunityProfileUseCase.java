package com.koinonia.people.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.people.CommunityMember;
import com.koinonia.people.CommunityProfiles;
import com.koinonia.people.model.CommunityProfile;
import com.koinonia.people.model.CommunityProfile.Visibility;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.PeopleException;
import com.koinonia.people.model.PersonalData;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import com.koinonia.people.model.gateways.PersonalDataRepository;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Builds what the community sees of someone, asking for their consent every time. */
public class ViewCommunityProfileUseCase implements CommunityProfiles {
    /** Birthdays start with the clock of the church. */
    static final ZoneId CHURCH_ZONE = ZoneId.of("America/Bogota");

    private final People people;
    private final Consents consents;
    private final Safeguards safeguards;
    private final PersonalDataRepository personalData;
    private final OfficialRecordRepository records;
    private final Clock clock;

    public ViewCommunityProfileUseCase(People people, Consents consents, Safeguards safeguards,
                                       PersonalDataRepository personalData, OfficialRecordRepository records,
                                       Clock clock) {
        this.people = people;
        this.consents = consents;
        this.safeguards = safeguards;
        this.personalData = personalData;
        this.records = records;
        this.clock = clock;
    }

    /** Only the community looks at the community. Every refusal gives the same answer. */
    public CommunityProfile find(String subject, UUID accountId) {
        final UUID caller = people.caller(subject).id();
        if (!people.isInCommunity(caller) || safeguards.areApart(caller, accountId)) {
            throw PeopleException.notFound();
        }
        return seen(accountId).orElseThrow(PeopleException::notFound);
    }

    @Override
    public Optional<CommunityMember> visible(UUID accountId) {
        return seen(accountId).map(profile ->
                new CommunityMember(accountId, profile.displayName(), profile.neighborhood()));
    }

    @Override
    public Optional<String> phone(UUID accountId) {
        return consents.given(accountId).contains(Purpose.PERSONAL_DATA)
                ? personalData.find(accountId).map(PersonalData::phone) : Optional.empty();
    }

    private Optional<CommunityProfile> seen(UUID accountId) {
        return people.findAll(List.of(accountId)).stream().map(this::preview)
                .filter(preview -> preview.visibility() == Visibility.VISIBLE).map(Preview::profile).findFirst();
    }

    /** The same for the person themselves, with the reason when nobody can see them. */
    Preview preview(Identity person) {
        final Set<Purpose> given = consents.given(person.id());
        final PersonalData own = given.contains(Purpose.PERSONAL_DATA)
                ? personalData.find(person.id()).orElse(null) : null;
        final OfficialRecord official = records.findByAccount(person.id()).orElse(null);
        return new Preview(CommunityProfile.visibility(people.isInCommunity(person.id()),
                safeguards.isProfileHidden(person.id()), given, own, official,
                LocalDate.ofInstant(clock.instant(), CHURCH_ZONE)),
                CommunityProfile.of(person.id(), person.displayName(), given, own, official));
    }

    public record Preview(Visibility visibility, CommunityProfile profile) {
    }
}
