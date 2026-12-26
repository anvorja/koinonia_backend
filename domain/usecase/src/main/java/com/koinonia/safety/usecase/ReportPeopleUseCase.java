package com.koinonia.safety.usecase;

import com.koinonia.access.People;
import com.koinonia.access.Protection;
import com.koinonia.safety.model.Avoid;
import com.koinonia.safety.model.Report;
import com.koinonia.safety.model.ReportCategory;
import com.koinonia.safety.model.gateways.ReportRepository;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

/** Anyone with an account tells the church what worries them, and follows what happened with it. */
public class ReportPeopleUseCase {
    static final int SHOWN = 50;

    private final People people;
    private final Protection protection;
    private final ReportRepository reports;
    private final Clock clock;

    public ReportPeopleUseCase(People people, Protection protection, ReportRepository reports, Clock clock) {
        this.people = people;
        this.protection = protection;
        this.reports = reports;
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
        final Report report = Report.send(reporter, written.category(), written.description(), written.person(),
                accountId, written.avoid(), clock.instant());
        // Only the ones that can be stored count for the limit.
        protection.reporter(subject);
        reports.add(report);
        return report;
    }

    public record NewReport(ReportCategory category, String description, String person, UUID accountId, Avoid avoid) {
    }
}
