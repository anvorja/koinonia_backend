package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;

import com.koinonia.access.usecase.CloseAccountUseCase;
import com.koinonia.access.usecase.SuspendAccountUseCase;
import com.koinonia.security.SecondFactor;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class AccountProtectionIntegrationTest extends IntegrationTest {
    private static final String ACCOUNTS = "/api/v1/admin/accounts";
    private static final String SECRETARY = "0193f000-0000-7000-9000-000000000011";
    private static final String CARE = "0193f000-0000-7000-9000-000000000009";
    private static final String CARE_ACCOUNT = "0193f000-0000-7000-a000-000000000009";
    private static final String CHURCH_ADMIN = "0193f000-0000-7000-9000-000000000014";
    private static final String SUPER_ADMIN = "0193f000-0000-7000-9000-000000000013";

    @Autowired
    private SuspendAccountUseCase suspendAccount;
    @Autowired
    private CloseAccountUseCase closeAccount;

    @Test
    void aPasswordAloneDoesNotOpenAPrivilegedRole() {
        assertThat(mvc.get().uri("/api/v1/me").with(bearer(PASSWORD_ONLY + SUPER_ADMIN))).hasStatusOk().bodyJson()
                .isLenientlyEqualTo("""
                        {"secondFactorNeeded":true,"roles":["SUPER_ADMIN"],"grantableRoles":[],
                         "verifiesPeople":false,"suspendsPeople":false,"communityAccess":false}""");
        for (final String path : new String[] {ACCOUNTS, "/api/v1/admin/invitations"}) {
            assertThat(mvc.get().uri(path).with(bearer(PASSWORD_ONLY + SUPER_ADMIN)))
                    .hasStatus(HttpStatus.FORBIDDEN).bodyJson().extractingPath("$.code")
                    .isEqualTo("SECOND_FACTOR_REQUIRED");
            assertThat(mvc.get().uri(path).with(bearer(SUPER_ADMIN))).hasStatusOk();
        }
    }

    @Test
    void theWebSessionFollowsTheSameRule() {
        assertThat(mvc.get().uri(ACCOUNTS).with(oidcLogin().idToken(token -> token.subject(SUPER_ADMIN))))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri(ACCOUNTS).with(oidcLogin().idToken(token -> token.subject(SUPER_ADMIN))
                .authorities(new SimpleGrantedAuthority(SecondFactor.AUTHORITY)))).hasStatusOk();
    }

    @Test
    void theWebAsksForTheSecondFactorOnlyWhenNeeded() {
        assertThat(signInAddress("")).doesNotContain("acr_values");
        assertThat(signInAddress("?mfa")).contains("acr_values=2").contains("state=").contains("nonce=");
    }

    @Test
    void aPersonClosesTheirOwnAccountAndRecoversIt() {
        assertThat(closeOwn(CARE, "no")).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(closeOwn(SUPER_ADMIN, "BORRAR")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.post().uri("/api/v1/me/closure").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(closeOwn(CARE, "BORRAR")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/api/v1/me").with(bearer(CARE))).hasStatus(HttpStatus.FORBIDDEN).bodyJson()
                .extractingPath("$.code").isEqualTo("ACCOUNT_CLOSED_BY_OWNER");
        assertThat(mvc.delete().uri("/api/v1/me/closure").with(bearer(CARE))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/api/v1/me").with(bearer(CARE))).hasStatusOk();
        assertThat(mvc.delete().uri("/api/v1/me/closure").with(bearer(CARE))).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void theAppEndsEverySessionAlsoOfATechnicalAccount() {
        for (final String who : new String[] {CARE, SUPER_ADMIN}) {
            assertThat(mvc.post().uri("/api/v1/me/sessions/closure").with(bearer(who)))
                    .hasStatus(HttpStatus.NO_CONTENT);
        }
        assertThat(mvc.post().uri("/api/v1/me/sessions/closure")).hasStatus(HttpStatus.FORBIDDEN);
    }

    private MvcTestResult closeOwn(String subject, String word) {
        return mvc.post().uri("/api/v1/me/closure").with(bearer(subject)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"word\":\"" + word + "\"}").exchange();
    }

    @Test
    void aSuspendedAccountStopsAtOnceAndTheReasonStaysPrivate() {
        assertThat(suspend(SECRETARY, "{\"reason\":\"x\"}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(suspend(SUPER_ADMIN, "{\"reason\":\" \"}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(suspend(SUPER_ADMIN, "{\"reason\":\"Teléfono perdido\"}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/api/v1/me").with(bearer(CARE))).hasStatus(HttpStatus.FORBIDDEN).bodyJson()
                .extractingPath("$.code").isEqualTo("ACCOUNT_NOT_ACTIVE");
        assertThat(mvc.get().uri("/api/v1/events").with(bearer(CARE))).bodyText()
                .doesNotContain("Noche de oración");
        assertThat(find(SUPER_ADMIN)).bodyText().contains("Teléfono perdido");
        assertThat(find(SECRETARY)).bodyText().contains("\"suspended\":true").doesNotContain("Teléfono perdido");
        assertThat(suspend(SUPER_ADMIN, "{\"reason\":\"Otra vez\"}")).hasStatus(HttpStatus.CONFLICT);
        assertThat(mvc.delete().uri(ACCOUNTS + "/" + CARE_ACCOUNT + "/suspension").with(bearer(SUPER_ADMIN)))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/api/v1/me").with(bearer(CARE))).hasStatusOk();
        assertThat(find(SUPER_ADMIN)).bodyText().doesNotContain("Teléfono perdido");
    }

    @Test
    void aSuspensionEndsByItselfOnItsDay() {
        final String day = LocalDate.now(ZoneId.of("America/Bogota")).plusDays(6).toString();
        assertThat(suspend(CHURCH_ADMIN, "{\"reason\":\"Pausa\",\"lastDay\":\"2020-01-01\"}"))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(suspend(CHURCH_ADMIN, "{\"reason\":\"Pausa\",\"lastDay\":\"" + day + "\"}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(find(CHURCH_ADMIN)).bodyText().contains("Pausa", "\"lastDay\":\"" + day + "\"");
        assertThat(mvc.get().uri("/api/v1/me").with(bearer(CARE))).hasStatus(HttpStatus.FORBIDDEN).bodyText()
                .contains("suspendida hasta el").doesNotContain("Pausa");
        assertThat(suspendAccount.endLapsed()).isZero();
        jdbc.sql("UPDATE access.status_change SET changed_at = now() - interval '9 days', until = now() "
                + "WHERE account_id = :id AND until IS NOT NULL").param("id", UUID.fromString(CARE_ACCOUNT)).update();
        assertThat(suspendAccount.endLapsed()).isEqualTo(1);
        assertThat(suspendAccount.endLapsed()).isZero();
        assertThat(mvc.get().uri("/api/v1/me").with(bearer(CARE))).hasStatusOk();
    }

    @Test
    void aClosedAccountIsErasedWithEverythingItKept() {
        final UUID gone = UUID.randomUUID();
        final String subject = gone.toString();
        final String code = subject.substring(28);
        jdbc.sql("INSERT INTO access.account (id, identity_subject, display_name, status, verification) "
                + "VALUES (:id, :subject, 'Persona Inventada', 'ACTIVE', 'VERIFIED')")
                .param("id", gone).param("subject", subject).update();
        jdbc.sql("INSERT INTO notices.device (token, account_id, registered_at) VALUES (:subject, :id, now())")
                .param("id", gone).param("subject", subject).update();
        assertThat(close(CHURCH_ADMIN, gone, "00000000")).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(close(CHURCH_ADMIN, gone, code)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/api/v1/me").with(bearer(subject))).hasStatus(HttpStatus.FORBIDDEN).bodyText()
                .contains("cerró tu cuenta").doesNotContain("Lo pidió");
        assertThat(mvc.get().uri(ACCOUNTS + "?query=inventada").with(bearer(CHURCH_ADMIN))).bodyText()
                .contains("\"closed\":true", "Lo pidió");
        assertThat(mvc.delete().uri(ACCOUNTS + "/" + gone + "/closure").with(bearer(CHURCH_ADMIN)))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/api/v1/me").with(bearer(subject))).hasStatusOk();

        assertThat(close(SUPER_ADMIN, gone, code)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(closeAccount.eraseDue()).isZero();
        jdbc.sql("UPDATE access.status_change SET changed_at = now() - interval '1 minute', until = now() "
                + "WHERE account_id = :id AND current = 'CLOSED'").param("id", gone).update();
        assertThat(closeAccount.eraseDue()).isEqualTo(1);
        assertThat(closeAccount.eraseDue()).isZero();
        verify(credentials).delete(subject);
        assertThat(jdbc.sql("SELECT identity_subject || coalesce(display_name, '') FROM access.account WHERE id = :id")
                .param("id", gone).query(String.class).single()).isEqualTo("erased:" + gone);
        assertThat(jdbc.sql("SELECT count(*) FROM notices.device WHERE account_id = :id").param("id", gone)
                .query(Integer.class).single()).isZero();
        assertThat(mvc.get().uri(ACCOUNTS + "?query=" + code).with(bearer(CHURCH_ADMIN))).hasStatusOk()
                .bodyText().isEqualTo("[]");
        assertThat(mvc.delete().uri(ACCOUNTS + "/" + gone + "/closure").with(bearer(CHURCH_ADMIN)))
                .hasStatus(HttpStatus.NOT_FOUND);
        // Other tests count the accounts of the sample.
        jdbc.sql("DELETE FROM access.status_change WHERE account_id = :id").param("id", gone).update();
        jdbc.sql("DELETE FROM access.account WHERE id = :id").param("id", gone).update();
    }

    private MvcTestResult close(String who, UUID account, String code) {
        return mvc.put().uri(ACCOUNTS + "/" + account + "/closure").with(bearer(who))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Lo pidió\",\"code\":\"" + code + "\"}").exchange();
    }

    private String signInAddress(String query) {
        final MvcTestResult result = mvc.get().uri("/oauth2/authorization/koinonia" + query).exchange();
        return URLDecoder.decode(result.getResponse().getRedirectedUrl(), StandardCharsets.UTF_8);
    }

    private MvcTestResult find(String who) {
        return mvc.get().uri(ACCOUNTS + "?query=00000009").with(bearer(who)).exchange();
    }

    private MvcTestResult suspend(String who, String json) {
        return mvc.put().uri(ACCOUNTS + "/" + CARE_ACCOUNT + "/suspension").with(bearer(who))
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }
}
