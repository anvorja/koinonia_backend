package com.koinonia.people.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.people.model.Age;
import com.koinonia.people.model.DataRequest;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.PeopleException;
import com.koinonia.people.model.PersonalData;
import com.koinonia.people.model.RecordChange;
import com.koinonia.people.model.RecordFacts;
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
import java.util.Optional;
import java.util.UUID;

/** Each person sees all the church keeps about them, changes what is theirs and asks about the rest. */
public class ManageOwnDataUseCase {
    static final int SHOWN_REQUESTS = 20;

    private final People people;
    private final Consents consents;
    private final PersonalDataRepository personalData;
    private final OfficialRecordRepository records;
    private final DataRequestRepository requests;
    private final ViewCommunityProfileUseCase viewProfile;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ManageOwnDataUseCase(People people, Consents consents, PersonalDataRepository personalData,
                                OfficialRecordRepository records, DataRequestRepository requests,
                                ViewCommunityProfileUseCase viewProfile, UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.consents = consents;
        this.personalData = personalData;
        this.records = records;
        this.requests = requests;
        this.viewProfile = viewProfile;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public OwnData view(String subject) {
        final Identity caller = people.caller(subject);
        return new OwnData(personalData.find(caller.id()), records.findByAccount(caller.id()),
                requests.findByAccount(caller.id(), SHOWN_REQUESTS), viewProfile.preview(caller),
                LocalDate.ofInstant(clock.instant(), ViewCommunityProfileUseCase.CHURCH_ZONE));
    }

    /** Saving publishes nothing: that is a separate decision. */
    public void save(String subject, String phone, String neighborhood, String about, LocalDate birthDate,
                     String address) {
        final UUID accountId = people.caller(subject).id();
        unitOfWork.run(() -> {
            // Data cannot be left behind by a consent withdrawn at the same time.
            if (!consents.givenUntilCommit(accountId).contains(Purpose.PERSONAL_DATA)) {
                throw PeopleException.consentNeeded();
            }
            final Instant now = clock.instant();
            final LocalDate today = LocalDate.ofInstant(now, ViewCommunityProfileUseCase.CHURCH_ZONE);
            final PersonalData written = PersonalData.write(phone, neighborhood, about, birthDate, address, today);
            if (records.findByAccount(accountId).map(record -> record.facts().birthDate())
                    .filter(official -> !Age.isAdult(official, today)).isPresent()) {
                throw PeopleException.underage();
            }
            personalData.save(accountId, written, now);
            return written;
        });
    }

    /** Someone the church registered confirms or updates what they know better. The rest is asked for. */
    public void updateRecord(String subject, String neighborhood, String occupation, int version) {
        final UUID accountId = people.caller(subject).id();
        unitOfWork.run(() -> {
            final Instant now = clock.instant();
            final OfficialRecord current = records.findByAccount(accountId).orElseThrow(PeopleException::notFound);
            final RecordFacts next = current.facts().withOwnAnswers(neighborhood, occupation)
                    .validate(LocalDate.ofInstant(now, ViewCommunityProfileUseCase.CHURCH_ZONE));
            if (current.version() != version || !next.equals(current.facts())
                    && !records.save(new RecordChange(current.next(next), "Lo actualizó la persona", accountId, now),
                            version)) {
                throw PeopleException.recordChanged();
            }
            records.markReviewed(current.id(), now);
            return next;
        });
    }

    public DataRequest ask(String subject, DataRequest.Kind kind, String message) {
        final UUID accountId = people.caller(subject).id();
        if (requests.findByAccount(accountId, SHOWN_REQUESTS).stream()
                .filter(request -> request.status() == DataRequest.Status.OPEN).count() >= DataRequest.MAX_OPEN) {
            throw PeopleException.tooManyRequests();
        }
        final DataRequest request = DataRequest.open(accountId, kind, message, clock.instant());
        requests.add(request);
        return request;
    }

    public record OwnData(Optional<PersonalData> personal, Optional<OfficialRecord> official,
                          List<DataRequest> requests, ViewCommunityProfileUseCase.Preview community, LocalDate today) {
    }
}
