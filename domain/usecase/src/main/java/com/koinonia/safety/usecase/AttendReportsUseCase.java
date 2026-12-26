package com.koinonia.safety.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Protection;
import com.koinonia.access.Protector;
import com.koinonia.safety.model.Report;
import com.koinonia.safety.model.ReportEvent;
import com.koinonia.safety.model.ReportEvent.Kind;
import com.koinonia.safety.model.ReportOutcome;
import com.koinonia.safety.model.Reviewer;
import com.koinonia.safety.model.SafetyException;
import com.koinonia.safety.model.gateways.ReportRepository;
import com.koinonia.safety.model.gateways.SafeguardRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The team reads what people reported, decides what to do and leaves evidence of each step. */
public class AttendReportsUseCase {
    static final int SHOWN = 300;

    private final Protection protection;
    private final People people;
    private final ReportRepository reports;
    private final SafeguardRepository safeguards;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public AttendReportsUseCase(Protection protection, People people, ReportRepository reports,
                                SafeguardRepository safeguards, UnitOfWork unitOfWork, Clock clock) {
        this.protection = protection;
        this.people = people;
        this.reports = reports;
        this.safeguards = safeguards;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** Urgent ones first. */
    public List<Listed> list(String subject, boolean closed) {
        final Reviewer reviewer = reviewer(subject);
        final List<Report> found = reports.findByClosed(closed, SHOWN).stream()
                .filter(report -> report.isVisibleTo(reviewer)).toList();
        final Map<UUID, Identity> names = names(found.stream()
                .flatMap(report -> Stream.of(report.accountId(), report.responsible())).toList());
        // Sorting keeps the order of the dates inside each half.
        return Stream.concat(found.stream().filter(report -> !closed && report.category().isUrgent()),
                        found.stream().filter(report -> closed || !report.category().isUrgent()))
                .map(report -> new Listed(report, name(names, report.accountId()),
                        name(names, report.responsible()))).toList();
    }

    /** Reading it leaves a trace. */
    public ReportFile view(String subject, UUID id) {
        final Reviewer reviewer = reviewer(subject);
        final Report report = find(id, reviewer);
        reports.recordRead(id, reviewer.id(), clock.instant());
        final List<ReportEvent> events = reports.findEvents(id);
        final Map<UUID, Identity> names = names(Stream.concat(
                Stream.of(report.reporterId(), report.accountId(), report.responsible()),
                events.stream().map(ReportEvent::actorId)).toList());
        final UUID account = report.accountId();
        return new ReportFile(report, name(names, report.reporterId()), name(names, account),
                name(names, report.responsible()), reviewer.id().equals(report.responsible()),
                account != null && protection.isSuspended(account),
                account != null && safeguards.isProfileHidden(account),
                events.stream().map(event -> new Step(event, name(names, event.actorId()))).toList());
    }

    public void take(String subject, UUID id, int version) {
        change(subject, id, version, Kind.TAKEN, null, (report, reviewer) -> report.take(reviewer));
    }

    /** @param code short code of the account it is about; empty to undo it */
    public void link(String subject, UUID id, String code, int version) {
        reviewer(subject);
        final boolean undo = code == null || code.isBlank();
        final Identity person = undo ? null
                : protection.findByCode(code).orElseThrow(SafetyException::personNotFound);
        change(subject, id, version, undo ? Kind.UNLINKED : Kind.LINKED, undo ? null : person.code(),
                (report, reviewer) -> report.about(undo ? null : person.id(), reviewer));
    }

    public void close(String subject, UUID id, ReportOutcome outcome, String answer, int version) {
        change(subject, id, version, Kind.CLOSED, answer,
                (report, reviewer) -> report.close(reviewer, outcome, answer));
    }

    public void reopen(String subject, UUID id, String reason, int version) {
        final String note = Report.note(reason, "Motivo");
        change(subject, id, version, Kind.REOPENED, note, (report, reviewer) -> report.reopen(reviewer));
    }

    public void note(String subject, UUID id, String text) {
        final Reviewer reviewer = reviewer(subject);
        find(id, reviewer).requireAttendedBy(reviewer.id());
        record(id, Kind.NOTE, Report.note(text, "Nota"), reviewer.id());
    }

    /** Takes the profile out of the community while the report is attended, or after it. */
    public void hideProfile(String subject, UUID id, String reason) {
        final Reviewer reviewer = reviewer(subject);
        final String note = Report.note(reason, "Motivo");
        measure(id, reviewer, Kind.PROFILE_HIDDEN, note,
                accountId -> safeguards.hideProfile(accountId, id, clock.instant()));
    }

    public void showProfile(String subject, UUID id) {
        measure(id, reviewer(subject), Kind.PROFILE_SHOWN, null, safeguards::showProfile);
    }

    private void measure(UUID id, Reviewer reviewer, Kind kind, String note, Function<UUID, Boolean> measure) {
        unitOfWork.run(() -> {
            final UUID accountId = find(id, reviewer).requireAttendedBy(reviewer.id()).accountId();
            if (accountId == null) {
                throw SafetyException.status("Primero indica de qué cuenta se trata.");
            }
            if (!measure.apply(accountId)) {
                throw SafetyException.changed();
            }
            record(id, kind, note, reviewer.id());
            return accountId;
        });
    }

    private void change(String subject, UUID id, int version, Kind kind, String note, Change change) {
        final Reviewer reviewer = reviewer(subject);
        unitOfWork.run(() -> {
            final Report current = find(id, reviewer);
            if (current.version() != version) {
                throw SafetyException.changed();
            }
            final Report next = change.apply(current, reviewer.id());
            if (!reports.update(next)) {
                throw SafetyException.changed();
            }
            record(id, kind, note, reviewer.id());
            return next;
        });
    }

    private void record(UUID id, Kind kind, String note, UUID actor) {
        reports.record(new ReportEvent(id, kind, note, actor, clock.instant()));
    }

    private Report find(UUID id, Reviewer reviewer) {
        return reports.findById(id).filter(report -> report.isVisibleTo(reviewer))
                .orElseThrow(SafetyException::notFound);
    }

    private Reviewer reviewer(String subject) {
        final Protector caller = protection.protector(subject);
        return new Reviewer(caller.identity().id(), caller.pastor(), caller.careTeam());
    }

    private Map<UUID, Identity> names(Collection<UUID> ids) {
        return people.findAll(ids.stream().filter(Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(Identity::id, Function.identity()));
    }

    private static Identity name(Map<UUID, Identity> names, UUID id) {
        return id == null ? null : names.get(id);
    }

    @FunctionalInterface
    private interface Change {
        Report apply(Report report, UUID reviewer);
    }

    /** Any of the people may be unknown. */
    public record Listed(Report report, Identity account, Identity responsible) {
    }

    /** @param mine whether the caller attends it */
    public record ReportFile(Report report, Identity reporter, Identity account, Identity responsible, boolean mine,
                             boolean suspended, boolean profileHidden, List<Step> steps) {
    }

    public record Step(ReportEvent event, Identity actor) {
    }
}
