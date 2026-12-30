package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.TestPropertySource;

/**
 * RNF-PERF-01: fifty people at once over five thousand invented records. It is not part of each build:
 * {@code KOINONIA_LOAD=1 ./gradlew :app-service:test --tests '*LoadTest' -i}.
 */
@EnabledIfEnvironmentVariable(named = "KOINONIA_LOAD", matches = "1")
@TestPropertySource(properties = "POLICIES_KEPT=30s")
class LoadTest extends IntegrationTest {
    private static final int PEOPLE = 5000;
    private static final int TOGETHER = 50;
    private static final int ROUNDS = 12;
    private static final String PASTOR = "0193f000-0000-7000-9000-000000000010";
    private static final long COMMON = 700;
    private static final long RADAR = 1500;
    /** Two hundred people and forty homes, three times, asked now and then by a pastor. */
    private static final long PLANNING = 4000;
    private static final List<String> OF_ANYONE = List.of("/me", "/events", "/community/nearby?within=TWO_KM",
            "/community/talents?text=carpintero", "/community/groups", "/me/assistant",
            "/community/nearby?within=FIVE_KM",
            "/me/privacy", "/me/groups", "/community/market");
    private static final List<String> OF_THE_OFFICE = List.of("/admin/records?text=persona%201234",
            "/admin/territorial-summary", "/admin/indicators", "PLAN");
    private static final String PLAN = "{\"goal\":\"SPREAD\",\"day\":\"FRIDAY\",\"time\":\"19:00\","
            + "\"rhythm\":\"EVERY_WEEK\"}";

    @LocalServerPort
    private int port;

    @Test
    void fiftyPeopleAtOnceAreAnsweredInTime() throws InterruptedException {
        invent();
        final Map<String, List<Long>> times = new ConcurrentHashMap<>();
        final Map<String, Integer> failed = new ConcurrentHashMap<>();
        try (HttpClient http = HttpClient.newHttpClient()) {
            // The first answers also load the code: nobody waits for that twice.
            ask(http, "carga-1", OF_ANYONE, new ConcurrentHashMap<>(), new ConcurrentHashMap<>());
            ask(http, PASTOR, OF_THE_OFFICE, new ConcurrentHashMap<>(), new ConcurrentHashMap<>());
            try (ExecutorService people = Executors.newVirtualThreadPerTaskExecutor()) {
                for (int each = 1; each <= TOGETHER; each++) {
                    final boolean office = each % 25 == 0;
                    final String subject = office ? PASTOR : "carga-" + each * 7;
                    people.execute(() -> {
                        for (int round = 0; round < ROUNDS; round++) {
                            ask(http, subject, office ? OF_THE_OFFICE : OF_ANYONE, times, failed);
                        }
                    });
                }
            }
        }
        final List<Long> all = times.values().stream().flatMap(List::stream).toList();
        System.out.println("CARGA total " + all.size() + " p50 " + part(all, 50) + " p95 " + part(all, 95) + " p99 "
                + part(all, 99) + " fallos " + failed);
        times.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(each -> System.out.println("CARGA "
                + each.getKey() + " n " + each.getValue().size() + " p50 " + part(each.getValue(), 50) + " p95 "
                + part(each.getValue(), 95)));
        assertThat(failed).isEmpty();
        times.forEach((path, took) -> assertThat(part(took, 95)).as(path)
                .isLessThanOrEqualTo("PLAN".equals(path) ? PLANNING : path.contains("nearby") ? RADAR : COMMON));
    }

