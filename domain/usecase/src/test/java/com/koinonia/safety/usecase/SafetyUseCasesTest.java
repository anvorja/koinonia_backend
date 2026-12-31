package com.koinonia.safety.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Protection;
import com.koinonia.access.Protector;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.SentNotices;
import com.koinonia.safety.model.Avoid;
import com.koinonia.safety.model.Report;
import com.koinonia.safety.model.ReportCategory;
import com.koinonia.safety.model.ReportEvent;
import com.koinonia.safety.model.ReportEvent.Kind;
import com.koinonia.safety.model.ReportOutcome;
import com.koinonia.safety.model.ReportStatus;
import com.koinonia.safety.model.gateways.ReportRepository;
import com.koinonia.safety.model.gateways.SafeguardRepository;
import com.koinonia.safety.usecase.ReportPeopleUseCase.NewReport;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class SafetyUseCasesTest {
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-25T12:00:00Z"), ZoneOffset.UTC);
    private final Church church = new Church();
    private final Reports reports = new Reports();
    private final Guards guards = new Guards();
    private final Map<UUID, String> talents = new LinkedHashMap<>();
    private final SentNotices notices = new SentNotices();
    private final ReportPeopleUseCase report = new ReportPeopleUseCase(church, church, reports,
            (account, talent) -> Optional.ofNullable(talents.get(talent)), notices, new Direct(), clock);
    private final BlockPeopleUseCase block = new BlockPeopleUseCase(church, guards, clock);
    private final CheckSafeguardsUseCase check = new CheckSafeguardsUseCase(guards);
    private final AttendReportsUseCase attend =
            new AttendReportsUseCase(church, church, reports, guards, new Direct(), clock);
    private final UUID ana = church.add("ana");
    private final UUID luis = church.add("luis");
    private final UUID carer = church.add("carer");

    @Test
    void onlyAnUrgentReportIsToldAndOnlyToWhoMayReadIt() {
        report.send("ana", written(luis));
        assertThat(notices.all()).isEmpty();
        report.send("ana", new NewReport(ReportCategory.VIOLENCE, "Algo que pasó", null, null, null, null));
        assertThat(notices.all()).containsExactly(new SentNotices.Sent(NoticeKind.URGENT_REPORT, carer));
        report.send("luis", new NewReport(ReportCategory.VIOLENCE, "Algo que pasó", null, null, null, Avoid.CARE_TEAM));
        assertThat(notices.all()).hasSize(1);
    }

    @Test
    void theTalentIsKeptAsItWasRead() {
        final UUID talent = UUID.randomUUID();
        talents.put(talent, "Contadora");
        final Report about = report.send("ana", about(luis, talent));
        talents.put(talent, "Otra cosa");
        assertThat(about.talent()).isEqualTo("Contadora");
        assertThat(attend.view("carer", about.id()).report().talent()).isEqualTo("Contadora");
        assertThat(report.send("ana", about(luis, UUID.randomUUID())).talent()).isNull();
        assertThat(report.send("ana", about(null, talent)).talent()).isNull();
    }

    @Test
    void eachPersonFollowsTheirOwnReports() {
        final Report sent = report.send("ana", written(luis));
        assertThat(sent.accountId()).isEqualTo(luis);
        assertThat(report.list("ana")).containsExactly(sent);
        assertThat(report.list("luis")).isEmpty();
        assertThat(report.send("ana", written(UUID.randomUUID())).accountId()).isNull();
        assertThat(church.counted).isEqualTo(2);
        rejected("INVALID_REPORT", () -> report.send("ana",
                new NewReport(null, "Algo que pasó", null, null, null, null)));
        assertThat(church.counted).isEqualTo(2);
    }

    @Test
    void attendingOneLeavesEveryStep() {
        final UUID id = report.send("ana", written(null)).id();
        attend.take("carer", id, 1);
        rejected("REPORT_CHANGED", () -> attend.take("carer", id, 1));
        attend.note("carer", id, "Hablé con Ana");
        rejected("REPORT_STATUS", () -> attend.hideProfile("carer", id, "Texto ofensivo"));
        rejected("NOT_FOUND", () -> attend.link("carer", id, "nadie", 2));
        attend.link("carer", id, "luis", 2);
        attend.hideProfile("carer", id, "Texto ofensivo");
        rejected("REPORT_CHANGED", () -> attend.hideProfile("carer", id, "Texto ofensivo"));
        assertThat(check.isProfileHidden(luis)).isTrue();
        assertThat(attend.view("carer", id)).satisfies(file -> {
            assertThat(file.mine()).isTrue();
            assertThat(file.profileHidden()).isTrue();
            assertThat(file.suspended()).isFalse();
            assertThat(file.reporter().id()).isEqualTo(ana);
            assertThat(file.account().id()).isEqualTo(luis);
        });
        assertThat(reports.reads).containsExactly(carer);
        attend.showProfile("carer", id);
        attend.link("carer", id, " ", 3);
        attend.close("carer", id, ReportOutcome.NO_MEASURES, "Ya lo atendimos", 4);
        attend.reopen("carer", id, "Llegó algo nuevo", 5);
        assertThat(reports.events).extracting(ReportEvent::kind).containsExactly(Kind.TAKEN, Kind.NOTE, Kind.LINKED,
                Kind.PROFILE_HIDDEN, Kind.PROFILE_SHOWN, Kind.UNLINKED, Kind.CLOSED, Kind.REOPENED);
        reports.busy = true;
        rejected("REPORT_CHANGED", () -> attend.close("carer", id, ReportOutcome.MEASURES, "Ya lo atendimos", 6));
    }

    @Test
    void theQueueHidesWhatIsAboutTheOneWhoLooks() {
        report.send("ana", written(carer));
        report.send("ana", new NewReport(ReportCategory.OTHER, "Algo que pasó", null, null, null, Avoid.CARE_TEAM));
        final Report normal = report.send("ana", written(luis));
        final Report urgent = report.send("ana",
                new NewReport(ReportCategory.VIOLENCE, "Algo que pasó", null, null, null, null));
        assertThat(attend.list("carer", false)).extracting(listed -> listed.report().id())
                .containsExactly(urgent.id(), normal.id());
        assertThat(attend.list("carer", true)).isEmpty();
        rejected("REPORT_NOT_FOUND", () -> attend.view("carer", UUID.randomUUID()));
    }

    @Test
    void aBlockSeparatesBoth() {
        block.block("ana", luis);
        assertThat(check.areApart(luis, ana)).isTrue();
        assertThat(block.list("ana")).extracting(Identity::id).containsExactly(luis);
        rejected("INVALID_REPORT", () -> block.block("ana", ana));
        rejected("NOT_FOUND", () -> block.block("ana", UUID.randomUUID()));
        block.unblock("ana", luis);
        assertThat(check.areApart(luis, ana)).isFalse();
        block.block("ana", luis);
        new ForgetBlocksUseCase(guards).eraseAccount(luis);
        assertThat(guards.findBlocked(ana)).isEmpty();
        for (int each = 0; each < BlockPeopleUseCase.MAX; each++) {
            guards.block(ana, UUID.randomUUID(), clock.instant());
        }
        rejected("TOO_MANY_BLOCKS", () -> block.block("ana", luis));
    }

    private static NewReport about(UUID accountId, UUID talentId) {
        return new NewReport(ReportCategory.FRAUD, "Algo que pasó", null, accountId, talentId, null);
    }

    private static NewReport written(UUID accountId) {
        return new NewReport(ReportCategory.HARASSMENT, "Algo que pasó", "Alguien", accountId, null, Avoid.NOBODY);
    }

    private static void rejected(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(DomainException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }

    /** Codes are the names, to keep it short. */
    private static final class Church implements People, Protection {
        private final Map<String, Identity> known = new LinkedHashMap<>();
        private int counted;

        UUID add(String subject) {
            known.put(subject, new Identity(UUID.randomUUID(), subject, subject));
            return known.get(subject).id();
        }

        @Override
        public Identity caller(String subject) {
            return known.get(subject);
        }

        @Override
        public Identity recordKeeper(String subject) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Identity> findAll(Collection<UUID> ids) {
            return known.values().stream().filter(person -> ids.contains(person.id())).toList();
        }

        @Override
        public boolean isInCommunity(UUID accountId) {
            return true;
        }

        @Override
        public Identity reporter(String subject) {
            counted++;
            return caller(subject);
        }

        @Override
        public List<Protector> protectors() {
            return List.of(protector("ana"), protector("carer"));
        }

        @Override
        public Protector protector(String subject) {
            return new Protector(caller(subject), false, true);
        }

        @Override
        public Optional<Identity> findByCode(String code) {
            return Optional.ofNullable(known.get(code));
        }

        @Override
        public boolean isSuspended(UUID accountId) {
            return false;
        }
    }

    private static final class Reports implements ReportRepository {
        private final Map<UUID, Report> stored = new LinkedHashMap<>();
        private final List<ReportEvent> events = new ArrayList<>();
        private final List<UUID> reads = new ArrayList<>();
        private boolean busy;

        @Override
        public void add(Report report) {
            stored.put(report.id(), report);
        }

        @Override
        public Optional<Report> findById(UUID id) {
            return Optional.ofNullable(stored.get(id));
        }

        @Override
        public List<Report> findByReporter(UUID reporterId, int limit) {
            return stored.values().stream().filter(report -> report.reporterId().equals(reporterId)).toList();
        }

        @Override
        public List<Report> findByClosed(boolean closed, int limit) {
            return stored.values().stream().filter(report -> closed == (report.status() == ReportStatus.CLOSED))
                    .toList();
        }

        @Override
        public boolean update(Report report) {
            if (!busy) {
                stored.put(report.id(), report);
            }
            return !busy;
        }

        @Override
        public void record(ReportEvent event) {
            events.add(event);
        }

        @Override
        public List<ReportEvent> findEvents(UUID reportId) {
            return events;
        }

        @Override
        public void recordRead(UUID reportId, UUID readBy, Instant at) {
            reads.add(readBy);
        }
    }

    private static final class Guards implements SafeguardRepository {
        private final Map<UUID, List<UUID>> blocks = new LinkedHashMap<>();
        private final Set<UUID> hidden = new HashSet<>();

        @Override
        public void block(UUID blocker, UUID blocked, Instant at) {
            blocks.computeIfAbsent(blocker, key -> new ArrayList<>()).add(blocked);
        }

        @Override
        public void unblock(UUID blocker, UUID blocked) {
            blocks.get(blocker).remove(blocked);
        }

        @Override
        public void forget(UUID accountId) {
            blocks.remove(accountId);
            blocks.values().forEach(each -> each.remove(accountId));
        }

        @Override
        public List<UUID> findBlocked(UUID blocker) {
            return blocks.getOrDefault(blocker, List.of());
        }

        @Override
        public boolean existsBlockBetween(UUID one, UUID other) {
            return findBlocked(one).contains(other) || findBlocked(other).contains(one);
        }

        @Override
        public boolean hideProfile(UUID accountId, UUID reportId, Instant at) {
            return hidden.add(accountId);
        }

        @Override
        public boolean showProfile(UUID accountId) {
            return hidden.remove(accountId);
        }

        @Override
        public boolean isProfileHidden(UUID accountId) {
            return hidden.contains(accountId);
        }
    }

    private static final class Direct implements UnitOfWork {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }
}
