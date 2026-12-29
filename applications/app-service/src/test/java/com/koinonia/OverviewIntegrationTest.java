package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class OverviewIntegrationTest extends IntegrationTest {
    private static final String SECRETARY = "0193f000-0000-7000-9000-000000000011";
    private static final String WELCOMER = "0193f000-0000-7000-9000-000000000008";
    private static final String SUMMARY = "/api/v1/admin/service-summary";

    @BeforeEach
    @AfterEach
    void nobodyNew() {
        jdbc.sql("TRUNCATE newcomers.welcome, newcomers.welcome_event").update();
    }

    @Test
    void theOfficeReadsFiguresAndNoNames() {
        jdbc.sql("""
                INSERT INTO newcomers.welcome (id, guest_name, channel, phone, interests, created_at, changed_at,
                                               version)
                VALUES ('0193f000-0000-7000-f000-000000000077', 'Visita Inventada', 'CALL', '+573001234567',
                        ARRAY['KNOW'], now(), now(), 1)
                """).update();
        jdbc.sql("""
                INSERT INTO newcomers.welcome_event (welcome_id, kind, done_at)
                VALUES ('0193f000-0000-7000-f000-000000000077', 'REGISTERED', now()),
                       ('0193f000-0000-7000-f000-000000000077', 'CORRECTED', now()),
                       ('0193f000-0000-7000-f000-000000000078', 'ASKED', now() - interval '31 days')
                """).update();
        assertThat(mvc.get().uri(SUMMARY).with(bearer(SECRETARY))).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"minimum":5,"trips":{"open":0,"free":0,"asked":0},
                 "newcomers":{"days":30,"arrived":null,"waiting":1,"silent":0,"talked":0,
                              "interests":{"KNOW":null,"COMPANY":0,"LEARN":0,"TAKE_PART":0}}}""");
        assertThat(mvc.get().uri(SUMMARY).with(bearer(SECRETARY))).bodyText().contains("groups", "services")
                .doesNotContain("Inventada", "+57");
        assertThat(mvc.get().uri(SUMMARY).with(bearer(WELCOMER))).hasStatus(HttpStatus.FORBIDDEN);
    }
}
