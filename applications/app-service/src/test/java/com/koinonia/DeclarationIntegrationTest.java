package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class DeclarationIntegrationTest extends IntegrationTest {
    private static final String SECRETARY = "0193f000-0000-7000-9000-000000000011";
    private static final String MINE = "/me/declaration";
    private static final String QUEUE = "/admin/declarations";
    private static final String DECLARED = """
            {"legalName":"Olga Prueba Ejemplo","birthDate":"1970-04-05","membership":"MEMBER",
             "attendingSince":"1999-01-10","baptism":"CONFIRMED","phone":"3001234567","reference":"El coro"}""";
    private static final String CONFIRMED = """
            {"legalName":"Olga Prueba Ejemplo","birthDate":"1970-04-05","membership":"RECOGNIZED",
             "note":"La conoce el pastor","version":%d,
             "confirmed":["LEGAL_NAME","BIRTH_DATE","MEMBERSHIP"]}""";

    private final String olga = UUID.randomUUID().toString();
    private String queued;

    @BeforeEach
    void olgaRegistersByHerself() {
        assertThat(send(HttpMethod.GET, olga, "/me", "")).hasStatusOk();
        final String account = jdbc.sql("SELECT id::text FROM access.account WHERE identity_subject = :subject")
                .param("subject", olga).query(String.class).single();
        queued = QUEUE + "/" + account;
        assertThat(send(HttpMethod.PUT, olga, MINE, DECLARED)).hasStatus(HttpStatus.CONFLICT);
        consent(true);
    }

    @AfterEach
    void onlyTheSample() {
        jdbc.sql("DELETE FROM people.declaration").update();
        jdbc.sql("DELETE FROM notices.notice").update();
        jdbc.sql("DELETE FROM people.record_access").update();
        jdbc.sql("DELETE FROM people.official_record_change WHERE record_id IN "
                + "(SELECT id FROM people.official_record WHERE legal_name LIKE 'Olga%')").update();
        jdbc.sql("DELETE FROM people.official_record WHERE legal_name LIKE 'Olga%'").update();
    }

    @Test
    void whoWasRejectedCorrectsAndEntersTheCommunity() {
        assertThat(send(HttpMethod.GET, olga, MINE, "")).hasStatusOk().bodyJson()
                .isLenientlyEqualTo("{\"declaration\":null}");
        assertThat(send(HttpMethod.PUT, olga, MINE, DECLARED)).hasStatusOk();
        assertThat(send(HttpMethod.GET, SECRETARY, QUEUE, "")).bodyJson().extractingPath("$[*].legalName").asArray()
                .containsExactly("Olga Prueba Ejemplo");
        assertThat(send(HttpMethod.GET, SECRETARY, "/me/notices", "")).bodyJson()
                .extractingPath("$.notices[*].kind").asArray().containsExactly("VERIFICATION_WAITING");
        assertThat(send(HttpMethod.POST, SECRETARY, queued + "/rejection",
                "{\"reason\":\"Falta tu segundo apellido\",\"version\":1}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.GET, olga, MINE, "")).bodyJson().isLenientlyEqualTo(
                "{\"declaration\":{\"status\":\"REJECTED\",\"answer\":\"Falta tu segundo apellido\"}}");
        assertThat(send(HttpMethod.PUT, olga, MINE, DECLARED)).bodyJson().isLenientlyEqualTo(
                "{\"declaration\":{\"status\":\"OPEN\",\"answer\":null,\"version\":2}}");
        assertThat(send(HttpMethod.POST, SECRETARY, queued + "/record", CONFIRMED.formatted(1)))
                .hasStatus(HttpStatus.CONFLICT);
        assertThat(send(HttpMethod.POST, SECRETARY, queued + "/record",
                CONFIRMED.formatted(2).replace(",\"MEMBERSHIP\"", ""))).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(send(HttpMethod.POST, SECRETARY, queued + "/record", CONFIRMED.formatted(2)))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.GET, olga, "/me/notices", "")).bodyJson().extractingPath("$.notices[*].kind")
                .asArray().containsExactlyInAnyOrder("ACCOUNT_VERIFIED", "ACCOUNT_ANSWERED");
        assertThat(send(HttpMethod.GET, olga, "/me", "")).bodyJson().extractingPath("$.communityAccess")
                .isEqualTo(true);
        assertThat(send(HttpMethod.GET, olga, "/me/data", "")).bodyJson().isLenientlyEqualTo(
                "{\"official\":{\"membership\":\"RECOGNIZED\",\"baptism\":\"UNVERIFIED\"}}");
        assertThat(send(HttpMethod.PUT, olga, MINE, DECLARED)).hasStatus(HttpStatus.CONFLICT);
        assertThat(jdbc.sql("SELECT count(*) FROM people.declaration").query(Integer.class).single()).isZero();
    }

    @Test
    void whoWasInTheRecordsIsJoinedAndNotRepeated() {
        assertThat(send(HttpMethod.POST, SECRETARY, "/admin/records", CONFIRMED.formatted(0)))
                .hasStatus(HttpStatus.CREATED);
        assertThat(send(HttpMethod.PUT, olga, MINE, DECLARED)).hasStatusOk();
        assertThat(send(HttpMethod.POST, SECRETARY, queued + "/record", CONFIRMED.formatted(1)))
                .hasStatus(HttpStatus.CONFLICT);
        final String record = jdbc.sql("SELECT id::text FROM people.official_record WHERE legal_name LIKE 'Olga%'")
                .query(String.class).single();
        assertThat(send(HttpMethod.GET, SECRETARY, queued, "")).hasStatusOk().bodyJson()
                .extractingPath("$.similar[*].id").asArray().containsExactly(record);
        assertThat(send(HttpMethod.POST, SECRETARY, queued + "/join", "{\"version\":1}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(send(HttpMethod.POST, SECRETARY, queued + "/join",
                "{\"recordId\":\"" + record + "\",\"note\":\"Mostró su cédula\",\"version\":1}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.GET, olga, "/me", "")).bodyJson().extractingPath("$.verification")
                .isEqualTo("VERIFIED");
        assertThat(send(HttpMethod.GET, SECRETARY, "/admin/records/" + record, "")).bodyJson()
                .extractingPath("$.history[*].note").asArray()
                .containsExactly("Mostró su cédula", "La conoce el pastor");
    }

    @Test
    void whatWasDeclaredGoesWithTheConsentAndOnlyTheOfficeSeesIt() {
        assertThat(send(HttpMethod.PUT, olga, MINE, DECLARED)).hasStatusOk();
        assertThat(send(HttpMethod.GET, olga, QUEUE, "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(send(HttpMethod.GET, SECRETARY, queued.replace("declarations", "accounts") + "/record", ""))
                .hasStatusOk().bodyJson().extractingPath("$.declared.legalName").isEqualTo("Olga Prueba Ejemplo");
        assertThat(send(HttpMethod.GET, PASSWORD_ONLY + SECRETARY, queued, "")).hasStatus(HttpStatus.FORBIDDEN);
        consent(false);
        assertThat(send(HttpMethod.GET, SECRETARY, QUEUE, "")).hasStatusOk().bodyJson().extractingPath("$").asArray()
                .isEmpty();
        consent(true);
        assertThat(send(HttpMethod.PUT, olga, MINE, DECLARED)).hasStatusOk();
        assertThat(send(HttpMethod.DELETE, olga, MINE, "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.GET, SECRETARY, queued, "")).hasStatus(HttpStatus.CONFLICT);
    }

    private void consent(boolean granted) {
        assertThat(send(HttpMethod.PUT, olga, "/me/privacy/PERSONAL_DATA",
                "{\"granted\":" + granted + ",\"policyVersion\":" + currentPolicy() + "}")).hasStatusOk();
    }

    private MvcTestResult send(HttpMethod method, String who, String path, String json) {
        return mvc.perform(MockMvcRequestBuilders.request(method, "/api/v1" + path).with(bearer(who))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