    private void ask(HttpClient http, String subject, List<String> paths, Map<String, List<Long>> times,
                     Map<String, Integer> failed) {
        for (final String path : paths) {
            final boolean plan = "PLAN".equals(path);
            final HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port
                    + "/api/v1" + (plan ? "/admin/group-plans" : path))).header("Authorization", "Bearer " + subject)
                    .header("Content-Type", "application/json").timeout(Duration.ofSeconds(30));
            final long start = System.nanoTime();
            try {
                final int status = http.send(plan ? request.POST(HttpRequest.BodyPublishers.ofString(PLAN)).build()
                        : request.build(), HttpResponse.BodyHandlers.ofString()).statusCode();
                times.computeIfAbsent(path, each -> Collections.synchronizedList(new ArrayList<>()))
                        .add((System.nanoTime() - start) / 1_000_000);
                if (status != 200) {
                    failed.merge(path + " " + status, 1, Integer::sum);
                }
            } catch (java.io.IOException broken) {
                failed.merge(path + " " + broken.getClass().getSimpleName(), 1, Integer::sum);
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static long part(List<Long> times, int percent) {
        final List<Long> sorted = times.stream().sorted().toList();
        return sorted.get(Math.min(sorted.size() - 1, sorted.size() * percent / 100));
    }

    private void invent() {
        jdbc.sql("""
                INSERT INTO access.account (id, identity_subject, display_name, status, verification)
                SELECT gen_random_uuid(), 'carga-' || i, 'Persona ' || i, 'ACTIVE', 'VERIFIED'
                FROM generate_series(1, :people) i""").param("people", PEOPLE).update();
        jdbc.sql("""
                INSERT INTO people.personal_data (account_id, birth_date, neighborhood, updated_at)
                SELECT id, date '1980-01-01', 'San Antonio', now() FROM access.account
                WHERE identity_subject LIKE 'carga-%'""").update();
        jdbc.sql("""
                INSERT INTO people.official_record (id, account_id, legal_name, membership, version, updated_at)
                SELECT gen_random_uuid(), id, display_name || ' de Prueba', 'MEMBER', 1, now() FROM access.account
                WHERE identity_subject LIKE 'carga-%'""").update();
        jdbc.sql("""
                INSERT INTO privacy.consent_event (account_id, purpose, audience, granted, policy_version, origin,
                    actor_id, decided_at)
                SELECT a.id, p.purpose, p.audience, true, (SELECT max(version) FROM privacy.policy), 'WEB', a.id, now()
                FROM access.account a CROSS JOIN (VALUES ('PERSONAL_DATA', 'CHURCH_OFFICE'),
                    ('COMMUNITY_PROFILE', 'COMMUNITY'), ('COMMUNITY_NEIGHBORHOOD', 'COMMUNITY'),
                    ('COMMUNITY_TALENTS', 'COMMUNITY'), ('COMMUNITY_NEARBY', 'COMMUNITY')) p(purpose, audience)
                WHERE a.identity_subject LIKE 'carga-%'""").update();
        jdbc.sql("""
                INSERT INTO nearby.home (account_id, latitude, longitude, shown_latitude, shown_longitude, moved_at)
                SELECT id, lat, lon, lat + 0.0002, lon + 0.0002, now() FROM (SELECT id, 3.33 + random() * 0.16 lat,
                    -76.57 + random() * 0.09 lon FROM access.account
                    WHERE identity_subject LIKE 'carga-%') a""").update();
        jdbc.sql("""
                INSERT INTO talents.talent (id, account_id, kind, category, title, terms, review, version)
                SELECT gen_random_uuid(), id, 'TRADE', 'HOME_REPAIR',
                    CASE WHEN random() < 0.05 THEN 'Carpintero' ELSE 'Oficio de prueba' END, 'PAID', 'NONE', 1
                FROM access.account WHERE identity_subject LIKE 'carga-%'""").update();
        jdbc.sql("""
                INSERT INTO groups.interest (account_id, asked_at) SELECT id, now() FROM access.account
                WHERE identity_subject LIKE 'carga-%' ORDER BY id LIMIT 200""").update();
        jdbc.sql("""
                INSERT INTO groups.home_offer (id, account_id, availability, capacity, days, starts_at, ends_at,
                    frequency, rest_week, children, parking, way_in, status, paused, created_at, changed_at, version)
                SELECT gen_random_uuid(), id, 'ALWAYS', 12, ARRAY['FRIDAY'], '18:00', '21:00', 'EVERY_WEEK', false,
                    true, true, 'NO_STAIRS', 'APPROVED', false, now(), now(), 1 FROM access.account
                WHERE identity_subject LIKE 'carga-%' ORDER BY id DESC LIMIT 40""").update();
        jdbc.sql("ANALYZE").update();
    }
}
