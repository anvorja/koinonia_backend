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

/** The inventory never goes below zero, and each one sees only what is theirs to see. */
class StoreIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String MARCELA = ID.formatted("9000", "01");
    private static final String ANDRES = ID.formatted("9000", "04");
    private static final String KEEPER = ID.formatted("9000", "05");
    private static final String NURSE = ID.formatted("9000", "09");
    private static final String PASTOR = ID.formatted("9000", "10");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String SUPER_ADMIN = ID.formatted("9000", "13");
    private static final String STORE = "/store";
    private static final String LOTS = "/store/lots";
    private static final String INTERNAL = "/store/deliveries/internal";

    @Autowired
    private ReviewSharingUseCase review;

    @BeforeEach
    void ready() {
        clean();
        for (final String who : List.of(MARCELA, ANDRES, KEEPER, NURSE)) {
            consent(who, true);
            assertThat(send(HttpMethod.PUT, who, "/me/data", "{\"birthDate\":\"1990-05-14\"}")).hasStatusOk();
        }
        clear(KEEPER, "STORE");
        clear(NURSE, "MEDICINES");
    }

    @AfterEach
    void clean() {
        jdbc.sql("TRUNCATE sharing.kit, sharing.kit_part, "
                + "sharing.wanted, sharing.lot, sharing.movement, sharing.supply_offer, sharing.delivery, "
                + "sharing.delivery_line, sharing.need, sharing.sharing_event, volunteers.clearance, "
                + "volunteers.volunteer_event, notices.notice, privacy.consent_event, people.personal_data, "
                + "access.attempt").update();
    }

    @Test
    void anyoneReadsWhatIsNeededButNeverHowMuchThereIs() {
        done(send(HttpMethod.PUT, SECRETARY, "/admin/wanted",
                "{\"category\":\"CLOTHES\",\"level\":\"ENOUGH\",\"note\":\"Ya hay mucha ropa\"}"));
        done(send(HttpMethod.PUT, PASTOR, "/admin/wanted", "{\"category\":\"CLOTHES\",\"level\":\"NEEDED\"}"));
        shelve(KEEPER, "CLOTHES", "Camiseta", 731, null);
        final MvcTestResult open = mvc.perform(MockMvcRequestBuilders.get("/api/v1/supplies/wanted"));
        assertThat(open).hasStatusOk();
        assertThat(body(open)).contains("CLOTHES", "NEEDED").doesNotContain("731", "Camiseta", "ENOUGH");
        for (final String who : List.of(MARCELA, SUPER_ADMIN)) {
            assertThat(send(HttpMethod.GET, who, STORE, "")).hasStatus(HttpStatus.FORBIDDEN);
        }
        assertThat(body(send(HttpMethod.GET, MARCELA, "/me/store", ""))).contains("\"works\":false");
        assertThat(send(HttpMethod.GET, SUPER_ADMIN, "/me/store", "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(send(HttpMethod.PUT, KEEPER, "/admin/wanted", "{\"category\":\"FOOD\",\"level\":\"NEEDED\"}"))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void whatSomeoneBringsIsCountedAndLeavesWithASignedRecord() {
        done(send(HttpMethod.POST, MARCELA, "/me/supplies", "{\"category\":\"FOOD\",\"name\":\"Atún\","
                + "\"measure\":\"CAN\",\"quantity\":12}"));
        assertThat(body(send(HttpMethod.GET, KEEPER, "/me/store", ""))).contains("\"waiting\":1");
        final String desk = body(send(HttpMethod.GET, KEEPER, STORE, ""));
        assertThat(desk).contains("Marcela", "Atún");
        done(send(HttpMethod.POST, KEEPER, "/store/offers/" + JsonPath.read(desk, "$.offers[0].id") + "/arrival",
                lot("FOOD", "Atún", 10, today().plusDays(20))));
        assertThat(body(send(HttpMethod.GET, MARCELA, "/me/supplies", ""))).contains("RECEIVED");
        shelve(SECRETARY, "FOOD", "ATÚN", 5, today().plusDays(20));
        final String lots = body(send(HttpMethod.GET, KEEPER, STORE, ""));
        final String id = JsonPath.read(lots, "$.lots[0].id");
        assertThat((int) JsonPath.read(lots, "$.lots[0].quantity")).isEqualTo(15);
        final MvcTestResult signed = send(HttpMethod.POST, KEEPER, "/store/deliveries/institution",
                "{\"institution\":\"Alcaldía de Cali\",\"recipient\":\"Rosa Mena\",\"role\":\"Gestora\",\"lines\":"
                        + lines(id, 4) + "}");
        assertThat(signed).hasStatusOk();
        final String record = body(send(HttpMethod.GET, SECRETARY, "/store/deliveries/"
                + JsonPath.read(body(signed), "$.id"), ""));
        assertThat(record).contains("Rosa Mena", "Gestora", "Paola", "Atún").doesNotContain("Marcela");
        assertThat((int) JsonPath.read(record, "$.number")).isPositive();
        assertThat(body(send(HttpMethod.GET, KEEPER, "/store/deliveries", ""))).contains("Alcaldía de Cali");
        assertThat(send(HttpMethod.GET, NURSE, "/store/deliveries/" + JsonPath.read(body(signed), "$.id"), ""))
                .hasStatus(HttpStatus.NOT_FOUND);

        done(send(HttpMethod.POST, KEEPER, LOTS + "/" + id + "/count",
                "{\"quantity\":10,\"reason\":\"Conté otra vez\",\"version\":3}"));
        done(send(HttpMethod.POST, KEEPER, LOTS + "/" + id + "/discard",
                "{\"quantity\":1,\"reason\":\"Lata golpeada\",\"version\":4}"));
        final List<Integer> changes = JsonPath.read(body(send(HttpMethod.GET, KEEPER, LOTS + "/" + id
                + "/movements", "")), "$[*].change");
        assertThat(changes).containsExactly(-1, -1, -4, 5, 10);

        assertThat(review.review()).isEqualTo(1);
        assertThat(review.review()).isZero();
        assertThat(count("notices.notice WHERE kind = 'STORE_WAITING'")).isPositive();
        consent(MARCELA, false);
        assertThat(count("sharing.supply_offer")).isZero();
        assertThat(count("sharing.lot")).isEqualTo(1);
        jdbc.sql("UPDATE sharing.delivery SET created_at = now() - interval '6 years'").update();
        assertThat(review.review()).isEqualTo(1);
    }

    @Test
    void theSameThingNeverLeavesTwice() {
        shelve(KEEPER, "HYGIENE", "Jabón", 5, null);
        final String id = JsonPath.read(body(send(HttpMethod.GET, KEEPER, STORE, "")), "$.lots[0].id");
        final List<Integer> answers = IntStream.range(0, 8).parallel().mapToObj(each -> send(HttpMethod.POST,
                KEEPER, INTERNAL, "{\"purpose\":\"Jornada\",\"lines\":" + lines(id, 2) + "}").getResponse()
                .getStatus()).toList();
        assertThat(answers.stream().filter(each -> each == 200)).hasSize(2);
        assertThat(answers).containsOnly(200, 409);
        assertThat(count("sharing.lot WHERE quantity = 1")).isEqualTo(1);
    }

    @Test
    void aMedicineOfTheInventoryIsHandedOverByTheHealthTeam() {
        done(send(HttpMethod.POST, SECRETARY, LOTS, "{\"category\":\"MEDICINES\",\"name\":\"Amoxicilina 500\","
                + "\"measure\":\"BOX\",\"quantity\":3,\"expiresOn\":\"" + today().plusDays(90)
                + "\",\"prescription\":true,\"fit\":true}"));
        assertThat(body(send(HttpMethod.GET, KEEPER, STORE, ""))).doesNotContain("Amoxicilina");
        final String id = JsonPath.read(body(send(HttpMethod.GET, NURSE, STORE, "")), "$.lots[0].id");
        done(send(HttpMethod.POST, ANDRES, "/me/needs", "{\"what\":\"Me duele la garganta\",\"medicine\":true}"));
        final String need = JsonPath.read(body(send(HttpMethod.GET, SECRETARY, "/admin/sharing", "")),
                "$.needs[0].id");
        final String prepare = "/admin/needs/" + need + "/supplies";
        final String lines = "{\"version\":1,\"lines\":" + lines(id, 1) + "}";
        assertThat(send(HttpMethod.POST, SECRETARY, prepare, lines)).hasStatus(HttpStatus.CONFLICT);
        assertThat(send(HttpMethod.POST, SECRETARY, LOTS + "/" + id + "/check", "{\"good\":true}"))
                .hasStatus(HttpStatus.NOT_FOUND);
        done(send(HttpMethod.POST, NURSE, LOTS + "/" + id + "/check", "{\"good\":true}"));
        done(send(HttpMethod.POST, SECRETARY, prepare, lines));
        assertThat(body(send(HttpMethod.GET, ANDRES, "/me/sharing", ""))).contains("Amoxicilina 500, 1 caja",
                "\"ready\":true", "\"prescription\":true");
        assertThat(body(send(HttpMethod.GET, SECRETARY, "/admin/sharing", ""))).contains("\"prepared\":true");
        assertThat(body(send(HttpMethod.GET, KEEPER, "/store/handovers", ""))).isEqualTo("[]");
        assertThat(body(send(HttpMethod.GET, NURSE, "/store/handovers", ""))).contains("Andrés", "Amoxicilina")
                .doesNotContain("garganta");
        final String hand = "/store/handovers/" + need;
        assertThat(send(HttpMethod.POST, SECRETARY, hand, "{\"prescriptionSeen\":true,\"version\":2}"))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(send(HttpMethod.POST, NURSE, hand, "{\"prescriptionSeen\":false,\"version\":2}"))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        done(send(HttpMethod.POST, NURSE, hand, "{\"prescriptionSeen\":true,\"version\":2}"));
        done(send(HttpMethod.POST, ANDRES, "/me/needs/" + need + "/confirmation", ""));
        assertThat(count("sharing.lot WHERE quantity = 2")).isEqualTo(1);
        assertThat(count("sharing.delivery WHERE done AND kind = 'PERSON' AND number IS NULL")).isEqualTo(1);
    }

    @Test
    void whatNobodyReceivesGoesBackToTheShelf() {
        shelve(KEEPER, "BEDDING", "Cobija", 5, null);
        final String id = JsonPath.read(body(send(HttpMethod.GET, KEEPER, STORE, "")), "$.lots[0].id");
        done(send(HttpMethod.POST, ANDRES, "/me/needs", "{\"what\":\"Una cobija\"}"));
        final String need = JsonPath.read(body(send(HttpMethod.GET, PASTOR, "/admin/sharing", "")), "$.needs[0].id");
        done(send(HttpMethod.POST, PASTOR, "/admin/needs/" + need + "/supplies",
                "{\"version\":1,\"lines\":" + lines(id, 2) + "}"));
        assertThat(count("sharing.lot WHERE quantity = 3")).isEqualTo(1);
        jdbc.sql("UPDATE sharing.need SET changed_at = now() - interval '181 days'").update();
        assertThat(review.review()).isEqualTo(1);
        assertThat(count("sharing.lot WHERE quantity = 5")).isEqualTo(1);
        assertThat(count("sharing.need") + count("sharing.delivery")).isZero();
        done(send(HttpMethod.POST, ANDRES, "/me/needs", "{\"what\":\"Una cobija\"}"));
        final String again = JsonPath.read(body(send(HttpMethod.GET, PASTOR, "/admin/sharing", "")),
                "$.needs[0].id");
        done(send(HttpMethod.POST, PASTOR, "/admin/needs/" + again + "/supplies",
                "{\"version\":1,\"lines\":" + lines(id, 2) + "}"));
        consent(ANDRES, false);
        assertThat(count("sharing.lot WHERE quantity = 5")).isEqualTo(1);
    }

    @Test
    void itSaysForHowManyFamiliesThereIsEnough() {
        final String kit = "{\"name\":\"Mercado básico\",\"families\":4,\"version\":%d,"
                + "\"lines\":[{\"category\":\"FOOD\","
                + "\"name\":\"Atún\",\"measure\":\"CAN\",\"quantity\":3},{\"category\":\"HYGIENE\",\"name\":\"Jabón\","
                + "\"measure\":\"CAN\",\"quantity\":1}]}";
        assertThat(send(HttpMethod.POST, KEEPER, "/admin/kits", kit.formatted(0))).hasStatus(HttpStatus.FORBIDDEN);
        done(send(HttpMethod.POST, SECRETARY, "/admin/kits", kit.formatted(0)));
        shelve(KEEPER, "FOOD", "atun", 4, today().plusDays(200));
        shelve(KEEPER, "FOOD", "Atún", 3, today().plusDays(9));
        shelve(KEEPER, "HYGIENE", "Jabón", 9, null);
        final String read = body(send(HttpMethod.GET, KEEPER, "/store/kits", ""));
        final String path = "/admin/kits/" + JsonPath.read(read, "$[0].id");
        assertThat((int) JsonPath.read(read, "$[0].complete")).isEqualTo(2);
        assertThat((int) JsonPath.read(read, "$[0].lines[0].missing")).isEqualTo(5);
        assertThat(body(send(HttpMethod.GET, NURSE, "/store/kits", ""))).isEqualTo("[]");
        assertThat(send(HttpMethod.GET, MARCELA, "/store/kits", "")).hasStatus(HttpStatus.FORBIDDEN);
        final String pick = path.replace("/admin", STORE) + "/pick?families=";
        final String taken = body(send(HttpMethod.GET, KEEPER, pick + 2, ""));
        final List<Integer> amounts = JsonPath.read(taken, "$[*].quantity");
        assertThat(amounts).containsExactly(3, 3, 2);
        assertThat(send(HttpMethod.GET, KEEPER, pick + 3, "")).hasStatus(HttpStatus.CONFLICT);
        assertThat(send(HttpMethod.POST, KEEPER, INTERNAL, "{\"purpose\":\"Jornada\",\"lines\":" + taken + "}"))
                .hasStatusOk();
        done(send(HttpMethod.POST, PASTOR, path + "/request", ""));
        final String wanted = body(mvc.perform(MockMvcRequestBuilders.get("/api/v1/supplies/wanted")));
        assertThat(wanted).contains("Sobre todo: Atún").doesNotContain("Jabón", "Mercado");
        done(send(HttpMethod.PUT, PASTOR, path, kit.formatted(1).replace("básico", "grande")));
        assertThat(send(HttpMethod.PUT, PASTOR, path, kit.formatted(1))).hasStatus(HttpStatus.CONFLICT);
        assertThat(body(send(HttpMethod.GET, SECRETARY, "/store/kits", ""))).contains("Mercado grande");
        done(send(HttpMethod.DELETE, SECRETARY, path, ""));
        assertThat(count("sharing.kit_part")).isZero();
    }

    private void shelve(String who, String category, String name, int quantity, LocalDate expiresOn) {
        done(send(HttpMethod.POST, who, LOTS, lot(category, name, quantity, expiresOn)));
    }

    private static String lot(String category, String name, int quantity, LocalDate expiresOn) {
        return "{\"category\":\"" + category + "\",\"name\":\"" + name + "\",\"measure\":\"CAN\",\"quantity\":"
                + quantity + (expiresOn == null ? "" : ",\"expiresOn\":\"" + expiresOn + "\"") + "}";
    }

    private static String lines(String lot, int quantity) {
        return "[{\"lotId\":\"" + lot + "\",\"quantity\":" + quantity + "}]";
    }

    private void clear(String who, String risk) {
        done(send(HttpMethod.POST, PASTOR, "/admin/clearances", "{\"code\":\""
                + JsonPath.read(body(send(HttpMethod.GET, who, "/me", "")), "$.code") + "\",\"risk\":\"" + risk
                + "\",\"basis\":\"Persona de confianza\",\"until\":\"" + today().plusDays(90) + "\"}"));
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("America/Bogota"));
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
