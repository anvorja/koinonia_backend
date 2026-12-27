package com.koinonia.safety.usecase;

import com.koinonia.access.People;
import com.koinonia.access.Protection;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.safety.ReportedTalents;
import com.koinonia.safety.model.Avoid;
import com.koinonia.safety.model.Report;
import com.koinonia.safety.model.ReportCategory;
import com.koinonia.safety.model.Reviewer;
import com.koinonia.safety.model.gateways.ReportRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

/** Anyone with an account tells the church what worries them, and follows what happened with it. */
public class ReportPeopleUseCase {
    static final int SHOWN = 50;

    private final People people;
    private final Protection protection;
    private final ReportRepository reports;
    private final ReportedTalents talents;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ReportPeopleUseCase(People people, Protection protection, ReportRepository reports,
                               ReportedTalents talents, Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.protection = protection;
        this.reports = reports;
        this.talents = talents;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public List<Report> list(String subject) {
        return reports.findByReporter(people.caller(subject).id(), SHOWN);
    }

    public Report send(String subject, NewReport written) {
        final UUID reporter = people.caller(subject).id();
        // An account that is no longer there does not stop the report.
        final UUID accountId = written.accountId() == null || people.findAll(List.of(written.accountId())).isEmpty()
                ? null : written.accountId();
        // Its owner may change it later, so the team reads it as it is now.
        final String talent = accountId == null || written.talentId() == null ? null
                : talents.describe(accountId, written.talentId()).orElse(null);
        final Report report = Report.send(reporter, written.category(), written.description(), written.person(),
                accountId, talent, written.avoid(), clock.instant());
        // Only the ones that can be stored count for the limit.
        protection.reporter(subject);
        return unitOfWork.run(() -> {
            reports.add(report);
            if (report.category().isUrgent()) {
                notices.send(NoticeKind.URGENT_REPORT, readers(report));
            }
            return report;
        });
    }

    /** Only those who may read it: a notice would tell the others that it exists. */
    private List<UUID> readers(Report report) {
        return protection.protectors().stream()
                .map(each -> new Reviewer(each.identity().id(), each.pastor(), each.careTeam()))
                .filter(report::isVisibleTo).map(Reviewer::id).toList();
    }

    /** @param talentId talent of that account that worries the person; {@code null} if it is about none */
    public record NewReport(ReportCategory category, String description, String person, UUID accountId,
                            UUID talentId, Avoid avoid) {
    }
}
