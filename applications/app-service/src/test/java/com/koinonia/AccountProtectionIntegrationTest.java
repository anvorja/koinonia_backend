package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;

import com.koinonia.security.SecondFactor;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class AccountProtectionIntegrationTest extends IntegrationTest {
    private static final String ACCOUNTS = "/api/v1/admin/accounts";
    private static final String SECRETARY = "0193f000-0000-7000-9000-000000000011";
    private static final String CARE = "0193f000-0000-7000-9000-000000000009";
    private static final String CARE_ACCOUNT = "0193f000-0000-7000-a000-000000000009";
    private static final String SUPER_ADMIN = "0193f000-0000-7000-9000-000000000013";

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
