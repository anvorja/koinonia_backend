package com.koinonia.learning.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.NeedsOffice;
import com.koinonia.access.People;
import com.koinonia.family.Ward;
import com.koinonia.family.Wards;
import com.koinonia.learning.model.LearningEvent;
import com.koinonia.learning.model.LearningException;
import com.koinonia.learning.model.Mentoring;
import com.koinonia.learning.model.WorkshopDetails;
import com.koinonia.learning.model.gateways.LearningLog;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.volunteers.Teachers;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** What the others of this module share: who may take part, who may be with minors, the trace and the notices. */
public class KeepLearningUseCase {
    private final People people;
    private final NeedsOffice office;
    private final Consents consents;
    private final MinorRecords records;
    private final Wards wards;
    private final Teachers teachers;
    private final Safeguards safeguards;
    private final LearningLog events;
    private final Notices notices;
    private final Clock clock;

    public KeepLearningUseCase(People people, NeedsOffice office, Consents consents, MinorRecords records, Wards wards,
                               Teachers teachers, Safeguards safeguards, LearningLog events, Notices notices,
                               Clock clock) {
        this.people = people;
        this.office = office;
        this.consents = consents;
        this.records = records;
        this.wards = wards;
        this.teachers = teachers;
        this.safeguards = safeguards;
        this.events = events;
        this.notices = notices;
        this.clock = clock;
    }

    Instant now() {
        return clock.instant();
    }

    LocalDate today() {
        return LocalDate.ofInstant(now(), WorkshopDetails.CHURCH);
    }

    UUID caller(String subject) {
        return people.caller(subject).id();
    }

    /** To look only: also who runs the platform. */
    UUID reader(String subject) {
        final UUID caller = caller(subject);
        if (!people.mayLook(subject)) {
            throw LearningException.onlyCommunity();
        }
        return caller;
    }

    UUID community(String subject) {
        final UUID caller = caller(subject);
        if (!people.isInCommunity(caller)) {
            throw LearningException.onlyCommunity();
        }
        return caller;
    }

    UUID ready(String subject) {
        final UUID caller = community(subject);
        need(caller).ifPresent(need -> {
            throw LearningException.notReady(need.message);
        });
        return caller;
    }

    Optional<Need> need(UUID accountId) {
        if (!consents.given(accountId).contains(Purpose.PERSONAL_DATA)) {
            return Optional.of(Need.CONSENT);
        }
        return records.isAdult(accountId) ? Optional.empty() : Optional.of(Need.ADULT);
    }

    /** First in the transaction: withdrawing the consent locks in that order too. */
    void holdConsent(UUID accountId) {
        if (!consents.givenUntilCommit(accountId).contains(Purpose.PERSONAL_DATA)) {
            throw LearningException.notReady(Need.CONSENT.message);
        }
    }

    UUID officer(String subject) {
        return office.officer(subject).id();
    }

    /** Nobody decides about what is theirs. */
    UUID officerFor(String subject, UUID... concerned) {
        final UUID officer = officer(subject);
        if (List.of(concerned).contains(officer)) {
            throw LearningException.ownProposal();
        }
        return officer;
    }

    boolean isOfficer(String subject) {
        return office.isOfficer(subject);
    }

    /** The community may read what this person teaches. */
    boolean mayMeet(UUID reader, UUID other) {
        return reader.equals(other) || people.isInCommunity(other) && !safeguards.isProfileHidden(other)
                && !safeguards.areApart(reader, other);
    }

    boolean areApart(UUID one, UUID other) {
        return safeguards.areApart(one, other);
    }

    List<Ward> wards(UUID representative) {
        return wards.of(representative);
    }

    boolean represents(UUID adult, UUID minor) {
        return wards(adult).stream().anyMatch(each -> each.id().equals(minor));
    }

    /** {@code null} when it is not about a minor, or this adult does not represent them any more. */
    String minorName(UUID adult, UUID minor) {
        return minor == null ? null : wards(adult).stream().filter(each -> each.id().equals(minor))
                .map(Ward::firstName).findFirst().orElse(null);
    }

    boolean mayTeachMinors(UUID accountId) {
        return teachers.mayTeachMinors(accountId, today());
    }

    void requireForMinors(UUID teacher) {
        if (!teachers.mayTeachMinorsUntilCommit(teacher, today())) {
            throw LearningException.notForMinors();
        }
    }

    /** They may not talk for now: one left, or whoever was with a minor is no longer allowed to. */
    boolean isPaused(Mentoring mentoring) {
        return !people.isInCommunity(mentoring.mentorId()) || !people.isInCommunity(mentoring.accountId())
                || mentoring.minorId() != null && (!mayTeachMinors(mentoring.mentorId())
                || !represents(mentoring.accountId(), mentoring.minorId()));
    }

    void log(UUID subject, LearningEvent.Kind kind, UUID by) {
        events.add(new LearningEvent(subject, kind, by, now()));
    }

    void tell(NoticeKind kind, Collection<UUID> whom, UUID by) {
        final List<UUID> others = whom.stream().distinct().filter(each -> !each.equals(by)).toList();
        if (!others.isEmpty()) {
            notices.send(kind, others);
        }
    }

    void tellOffice(UUID by) {
        tell(NoticeKind.LEARNING_WAITING, office.officers().stream().map(Identity::id).toList(), by);
    }

    Map<UUID, Identity> names(Collection<UUID> accounts) {
        return people.findAll(accounts.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(Identity::id, Function.identity()));
    }

    static void require(boolean saved) {
        if (!saved) {
            throw LearningException.changed();
        }
    }

    public enum Need {
        CONSENT("Primero activa «Guardar mis datos» en Privacidad."),
        ADULT("Un adulto inscribe a los menores de edad. Si eres adulto, escribe tu fecha de nacimiento en "
                + "«Tus datos».");

        private final String message;

        Need(String message) {
            this.message = message;
        }
    }
}
