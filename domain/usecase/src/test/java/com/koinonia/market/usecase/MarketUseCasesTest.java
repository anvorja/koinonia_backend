package com.koinonia.market.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.NeedsOffice;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.access.Supervision;
import com.koinonia.market.model.Ad;
import com.koinonia.market.model.AdDetails;
import com.koinonia.market.model.Application;
import com.koinonia.market.model.Contract;
import com.koinonia.market.model.MarketEvent;
import com.koinonia.market.model.MarketException;
import com.koinonia.notices.Notices;
import com.koinonia.people.CommunityProfiles;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.UnitOfWork;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** COL-01, COL-03 and AT-18. */
class MarketUseCasesTest {
    private static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };
    private static final AdDetails BUSINESS = AdDetails.business("Tortas de Ana", "Tortas por encargo", "San Fernando",
            true, "Escríbeme al 300");
    private static final AdDetails JOB = AdDetails.job("Auxiliar de bodega", "Recibir y ordenar", "Centro",
            "Ferretería Luz", "Lunes a viernes", Contract.FIXED_TERM, "Salario mínimo");
    private static final String MESSAGE = "Tengo dos años de experiencia";
    private static final String REASON = "Piden dinero";
    private static final String ANA = "ana";
    private static final String BETO = "beto";
    private static final String LUZ = "luz";
    private static final String OFFICE = "secre";
    private static final String BOSS = "superadmin";
    private static final String NOT_FOUND = "NOT_FOUND";
    private static final String NOT_READY = "NOT_READY";
    private static final String CHANGED = "MARKET_CHANGED";

    private final Map<String, UUID> accounts = new LinkedHashMap<>();
    private final Set<UUID> community = new LinkedHashSet<>();
    private final Set<UUID> apart = new LinkedHashSet<>();
    private final Set<UUID> hidden = new LinkedHashSet<>();
    private final Set<Purpose> granted = EnumSet.allOf(Purpose.class);
    private final List<String> told = new ArrayList<>();
    private final InMemoryMarket stored = new InMemoryMarket();
    private Set<Purpose> lateConsents;
    private boolean adult = true;
    private boolean phones = true;
    private Instant now = Instant.parse("2026-12-29T15:00:00Z");
    private AdsUseCase ads;
    private ApplyUseCase applying;
    private ReviewMarketUseCase review;
    private ForgetMarketUseCase forget;

    @BeforeEach
    void aCommunity() {
        for (final String name : List.of("pastor", OFFICE, ANA, BETO, LUZ, "visita", BOSS)) {
            accounts.put(name, UUID.randomUUID());
        }
        community.addAll(accounts.values());
        community.remove(id("visita"));
        final People people = fake(People.class, (method, given) -> switch (method) {
            case "caller" -> identity(id((String) given[0]));
            case "findAll" -> ((Collection<?>) given[0]).stream().map(each -> identity((UUID) each)).toList();
            case "mayLook" -> community.contains(id((String) given[0]));
            default -> community.contains(given[0]);
        });
        final List<Identity> officers = List.of(identity(id("pastor")), identity(id(OFFICE)));
        final NeedsOffice office = fake(NeedsOffice.class, (method, given) -> switch (method) {
            case "officers" -> officers;
            case "isOfficer" -> officers.contains(identity(id((String) given[0])));
            default -> officers.stream().filter(each -> each.id().equals(id((String) given[0]))).findFirst()
                    .orElseThrow(MarketException::onlyCommunity);
        });
        final Notices notices = (kind, whom) -> whom.forEach(each -> told.add(kind + " " + nameOf(each)));
        final Clock clock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now;
            }
        };
        final KeepMarketUseCase keep = new KeepMarketUseCase(people, office,
                fake(Consents.class, (method, given) ->
                        "givenUntilCommit".equals(method) && lateConsents != null ? lateConsents : granted),
                fake(MinorRecords.class, (method, given) -> adult),
                fake(Safeguards.class, (method, given) -> "areApart".equals(method)
                        ? apart.contains(given[0]) && apart.contains(given[1]) : hidden.contains(given[0])),
                stored, notices, clock);
        final Quotas quotas = fake(Quotas.class, (method, given) -> null);
        ads = new AdsUseCase(keep, quotas, stored, stored.applications, DIRECT);
        applying = new ApplyUseCase(keep, quotas, fake(CommunityProfiles.class, (method, given) ->
                phones ? Optional.of("300 " + nameOf((UUID) given[0])) : Optional.empty()), stored,
                stored.applications, DIRECT);
        final Supervision supervision = fake(Supervision.class, (method, given) -> {
            if (!BOSS.equals(given[0])) {
                throw MarketException.onlyCommunity();
            }
            return null;
        });
        review = new ReviewMarketUseCase(keep, supervision, ads, stored, stored.applications, DIRECT);
        forget = new ForgetMarketUseCase(keep, ads, stored, stored.applications, DIRECT);
    }

    @Test
    void theOfficeReadsItBeforeTheCommunity() {
        ads.propose(ANA, BUSINESS);
        assertThat(told).containsExactly("MARKET_WAITING pastor", "MARKET_WAITING secre");
        assertThat(ads.list(BETO).ads()).isEmpty();
        final Ad waiting = review.board(OFFICE).ads().getFirst();
        fails("COMMUNITY_ONLY", () -> review.board(BETO));
        fails(CHANGED, () -> review.decide(OFFICE, waiting.id(), true, null, 7));
        review.decide(OFFICE, waiting.id(), true, null, 1);
        assertThat(told).contains("MARKET_ANSWERED ana");
        assertThat(ads.list(BETO).ads()).singleElement()
                .satisfies(each -> assertThat(each.owner().displayName()).isEqualTo(ANA));
        assertThat(ads.list(ANA)).satisfies(each -> {
            assertThat(each.ads()).isEmpty();
            assertThat(each.own()).singleElement().returns(false, AdsUseCase.Own::lapsed);
            assertThat(each.office()).isFalse();
        });
        ads.edit(ANA, waiting.id(), BUSINESS, 2);
        assertThat(ads.list(BETO).ads()).isEmpty();
        review.decide(OFFICE, waiting.id(), false, REASON, 3);
        assertThat(stored.ads.get(waiting.id()).status()).isEqualTo(Ad.Status.REJECTED);
        fails(NOT_FOUND, () -> ads.edit(BETO, waiting.id(), BUSINESS, 4));
        fails(NOT_FOUND, () -> review.decide(OFFICE, UUID.randomUUID(), true, null, 1));
    }

    @Test
    void whoRunsThePlatformOnlyTakesBackWhatIsPublished() {
        final UUID job = published(ANA, OFFICE, JOB);
        applying.apply(BETO, job, MESSAGE, false);
        told.clear();
        fails("COMMUNITY_ONLY", () -> review.remove(OFFICE, job, REASON));
        fails("INVALID_MARKET", () -> review.remove(BOSS, job, " "));
        review.remove(BOSS, job, REASON);
        assertThat(told).containsExactly("JOB_CHANGED beto", "MARKET_ANSWERED ana");
        assertThat(stored.ads.get(job).answer()).isEqualTo(REASON);
        assertThat(ads.list(BETO).ads()).isEmpty();
        fails(CHANGED, () -> review.remove(BOSS, job, REASON));
        fails(NOT_FOUND, () -> review.remove(BOSS, UUID.randomUUID(), REASON));
    }

    @Test
    void nobodyReviewsWhatIsTheirs() {
        final UUID own = published(OFFICE, "pastor", JOB);
        assertThat(ads.list(OFFICE).office()).isTrue();
        fails("OWN_AD", () -> review.decide(OFFICE, own, false, REASON, 2));
    }

    @Test
    void onlyVerifiedAdultsWhoAcceptTakePart() {
        final UUID job = published(ANA, OFFICE, JOB);
        fails("COMMUNITY_ONLY", () -> ads.list("visita"));
        adult = false;
        assertThat(ads.list(BETO).need()).isEqualTo(KeepMarketUseCase.Need.ADULT);
        fails(NOT_READY, () -> ads.propose(BETO, BUSINESS));
        fails(NOT_READY, () -> applying.apply(BETO, job, MESSAGE, false));
        adult = true;
        lateConsents = Set.of();
        fails(NOT_READY, () -> applying.apply(BETO, job, MESSAGE, false));
        lateConsents = null;
        granted.clear();
        assertThat(ads.list(BETO).need()).isEqualTo(KeepMarketUseCase.Need.CONSENT);
        fails(NOT_READY, () -> ads.propose(BETO, BUSINESS));
    }

    @Test
    void onlyWhoPublishedTheJobReadsTheApplications() {
        final UUID job = published(ANA, OFFICE, JOB);
        applying.apply(BETO, job, MESSAGE, true);
        applying.apply(LUZ, job, MESSAGE, false);
        assertThat(told).contains("JOB_APPLIED ana");
        assertThat(ads.list(ANA).own().getFirst().applications()).isEqualTo(2);
        assertThat(review.board(OFFICE).applications()).containsEntry(job, 2);
        final List<ApplyUseCase.Received> received = applying.received(ANA, job);
        assertThat(received).extracting(ApplyUseCase.Received::phone)
                .containsExactly(Optional.of("300 beto"), Optional.empty());
        assertThat(received.getFirst().toString()).doesNotContain(BETO, "300");
        for (final String other : List.of(OFFICE, BETO)) {
            fails(NOT_FOUND, () -> applying.received(other, job));
            fails(NOT_FOUND, () -> applying.answer(other, received.getFirst().application().id(), true, null));
        }
        applying.answer(ANA, received.getFirst().application().id(), true, "Te llamo mañana");
        applying.answer(ANA, received.getLast().application().id(), false, null);
        assertThat(told).contains("JOB_CHANGED beto", "JOB_CHANGED luz");
        assertThat(applying.mine(BETO)).singleElement().satisfies(each -> {
            assertThat(each.application().status()).isEqualTo(Application.Status.CHOSEN);
            assertThat(each.job().id()).isEqualTo(job);
        });
        // Who applied leaves no trace that outlives the application.
        assertThat(stored.events).noneMatch(each -> id(BETO).equals(each.by()));
        fails(NOT_FOUND, () -> applying.withdraw(LUZ, received.getFirst().application().id()));
        applying.withdraw(BETO, received.getFirst().application().id());
        assertThat(applying.mine(BETO)).isEmpty();
        hidden.add(id(LUZ));
        assertThat(applying.received(ANA, job)).isEmpty();
    }

    @Test
    void applyingHasItsConditions() {
        final UUID job = published(ANA, OFFICE, JOB);
        final UUID business = published(ANA, OFFICE, BUSINESS);
        applying.apply(BETO, job, MESSAGE, false);
        fails("ALREADY_THERE", () -> applying.apply(BETO, job, MESSAGE, false));
        fails("INVALID_MARKET", () -> applying.apply(ANA, job, MESSAGE, false));
        fails(NOT_FOUND, () -> applying.apply(BETO, business, MESSAGE, false));
        fails(NOT_FOUND, () -> applying.received(ANA, business));
        phones = false;
        fails(NOT_READY, () -> applying.apply(LUZ, job, MESSAGE, true));
        apart.addAll(List.of(id(ANA), id(LUZ)));
        assertThat(ads.list(LUZ).ads()).isEmpty();
        fails(NOT_FOUND, () -> applying.apply(LUZ, job, MESSAGE, false));
        now = now.plus(Duration.ofDays(31));
        fails(NOT_FOUND, () -> applying.apply("pastor", job, MESSAGE, false));
        now = now.minus(Duration.ofDays(31));
        for (int each = 1; each < Application.MAX_OPEN; each++) {
            applying.apply(BETO, published("pastor", OFFICE, JOB, each), MESSAGE, false);
        }
        final UUID last = published(LUZ, OFFICE, JOB);
        fails("FULL", () -> applying.apply(BETO, last, MESSAGE, false));
    }

    @Test
    void whoAppliedLearnsThatItIsOver() {
        final UUID job = published(ANA, OFFICE, JOB);
        applying.apply(BETO, job, MESSAGE, false);
        told.clear();
        fails(NOT_FOUND, () -> ads.close(BETO, job, 2));
        review.decide(OFFICE, job, false, REASON, 2);
        assertThat(told).containsExactly("JOB_CHANGED beto", "MARKET_ANSWERED ana");
        assertThat(stored.ads.get(job).answer()).isEqualTo(REASON);

        final UUID other = published(ANA, OFFICE, JOB);
        ads.close(ANA, other, 2);
        assertThat(stored.events.getLast().kind()).isEqualTo(MarketEvent.Kind.CLOSED);
        final UUID third = published(ANA, OFFICE, JOB);
        stored.late = true;
        fails(CHANGED, () -> ads.close(ANA, third, 2));
    }

    @Test
    void nobodyFillsTheListAlone() {
        for (int each = 0; each < Ad.MAX_PER_PERSON; each++) {
            ads.propose(ANA, BUSINESS);
        }
        fails("FULL", () -> ads.propose(ANA, BUSINESS));
        ads.close(ANA, stored.ads.keySet().iterator().next(), 1);
        ads.propose(ANA, BUSINESS);
    }

    @Test
    void timePasses() {
        final UUID job = published(ANA, OFFICE, JOB);
        final UUID business = published(LUZ, OFFICE, BUSINESS);
        applying.apply(BETO, job, MESSAGE, false);
        assertThat(forget.closeOld() + forget.remind()).isZero();
        now = now.plus(Duration.ofDays(31));
        told.clear();
        assertThat(forget.closeOld()).isOne();
        assertThat(told).containsExactly("JOB_CHANGED beto");
        assertThat(stored.ads.get(job).status()).isEqualTo(Ad.Status.CLOSED);
        now = now.plus(Duration.ofDays(140));
        assertThat(forget.remind()).isOne();
        assertThat(told).contains("BUSINESS_ENDING luz");
        assertThat(ads.list(LUZ).own().getFirst().mayConfirm()).isTrue();
        now = now.plus(Duration.ofDays(30));
        assertThat(ads.list(LUZ).own().getFirst().lapsed()).isTrue();
        assertThat(ads.list(BETO).ads()).isEmpty();
        ads.confirm(LUZ, business, 2);
        assertThat(ads.list(BETO).ads()).hasSize(1);
        assertThat(forget.forgetOld()).isOne();
        assertThat(stored.forgotten).containsExactly("2027-06-18T15:00:00Z 2027-01-18");
    }

    @Test
    void nothingStaysWithoutConsent() {
        final UUID job = published(ANA, OFFICE, JOB);
        final UUID closed = published(ANA, OFFICE, JOB);
        applying.apply(BETO, job, MESSAGE, false);
        applying.apply(BETO, closed, MESSAGE, false);
        applying.apply(LUZ, job, MESSAGE, false);
        ads.close(ANA, closed, 2);
        forget.erase(id(LUZ));
        assertThat(applying.received(ANA, job)).hasSize(1);
        told.clear();
        forget.erase(id(ANA));
        assertThat(told).containsExactly("JOB_CHANGED beto");
        assertThat(stored.ads).isEmpty();
        assertThat(stored.sent).isEmpty();
    }

    private UUID published(String owner, String officer, AdDetails details) {
        return published(owner, officer, details, 0);
    }

    /** @param round ads that its owner had closed before, to not reach the limit */
    private UUID published(String owner, String officer, AdDetails details, int round) {
        final Ad ad = Ad.propose(id(owner), details, now.plusSeconds(round));
        stored.add(ad);
        review.decide(officer, ad.id(), true, null, 1);
        return ad.id();
    }

    private UUID id(String name) {
        return accounts.get(name);
    }

    private String nameOf(UUID id) {
        return accounts.entrySet().stream().filter(each -> each.getValue().equals(id)).findFirst().orElseThrow()
                .getKey();
    }

    private Identity identity(UUID id) {
        return new Identity(id, nameOf(id), "00000000");
    }

    private static void fails(String code, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOf(DomainException.class).hasFieldOrPropertyWithValue("code", code);
    }

    private interface Answer {
        Object to(String method, Object... given);
    }

    private static <T> T fake(Class<T> type, Answer answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, given) -> answer.to(method.getName(), given)));
    }
}
