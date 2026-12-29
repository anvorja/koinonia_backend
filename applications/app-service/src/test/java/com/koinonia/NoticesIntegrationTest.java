package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.notices.model.Notice;
import com.koinonia.notices.model.gateways.DeviceRepository;
import com.koinonia.notices.model.gateways.NoticeRepository;
import com.koinonia.notices.model.gateways.PushQueue;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Who is told about an urgent report, and that nobody else learns that it exists. */
class NoticesIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String MEMBER = ID.formatted("9000", "01");
    private static final String CARER = ID.formatted("9000", "09");
    private static final String CARER_ACCOUNT = ID.formatted("a000", "09");
    private static final String PASTOR = ID.formatted("9000", "10");
    private static final String PASTOR_ACCOUNT = ID.formatted("a000", "10");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String ADMIN = ID.formatted("9000", "13");
    private static final String NOTICES = "/api/v1/me/notices";
    private static final String OFF = "{\"on\":false}";

    @Autowired
    private DeviceRepository devices;
    @Autowired
    private NoticeRepository notices;
    @Autowired
    private PushQueue queue;
    @Autowired
    private Notices sender;

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE safety.report, safety.report_event, safety.report_access, "
                + "safety.hidden_profile, notices.notice, notices.device, notices.silenced_topic").update();
        jdbc.sql("DELETE FROM access.attempt").update();
    }

    @Test
    void theTeamIsToldWithoutDetails() throws Exception {
        report(MEMBER, "FRAUD", null, "NOBODY");
        assertThat(unread(CARER)).isZero();
        report(MEMBER, "VIOLENCE", null, "NOBODY");
        assertThat(get(CARER)).hasStatusOk().bodyText().contains("URGENT_REPORT", "Denuncia urgente")
                .doesNotContain("Algo", "VIOLENCE", "Marcela");
        assertThat(unread(PASTOR)).isEqualTo(1);
        assertThat(unread(ADMIN)).isEqualTo(1);
        assertThat(unread(SECRETARY)).isZero();
        assertThat(unread(MEMBER)).isZero();
    }

    @Test
    void whoMayNotReadItIsNotTold() throws Exception {
        report(MEMBER, "VIOLENCE", null, "PASTORS");
        assertThat(unread(PASTOR)).isZero();
        assertThat(unread(CARER)).isEqualTo(1);
        report(MEMBER, "VIOLENCE", CARER_ACCOUNT, "NOBODY");
        assertThat(unread(CARER)).isEqualTo(1);
        report(PASTOR, "MINOR_AT_RISK", null, "NOBODY");
        assertThat(unread(PASTOR)).isEqualTo(1);
    }

    @Test
    void openingTheListReadsOnlyWhatWasThere() throws Exception {
        report(MEMBER, "VIOLENCE", null, "NOBODY");
        final String seen = JsonPath.read(get(CARER).getResponse().getContentAsString(), "$.notices[0].createdAt");
        report(MEMBER, "VIOLENCE", null, "NOBODY");
        assertThat(read(CARER, "{\"until\":\"" + seen + "\"}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(unread(CARER)).isEqualTo(1);
        assertThat(get(CARER)).bodyJson().extractingPath("$.notices[*].read").asArray().containsExactly(false, true);
        assertThat(unread(PASTOR)).isEqualTo(2);
        assertThat(read(CARER, "{}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mvc.get().uri(NOTICES)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void aPhoneIsOfTheLastWhoSignedInOnIt() {
        assertThat(device(CARER, "", "phone")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(device(PASTOR, "", "phone")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(devices.findTokens(UUID.fromString(CARER_ACCOUNT))).isEmpty();
        // Nobody silences the phone of another person.
        assertThat(device(CARER, "/removal", "phone")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(devices.findTokens(UUID.fromString(PASTOR_ACCOUNT))).containsExactly("phone");
        assertThat(device(PASTOR, "/removal", "phone")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(devices.findTokens(UUID.fromString(PASTOR_ACCOUNT))).isEmpty();
        for (int phone = 0; phone < 12; phone++) {
            assertThat(device(PASTOR, "", "phone" + phone)).hasStatus(HttpStatus.NO_CONTENT);
        }
        assertThat(devices.findTokens(UUID.fromString(PASTOR_ACCOUNT))).hasSize(10).contains("phone11")
                .doesNotContain("phone0");
        assertThat(device(PASTOR, "", " ")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void eachNoticeIsTakenOnceAndComesBackLaterUnlessItIsFinished() {
        final UUID account = UUID.fromString(CARER_ACCOUNT);
        final Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        final Instant since = now.minus(1, ChronoUnit.HOURS);
        final Notice family = Notice.send(account, NoticeKind.FAMILY_ASKED, now.minusSeconds(60));
        final Notice urgent = Notice.send(account, NoticeKind.URGENT_REPORT, now.minusSeconds(30));
        notices.add(List.of(family, urgent, Notice.send(account, NoticeKind.URGENT_REPORT, since.minusSeconds(1))),
                Set.of());

        assertThat(queue.take(now, since, 2)).map(Notice::id).contains(urgent.id());
        assertThat(queue.take(now, since, 2)).map(Notice::id).contains(family.id());
        assertThat(queue.take(now, since, 2)).isEmpty();
        queue.finish(urgent.id());
        final Instant later = now.plusSeconds(31);
        assertThat(queue.take(later, since, 2)).map(Notice::id).contains(family.id());
        assertThat(queue.take(later.plusSeconds(600), since, 2)).isEmpty();

        final Notice read = Notice.send(account, NoticeKind.VISIT_ASSIGNED, now);
        notices.add(List.of(read), Set.of());
        notices.markRead(account, now, now);
        assertThat(queue.take(later, since, 2)).isEmpty();
    }

    @Test
    void eachPersonChoosesWhatReachesTheirPhone() {
        final String choices = "/api/v1/me/notice-choices";
        assertThat(mvc.get().uri(choices)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(choose(CARER, "FAMILY", "{}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(choose(CARER, "URGENT_REPORT", OFF)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(choose(CARER, "FAMILY", OFF)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(choose(CARER, "FAMILY", OFF)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri(choices).with(bearer(CARER))).hasStatusOk().bodyJson()
                .extractingPath("$[?(@.on == false)].topic").asArray().containsExactly("FAMILY");
        assertThat(mvc.get().uri(choices).with(bearer(PASTOR))).bodyJson()
                .extractingPath("$[?(@.on == false)].topic").asArray().isEmpty();

        final UUID carer = UUID.fromString(CARER_ACCOUNT);
        final UUID pastor = UUID.fromString(PASTOR_ACCOUNT);
        sender.send(NoticeKind.FAMILY_ASKED, List.of(carer, pastor));
        assertThat(notices.countUnread(carer)).isEqualTo(1);
        final Instant now = Instant.now().plusSeconds(1);
        final Instant since = now.minus(1, ChronoUnit.HOURS);
        assertThat(queue.take(now, since, 2)).map(Notice::accountId).contains(pastor);
        assertThat(queue.take(now, since, 2)).isEmpty();
        assertThat(choose(CARER, "FAMILY", "{\"on\":true}")).hasStatus(HttpStatus.NO_CONTENT);
        sender.send(NoticeKind.FAMILY_ASKED, List.of(carer));
        assertThat(queue.take(now.plusSeconds(5), since, 2)).map(Notice::accountId).contains(carer);
    }

    private MvcTestResult choose(String subject, String topic, String body) {
        return mvc.put().uri("/api/v1/me/notice-choices/" + topic).with(bearer(subject))
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private MvcTestResult device(String subject, String path, String token) {
        return mvc.method(path.isEmpty() ? HttpMethod.PUT : HttpMethod.POST).uri("/api/v1/me/device" + path)
                .with(bearer(subject)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\"}").exchange();
    }

    private MvcTestResult get(String subject) {
        return mvc.get().uri(NOTICES).with(bearer(subject)).exchange();
    }

    private MvcTestResult read(String subject, String body) {
        return mvc.put().uri(NOTICES + "/read").with(bearer(subject)).contentType(MediaType.APPLICATION_JSON)
                .content(body).exchange();
    }

    private int unread(String subject) throws Exception {
        return JsonPath.read(get(subject).getResponse().getContentAsString(), "$.unread");
    }

    private void report(String subject, String category, String accountId, String avoid) {
        final String account = accountId == null ? "null" : "\"" + accountId + "\"";
        assertThat(mvc.post().uri("/api/v1/safety/reports").with(bearer(subject))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"category\":\"" + category + "\",\"description\":\"Algo que preocupa mucho\",\"accountId\":"
                        + account + ",\"avoid\":\"" + avoid + "\"}")).hasStatus2xxSuccessful();
    }
}
