package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.territory.model.CityMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class TerritoryIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String MEMBER = ID.formatted("9000", "01");
    private static final String MEMBER_ACCOUNT = ID.formatted("a000", "01");
    private static final String VISITOR = ID.formatted("9000", "03");
    private static final String COORDINATOR = ID.formatted("9000", "06");
    private static final String PASTOR = ID.formatted("9000", "10");
    private static final String SECTOR = ID.formatted("c000", "02");
    private static final String INTEREST = "/me/group-interest";
    private static final String SUMMARY = "/admin/territorial-summary";
    private static final String DRAW = "/admin/sectors/" + SECTOR + "/areas";

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE groups.interest, territory.sector_change, nearby.home, people.personal_data, "
                + "privacy.consent_event").update();
        jdbc.sql("DELETE FROM access.attempt").update();
    }

    @Test
    void someoneWaitsForAGroupAndIsForgottenWithTheirConsent() {
        assertThat(send(HttpMethod.PUT, VISITOR, INTEREST, "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(send(HttpMethod.PUT, MEMBER, INTEREST, "")).hasStatus(HttpStatus.CONFLICT);
        consent(MEMBER, true);
        assertThat(send(HttpMethod.PUT, MEMBER, "/me/data",
                "{\"birthDate\":\"1990-05-14\",\"neighborhood\":\"san antonio\"}")).hasStatusOk();
        assertThat(get(MEMBER, INTEREST)).bodyText().isEqualTo("{\"since\":null,\"near\":false,\"stepFree\":false}");
        assertThat(send(HttpMethod.PUT, MEMBER, INTEREST, "")).hasStatusOk().bodyText().contains("20");
        // The application of before sends an empty object.
        assertThat(send(HttpMethod.PUT, MEMBER, INTEREST, "{}")).hasStatusOk();
        assertThat(send(HttpMethod.PUT, MEMBER, INTEREST, "{\"near\":true,\"stepFree\":true}")).bodyText()
                .contains("\"near\":true", "\"stepFree\":true");
        assertThat(get(MEMBER, "/me/area")).bodyText().contains("AREA", "San Antonio");

        // One person alone is never shown as one, nor by name, nor with their account.
        assertThat(get(PASTOR, SUMMARY)).hasStatusOk().bodyText()
                .contains("\"name\":\"San Antonio\",\"comuna\":\"03\",\"interested\":null", "\"state\":\"FEW\"",
                        "\"needed\":15", "Alcaldía")
                .doesNotContain(MEMBER_ACCOUNT, "Marcela", "latitude");

        assertThat(send(HttpMethod.DELETE, MEMBER, INTEREST, "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(PASTOR, SUMMARY)).bodyText().contains("\"areas\":[]");
        assertThat(send(HttpMethod.PUT, MEMBER, INTEREST, "")).hasStatusOk();
        consent(MEMBER, false);
        assertThat(jdbc.sql("SELECT count(*) FROM groups.interest").query(Integer.class).single()).isZero();
    }

    /** AT-13 of the SRS: with fifteen people and nothing near, the area is flagged, and only for who looks after it. */
    @Test
    void aCoordinatorSeesOnlyTheAreasOfTheirSector() {
        jdbc.sql("""
                INSERT INTO groups.interest (account_id, asked_at)
                SELECT id, now() FROM access.account WHERE verification = 'VERIFIED' AND status = 'ACTIVE'
                """).update();
        jdbc.sql("""
                INSERT INTO nearby.home (account_id, latitude, longitude, shown_latitude, shown_longitude, moved_at)
                SELECT account_id, 3.4475, -76.5405, 3.4475, -76.5405, now() FROM groups.interest
                """).update();
        final int waiting = jdbc.sql("SELECT count(*) FROM groups.interest").query(Integer.class).single();
        assertThat(waiting).isGreaterThan(5);
        assertThat(get(COORDINATOR, SUMMARY)).hasStatusOk().bodyText().contains("\"areas\":[]", "\"ownAreas\":0",
                "\"unknown\":null", "Sector Sur").doesNotContain("San Antonio");
        final String code = sanAntonio();
        assertThat(send(HttpMethod.PUT, COORDINATOR, DRAW, "{\"areas\":[]}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(send(HttpMethod.PUT, PASTOR, DRAW, "{\"areas\":[\"x\"]}")).hasStatus(422);
        assertThat(send(HttpMethod.PUT, PASTOR, DRAW, "{\"areas\":[\"0101\"]}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(COORDINATOR, SUMMARY)).bodyText().contains("\"areas\":[]", "\"ownAreas\":1");
        assertThat(send(HttpMethod.PUT, PASTOR, DRAW, "{\"areas\":[\"" + code + "\"]}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(COORDINATOR, SUMMARY)).bodyText().contains("San Antonio");
        assertThat(get(PASTOR, "/admin/sectors")).bodyText().contains("Sector Sur", "[\"" + code + "\"]");
        assertThat(send(HttpMethod.PUT, PASTOR, DRAW, "{\"areas\":[]}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(PASTOR, "/admin/sectors")).bodyText().contains("\"areas\":[]");
    }

    @Test
    void theListOfAreasIsForWhoHasAnAccount() {
        assertThat(get(VISITOR, "/areas")).hasStatusOk().bodyText()
                .contains("San Antonio", "Los Andes (corregimiento)");
        assertThat(mvc.get().uri("/api/v1/areas")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(get(MEMBER, SUMMARY)).hasStatus(HttpStatus.FORBIDDEN);
    }

    private static String sanAntonio() {
        return CityMap.load().named("San Antonio").orElseThrow().code();
    }

    private void consent(String subject, boolean granted) {
        assertThat(send(HttpMethod.PUT, subject, "/me/privacy/PERSONAL_DATA",
                "{\"granted\":" + granted + ",\"policyVersion\":" + currentPolicy() + "}")).hasStatusOk();
    }

    private MvcTestResult get(String subject, String path) {
        return send(HttpMethod.GET, subject, path, "");
    }

    private MvcTestResult send(HttpMethod method, String subject, String path, String body) {
        return mvc.perform(MockMvcRequestBuilders.request(method, "/api/v1" + path).with(bearer(subject))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
