package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.koinonia.sharing.usecase.ReviewSharingUseCase;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Who gives never learns who receives, and only the office reads what someone needs. */
class SharingIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String MARCELA = ID.formatted("9000", "01");
    private static final String ANDRES = ID.formatted("9000", "04");
    private static final String PAOLA = ID.formatted("9000", "05");
    private static final String NURSE = ID.formatted("9000", "09");
    private static final String PASTOR = ID.formatted("9000", "10");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String SUPER_ADMIN = ID.formatted("9000", "13");
    private static final String VISITOR = ID.formatted("9000", "03");
    private static final String DESK = "/admin/sharing";
    private static final String CATALOGUE = "/community/sharing";
    private static final String OWN = "/me/sharing";
    private static final String VERSION = "{\"version\":%d}";

    @Autowired
    private ReviewSharingUseCase review;

    @BeforeEach
    void ready() {
        clean();
        for (final String who : List.of(MARCELA, ANDRES, PAOLA, NURSE)) {
            consent(who, true);
            assertThat(send(HttpMethod.PUT, who, "/me/data", "{\"birthDate\":\"1990-05-14\"}")).hasStatusOk();
        }
    }

    @AfterEach
    void clean() {
        jdbc.sql("TRUNCATE sharing.gift, sharing.need, sharing.thing, sharing.loan, sharing.problem, "
                + "sharing.sharing_event, volunteers.clearance, volunteers.volunteer_event, notices.notice, "
                + "privacy.consent_event, people.personal_data, access.attempt").update();
    }

    @Test
    void aMedicineReachesWhoNeedsItAndStaysPrivate() {
        done(send(HttpMethod.POST, MARCELA, "/me/gifts", "{\"title\":\"Amoxicilina 500\",\"medicine\":{\"expiresOn\":\""
                + today().plusDays(60) + "\",\"prescription\":true,\"fit\":true}}"));
        assertThat(send(HttpMethod.POST, MARCELA, "/me/gifts", "{\"title\":\"Jarabe\",\"medicine\":{\"expiresOn\":\""
                + today().minusDays(1) + "\",\"fit\":true}}")).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        done(send(HttpMethod.POST, ANDRES, "/me/needs", "{\"what\":\"Un antibiótico\",\"medicine\":true}"));
        assertThat(send(HttpMethod.GET, SUPER_ADMIN, DESK, "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(send(HttpMethod.GET, VISITOR, CATALOGUE, "")).hasStatus(HttpStatus.FORBIDDEN);
        final String desk = body(send(HttpMethod.GET, SECRETARY, DESK, ""));
        assertThat(desk).contains("Marcela", "Andrés", "Un antibiótico");
        final String gift = JsonPath.read(desk, "$.gifts[0].id");
        final String need = JsonPath.read(desk, "$.needs[0].id");
        done(send(HttpMethod.POST, SECRETARY, "/admin/gifts/" + gift + "/publication", VERSION.formatted(1)));
        assertThat(body(send(HttpMethod.GET, PAOLA, CATALOGUE, ""))).doesNotContain("Amoxicilina");
        done(send(HttpMethod.POST, SECRETARY, "/admin/needs/" + need + "/gift",
                "{\"giftId\":\"" + gift + "\",\"version\":1}"));
        done(send(HttpMethod.POST, SECRETARY, "/admin/gifts/" + gift + "/arrival", VERSION.formatted(3)));
        final String handover = "/admin/needs/" + need + "/handover";
        assertThat(send(HttpMethod.POST, SECRETARY, handover, "{\"prescriptionSeen\":true,\"version\":2}"))
                .hasStatus(HttpStatus.CONFLICT);

        final String check = "/me/medicines/" + gift + "/check";
        assertThat(send(HttpMethod.POST, NURSE, check, "{\"good\":true}")).hasStatus(HttpStatus.NOT_FOUND);
        done(send(HttpMethod.POST, PASTOR, "/admin/clearances", "{\"code\":\"" + code(NURSE)
                + "\",\"risk\":\"MEDICINES\",\"basis\":\"Enfermera de la iglesia\",\"until\":\""
                + today().plusDays(90) + "\"}"));
        assertThat(body(send(HttpMethod.GET, NURSE, "/me/medicines", ""))).contains("Amoxicilina")
                .doesNotContain("Marcela", "Andrés");
        done(send(HttpMethod.POST, NURSE, check, "{\"good\":true}"));
        assertThat(body(send(HttpMethod.GET, ANDRES, OWN, ""))).contains("\"ready\":true", "\"prescription\":true")
                .doesNotContain("Marcela");
        assertThat(send(HttpMethod.POST, SECRETARY, handover, "{\"prescriptionSeen\":false,\"version\":2}"))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        done(send(HttpMethod.POST, SECRETARY, handover, "{\"prescriptionSeen\":true,\"version\":2}"));
        assertThat(body(send(HttpMethod.GET, MARCELA, OWN, ""))).contains("HANDED").doesNotContain("Andrés");
        done(send(HttpMethod.POST, ANDRES, "/me/needs/" + need + "/confirmation", ""));
        assertThat(count("sharing.sharing_event WHERE kind = 'PRESCRIPTION_SEEN'")).isEqualTo(1);

        assertThat(review.review()).isZero();
        jdbc.sql("UPDATE sharing.gift SET changed_at = now() - interval '91 days'").update();
        jdbc.sql("UPDATE sharing.need SET changed_at = now() - interval '91 days'").update();
        assertThat(review.review()).isEqualTo(2);
    }

    @Test
    void theSameDaysAreNeverLentTwice() {
        done(send(HttpMethod.POST, MARCELA, "/me/things",
                "{\"title\":\"Taladro\",\"conditions\":\"Devolverlo limpio\"}"));
        final String thing = JsonPath.read(body(send(HttpMethod.GET, PASTOR, DESK, "")), "$.things[0].id");
        assertThat(body(send(HttpMethod.GET, ANDRES, CATALOGUE, ""))).doesNotContain("Taladro");
        done(send(HttpMethod.POST, PASTOR, "/admin/things/" + thing + "/publication", VERSION.formatted(1)));
        assertThat(body(send(HttpMethod.GET, ANDRES, CATALOGUE, ""))).contains("Taladro", "Marcela");
        for (final String who : List.of(ANDRES, PAOLA)) {
            done(send(HttpMethod.POST, who, "/me/things/" + thing + "/loans", "{\"firstDay\":\"" + today()
                    + "\",\"lastDay\":\"" + today().plusDays(1) + "\",\"phone\":\"3001234567\"}"));
        }
        final List<String> loans = JsonPath.read(body(send(HttpMethod.GET, MARCELA, OWN, "")), "$.lent[*].id");
        assertThat(loans).hasSize(2);
        final List<Integer> answers = IntStream.range(0, 6).parallel().mapToObj(each -> send(HttpMethod.POST, MARCELA,
                "/me/loans/" + loans.get(each % 2) + "/answer", "{\"accepted\":true}").getResponse().getStatus())
                .toList();
        assertThat(answers).containsOnlyOnce(204).containsOnly(204, 409);
        final String own = body(send(HttpMethod.GET, MARCELA, OWN, ""));
        assertThat(own).contains("+573001234567");
        assertThat(body(send(HttpMethod.GET, NURSE, CATALOGUE, ""))).contains(today().toString())
                .doesNotContain("Paola", "Andrés");

        final String loan = JsonPath.<List<String>>read(own, "$.lent[?(@.status == 'ACCEPTED')].id").getFirst();
        final String borrower = JsonPath.<List<String>>read(own, "$.lent[?(@.status == 'ACCEPTED')].other")
                .getFirst().startsWith("Paola") ? PAOLA : ANDRES;
        for (final String who : List.of(MARCELA, borrower)) {
            done(send(HttpMethod.POST, who, "/me/loans/" + loan + "/confirmation", "{\"back\":false}"));
        }
        done(send(HttpMethod.POST, borrower, "/me/loans/" + loan + "/problem", "{\"text\":\"Se dañó el motor\"}"));
        assertThat(body(send(HttpMethod.GET, SECRETARY, DESK, ""))).doesNotContain("Se dañó");
        final String cases = body(send(HttpMethod.GET, PASTOR, DESK, ""));

        // What is still lent stays until it ends.
        consent(borrower, false);
        assertThat(count("sharing.loan WHERE borrower_phone IS NULL AND forget")).isEqualTo(1);
        done(send(HttpMethod.POST, PASTOR, "/admin/loan-problems/" + JsonPath.read(cases, "$.problems[0].id")
                + "/review", "{\"outcome\":\"Lo arreglan entre los dos\",\"ended\":true}"));
        assertThat(count("sharing.loan WHERE id = '" + loan + "'")).isZero();
        consent(MARCELA, false);
        assertThat(count("sharing.thing")).isZero();
        assertThat(review.review()).isZero();
    }

    @Test
    void whatNobodyAttendedIsDeletedInTime() {
        done(send(HttpMethod.POST, MARCELA, "/me/gifts", "{\"title\":\"Coche de bebé\"}"));
        done(send(HttpMethod.POST, MARCELA, "/me/things", "{\"title\":\"Carpa\",\"conditions\":\"Cuidarla\"}"));
        done(send(HttpMethod.POST, ANDRES, "/me/needs", "{\"what\":\"Pañales\"}"));
        for (final String table : List.of("gift", "need", "thing")) {
            jdbc.sql("UPDATE sharing." + table + " SET changed_at = now() - interval '179 days'").update();
        }
        assertThat(review.review()).isZero();
        for (final String table : List.of("gift", "need", "thing")) {
            jdbc.sql("UPDATE sharing." + table + " SET changed_at = now() - interval '181 days'").update();
        }
        assertThat(review.review()).isEqualTo(3);
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("America/Bogota"));
    }

    private String code(String who) {
        return JsonPath.read(body(send(HttpMethod.GET, who, "/me", "")), "$.code");
    }

    private void consent(String who, boolean granted) {
        assertThat(send(HttpMethod.PUT, who, "/me/privacy/PERSONAL_DATA",
                "{\"granted\":" + granted + ",\"policyVersion\":" + currentPolicy() + "}")).hasStatusOk();
    }

    private int count(String from) {
        return jdbc.sql("SELECT count(*) FROM " + from).query(Integer.class).single();
    }

    private static void done(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
    }

    private MvcTestResult send(HttpMethod method, String who, String path, String json) {
        return mvc.perform(MockMvcRequestBuilders.request(method, "/api/v1" + path).with(bearer(who))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
