package com.koinonia.people.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.people.model.DataRequest;
import com.koinonia.people.model.Declaration;
import com.koinonia.people.model.Names;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.PeopleException;
import com.koinonia.people.model.PersonalData;
import com.koinonia.people.model.RecordChange;
import com.koinonia.people.model.RecordFacts;
import com.koinonia.people.model.gateways.DataRequestRepository;
import com.koinonia.people.model.gateways.DeclarationRepository;
import com.koinonia.people.model.gateways.OfficialRecordRepository;
import com.koinonia.people.model.gateways.PersonalDataRepository;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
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
    public static final int PAGE = 50;
    static final int SHOWN_REQUESTS = 100;

    private final People people;
    private final Consents consents;
    private final PersonalDataRepository personalData;
    private final OfficialRecordRepository records;
    private final DeclarationRepository declarations;
    private final DataRequestRepository requests;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public KeepRecordsUseCase(People people, Consents consents, PersonalDataRepository personalData,
                              OfficialRecordRepository records, DeclarationRepository declarations,
                              DataRequestRepository requests, Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.consents = consents;
        this.personalData = personalData;
        this.records = records;
        this.declarations = declarations;
        this.requests = requests;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** What the person wrote is included only while they allow the church to keep it. */
    public PersonFile view(String subject, UUID accountId) {
        final Identity keeper = people.recordKeeper(subject);
        return file(keeper, Optional.of(person(accountId)), records.findByAccount(accountId));
    }

    /** The same for someone who may not use the application. */
    public PersonFile viewRecord(String subject, UUID recordId) {
        final Identity keeper = people.recordKeeper(subject);
        final OfficialRecord official = records.findById(recordId).orElseThrow(PeopleException::notFound);
        return file(keeper, Optional.ofNullable(official.accountId()).map(this::person), Optional.of(official));
    }

    private PersonFile file(Identity keeper, Optional<Identity> person, Optional<OfficialRecord> official) {
        final UUID accountId = person.map(Identity::id).orElse(null);
        records.registerAccess(official.map(OfficialRecord::id).orElse(null), accountId, keeper.id(),
                clock.instant());
        final Set<Purpose> given = accountId == null ? Set.of() : consents.given(accountId);
        return new PersonFile(person, keeper.id().equals(accountId),
                given.contains(Purpose.PERSONAL_DATA) ? personalData.find(accountId) : Optional.empty(),
                given.contains(Purpose.PERSONAL_DATA) ? waiting(accountId) : Optional.empty(),
                given.contains(Purpose.CHURCH_CONTACT), official,
                official.map(record -> records.history(record.id())).orElse(List.of()), today());
    }

    private Optional<Declaration> waiting(UUID accountId) {
        return declarations.find(accountId).filter(each -> each.status() == Declaration.Status.OPEN);
    }

    /** @param version the one that the keeper was looking at; 0 when the account had no record */
    public void save(String subject, UUID accountId, RecordFacts facts, int version, String note) {
        final Identity keeper = people.recordKeeper(subject);
        person(accountId);
        unitOfWork.run(() -> change(keeper, records.findByAccount(accountId)
                .orElseGet(() -> OfficialRecord.empty(accountId, null)),
                facts, version, note));
    }

    public void saveRecord(String subject, UUID recordId, RecordFacts facts, int version, String note) {
        final Identity keeper = people.recordKeeper(subject);
        unitOfWork.run(() -> change(keeper, records.findById(recordId).orElseThrow(PeopleException::notFound),
                facts, version, note));
    }

    /**
     * Someone who does not use the application yet.
     *
     * @param anyway the keeper already looked at the records that seem to be of the same person
     */
    public UUID create(String subject, RecordFacts facts, String note, boolean anyway) {
        final Identity keeper = people.recordKeeper(subject);
        final RecordFacts valid = facts.validate(today());
        if (!anyway && records.findCandidates(List.of(), List.of(valid)).stream()
                .anyMatch(record -> Names.maybeSame(record.facts(), valid))) {
            throw PeopleException.possibleDuplicate();
        }
        return unitOfWork.run(() -> change(keeper, OfficialRecord.empty(null, null), valid, 0, note)).id();
    }

    private OfficialRecord change(Identity keeper, OfficialRecord current, RecordFacts facts, int version,
                                  String note) {
        requireOther(keeper, current.accountId());
        final RecordChange change = new RecordChange(current.next(facts.validate(today())), note, keeper.id(),
                clock.instant());
        if (current.version() != version || !records.save(change, version)) {
            throw PeopleException.recordChanged();
        }
        // Saving the same again is no news, and who does not use the application has no bell.
        if (current.accountId() != null && !change.result().facts().equals(current.facts())) {
            notices.send(NoticeKind.DATA_CHANGED, List.of(current.accountId()));
        }
        return change.result();
    }

    public Found search(String subject, String name, int page) {
        people.recordKeeper(subject);
        final String clean = name == null ? "" : name.strip();
        return new Found(records.count(clean), records.search(clean, PAGE, Math.max(page, 0) * PAGE));
    }

    /** What is calculated uses the day of the church. */
    public LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), ViewCommunityProfileUseCase.CHURCH_ZONE);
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
        unitOfWork.run(() -> {
            if (!requests.resolve(request.resolve(accepted, answer, clock.instant()), keeper.id())) {
                throw PeopleException.alreadyResolved();
            }
            notices.send(NoticeKind.DATA_ANSWERED, List.of(request.accountId()));
            return null;
        });
    }

    private Identity person(UUID accountId) {
        return people.findAll(List.of(accountId)).stream().findFirst().orElseThrow(PeopleException::notFound);
    }

    private static void requireOther(Identity keeper, UUID accountId) {
        if (keeper.id().equals(accountId)) {
            throw PeopleException.ownRecord();
        }
    }

    /** @param declared what the person sent to be recognized, while nobody has answered it */
    public record PersonFile(Optional<Identity> person, boolean self, Optional<PersonalData> personal,
                             Optional<Declaration> declared, boolean mayContact, Optional<OfficialRecord> official,
                             List<RecordChange> history, LocalDate today) {
    }

    public record Found(int total, List<OfficialRecord> page) {
    }

    public record OpenRequest(DataRequest request, Identity author) {
    }
}
