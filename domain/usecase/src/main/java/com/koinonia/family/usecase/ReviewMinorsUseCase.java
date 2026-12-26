package com.koinonia.family.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.family.model.FamilyException;
import com.koinonia.family.model.Minor;
import com.koinonia.family.model.MinorEvent;
import com.koinonia.family.model.MinorStatus;
import com.koinonia.family.model.gateways.MinorRepository;
import com.koinonia.people.MinorRecord;
import com.koinonia.people.MinorRecords;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The office sees the document that proves who represents a minor. */
public class ReviewMinorsUseCase {
    static final int SHOWN = 200;

    private final People people;
    private final MinorRepository minors;
    private final MinorRecords records;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ReviewMinorsUseCase(People people, MinorRepository minors, MinorRecords records, UnitOfWork unitOfWork,
                               Clock clock) {
        this.people = people;
        this.minors = minors;
        this.records = records;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** Those that wait, and those already confirmed while the person is a minor. */
    public List<Case> list(String subject) {
        final UUID keeper = people.recordKeeper(subject).id();
        final List<Minor> all = minors.findAll(SHOWN).stream()
                .filter(each -> each.status() != MinorStatus.REJECTED).toList();
        final Map<UUID, Identity> adults = people.findAll(all.stream().map(Minor::representative).distinct().toList())
                .stream().collect(Collectors.toMap(Identity::id, Function.identity()));
        return all.stream().filter(each -> adults.containsKey(each.representative()))
                .flatMap(each -> describe(each, adults.get(each.representative()), keeper).stream()).toList();
    }

    public Review review(String subject, UUID id) {
        final UUID keeper = people.recordKeeper(subject).id();
        final Minor minor = find(id);
        final Identity adult = people.findAll(List.of(minor.representative())).getFirst();
        return new Review(describe(minor, adult, keeper).orElseThrow(FamilyException::notFound),
                minor.status() == MinorStatus.OPEN
                        ? records.similar(minor.legalName(), minor.birthDate(), keeper) : List.of());
    }

    /**
     * @param recordId the record the minor already had, or {@code null} to create it
     * @param note     the document that was seen
     * @param anyway   the office already looked at the records that seem to be of the same person
     */
    public void confirm(String subject, UUID id, UUID recordId, String note, int version, boolean anyway) {
        final UUID keeper = people.recordKeeper(subject).id();
        final String support = Minor.note(note);
        change(keeper, id, MinorEvent.Action.CONFIRMED, support, minor -> {
            final UUID record = recordId == null ? null
                    : records.find(recordId).orElseThrow(FamilyException::notFound).id();
            // First, so that nothing is created for a case that already changed.
            minor.confirm(record, version);
            return minor.confirm(record != null ? record
                    : records.register(minor.legalName(), minor.birthDate(), support, keeper, anyway), version);
        });
    }

    public void reject(String subject, UUID id, String reason, int version) {
        final UUID keeper = people.recordKeeper(subject).id();
        final String clean = Minor.note(reason);
        change(keeper, id, MinorEvent.Action.REJECTED, clean, minor -> minor.reject(clean, version));
    }

    /** The adult no longer represents the minor, whether they agree or not. */
    public void end(String subject, UUID id, String reason) {
        final UUID keeper = people.recordKeeper(subject).id();
        final String clean = Minor.note(reason);
        unitOfWork.run(() -> {
            final Minor minor = requireOther(keeper, find(id));
            minors.delete(id);
            minors.record(MinorEvent.of(minor, MinorEvent.Action.ENDED_BY_OFFICE, clean, keeper, clock.instant()));
            return minor;
        });
    }

    private void change(UUID keeper, UUID id, MinorEvent.Action action, String note, Function<Minor, Minor> step) {
        unitOfWork.run(() -> {
            final Minor next = step.apply(requireOther(keeper, find(id)));
            if (!minors.update(next)) {
                throw FamilyException.changed();
            }
            minors.record(MinorEvent.of(next, action, note, keeper, clock.instant()));
            return next;
        });
    }

    private Optional<Case> describe(Minor minor, Identity adult, UUID keeper) {
        final boolean self = minor.representative().equals(keeper);
        return minor.status() != MinorStatus.CONFIRMED
                ? Optional.of(new Case(minor, minor.legalName(), minor.birthDate(), adult, self))
                : records.find(minor.recordId())
                        .map(record -> new Case(minor, record.legalName(), record.birthDate(), adult, self));
    }

    private Minor find(UUID id) {
        return minors.findById(id).orElseThrow(FamilyException::notFound);
    }

    private static Minor requireOther(UUID keeper, Minor minor) {
        if (minor.representative().equals(keeper)) {
            throw FamilyException.ownCase();
        }
        return minor;
    }

    /** @param self the one who looks at it is the adult, so someone else has to answer */
    public record Case(Minor minor, String legalName, LocalDate birthDate, Identity adult, boolean self) {
    }

    public record Review(Case found, List<MinorRecord> similar) {
    }
}
