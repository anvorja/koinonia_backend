package com.koinonia.people.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.people.model.DataRequest;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.PeopleException;
import com.koinonia.people.model.PersonalData;
import com.koinonia.people.model.RecordChange;
import com.koinonia.people.model.gateways.DataRequestRepository;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import com.koinonia.people.model.gateways.PersonalDataRepository;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The office keeps the official records and answers what people ask about them. */
public class KeepRecordsUseCase {
    static final int SHOWN_REQUESTS = 100;

    private final People people;
    private final Consents consents;
    private final PersonalDataRepository personalData;
    private final OfficialRecordRepository records;
    private final DataRequestRepository requests;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public KeepRecordsUseCase(People people, Consents consents, PersonalDataRepository personalData,
                              OfficialRecordRepository records, DataRequestRepository requests,
                              UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.consents = consents;
        this.personalData = personalData;
        this.records = records;
        this.requests = requests;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** What the person wrote is included only while they allow the church to keep it. */
    public PersonFile view(String subject, UUID accountId) {
        final Identity keeper = people.recordKeeper(subject);
        final Identity person = person(accountId);
        records.registerAccess(accountId, keeper.id(), clock.instant());
        final Set<Purpose> given = consents.given(accountId);
        final Optional<OfficialRecord> official = records.findByAccount(accountId);
        return new PersonFile(person, keeper.id().equals(accountId),
                given.contains(Purpose.PERSONAL_DATA) ? personalData.find(accountId) : Optional.empty(),
                given.contains(Purpose.CHURCH_CONTACT), official,
                official.map(record -> records.history(record.id())).orElse(List.of()));
    }

    /** @param draft new state; its version is the one that the keeper was looking at */
    public void save(String subject, OfficialRecord draft, String note) {
        final Identity keeper = people.recordKeeper(subject);
        final UUID accountId = person(draft.accountId()).id();
        requireOther(keeper, accountId);
        final Instant now = clock.instant();
        final OfficialRecord valid =
                draft.validate(LocalDate.ofInstant(now, ViewCommunityProfileUseCase.CHURCH_ZONE));
        unitOfWork.run(() -> {
            final UUID id = records.findByAccount(accountId).map(OfficialRecord::id).orElseGet(UUID::randomUUID);
            final OfficialRecord next = new OfficialRecord(id, accountId, valid.legalName(), valid.birthDate(),
                    valid.membership(), valid.attendingSince(), valid.memberSince(), valid.baptizedOn(),
                    draft.version() + 1);
            if (!records.save(new RecordChange(next, note, keeper.id(), now), draft.version())) {
                throw PeopleException.recordChanged();
            }
            return next;
        });
    }

    public List<OpenRequest> openRequests(String subject) {
        people.recordKeeper(subject);
        final List<DataRequest> open = requests.findOpen(SHOWN_REQUESTS);
        final Map<UUID, Identity> authors = people
                .findAll(open.stream().map(DataRequest::accountId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Identity::id, Function.identity()));
        return open.stream().map(request -> new OpenRequest(request, authors.get(request.accountId()))).toList();
    }

    /** Accepting changes nothing by itself: whoever accepts makes the change in the record, with its evidence. */
    public void resolve(String subject, UUID requestId, boolean accepted, String answer) {
        final Identity keeper = people.recordKeeper(subject);
        final DataRequest request = requests.findById(requestId).orElseThrow(PeopleException::notFound);
        requireOther(keeper, request.accountId());
        if (!requests.resolve(request.resolve(accepted, answer, clock.instant()), keeper.id())) {
            throw PeopleException.alreadyResolved();
        }
    }

    private Identity person(UUID accountId) {
        return people.findAll(List.of(accountId)).stream().findFirst().orElseThrow(PeopleException::notFound);
    }

    private static void requireOther(Identity keeper, UUID accountId) {
        if (keeper.id().equals(accountId)) {
            throw PeopleException.ownRecord();
        }
    }

    public record PersonFile(Identity person, boolean self, Optional<PersonalData> personal, boolean mayContact,
                             Optional<OfficialRecord> official, List<RecordChange> history) {
    }

    public record OpenRequest(DataRequest request, Identity author) {
    }
}
