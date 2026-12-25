package com.koinonia.access.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.manyTimes;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withCreatedEntity;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.koinonia.access.model.AccessException;
import java.net.URI;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class KeycloakCredentialsTest {
    private static final String USERS = "https://id.test/admin/realms/koinonia/users";
    private static final String UNUSED = "{\"id\":\"s1\",\"requiredActions\":[\"UPDATE_PASSWORD\"]}";
    private static final String USED = "{\"id\":\"s1\",\"requiredActions\":[]}";

    private MockRestServiceServer server;
    private KeycloakCredentials credentials;

    @BeforeEach
    void provider() {
        final RestClient.Builder http = RestClient.builder();
        server = MockRestServiceServer.bindTo(http).ignoreExpectOrder(true).build();
        credentials = new KeycloakCredentials(http, new AccountsClientProperties(
                "https://id.test/admin/realms/koinonia", "accounts", "test-only"), "https://id.test/realms/koinonia");
        server.expect(manyTimes(), requestTo("https://id.test/realms/koinonia/protocol/openid-connect/token"))
                .andRespond(withSuccess("{\"access_token\":\"t\"}", MediaType.APPLICATION_JSON));
    }

    @Test
    void thePasswordIsTemporary() {
        server.expect(requestTo(USERS)).andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer t"))
                .andExpect(content().json("""
                        {"username":"ana@ejemplo.test","email":"ana@ejemplo.test","enabled":true,"firstName":"Ana",
                         "lastName":"Prueba Uno","credentials":[{"value":"secret","temporary":true}]}"""))
                .andRespond(withCreatedEntity(URI.create(USERS + "/s1")));
        assertThat(credentials.create("ana@ejemplo.test", "Ana Prueba Uno", "secret")).contains("s1");
    }

    @Test
    void anEmailInUseIsNotAnError() {
        server.expect(requestTo(USERS)).andRespond(withStatus(HttpStatus.CONFLICT));
        assertThat(credentials.create("ana@ejemplo.test", "Ana", "secret")).isEmpty();
    }

    @Test
    void onlyWhoHasNotChosenAPasswordIsFound() {
        server.expect(requestTo(USERS + "?exact=true&email=ana%40ejemplo.test"))
                .andRespond(withSuccess("[" + UNUSED + "]", MediaType.APPLICATION_JSON));
        assertThat(credentials.findUnused("ana@ejemplo.test")).contains("s1");
    }

    @Test
    void aPasswordThatThePersonChoseIsNeverReplaced() {
        server.expect(requestTo(USERS + "/s1")).andRespond(withSuccess(USED, MediaType.APPLICATION_JSON));
        assertThat(credentials.renew("s1", "other")).isFalse();
    }

    @Test
    void anUnusedPasswordIsReplaced() {
        server.expect(requestTo(USERS + "/s1")).andRespond(withSuccess(UNUSED, MediaType.APPLICATION_JSON));
        server.expect(requestTo(USERS + "/s1/reset-password")).andExpect(method(HttpMethod.PUT))
                .andExpect(content().json("{\"value\":\"other\",\"temporary\":true}")).andRespond(withNoContent());
        assertThat(credentials.renew("s1", "other")).isTrue();
        server.verify();
    }

    @Test
    void aFailureIsToldWithoutDetails() {
        server.expect(requestTo(USERS + "/s1")).andRespond(withServerError());
        assertThatThrownBy(() -> credentials.renew("s1", "other")).isInstanceOf(AccessException.class)
                .hasMessageContaining("no respondió");
    }

    @Test
    void withoutAProviderNobodyGetsAnAccount() {
        final var none = new CredentialsConfig().notAvailable();
        assertThatThrownBy(() -> none.create("a", "b", "c")).isInstanceOf(AccessException.class);
        assertThatThrownBy(() -> none.findUnused("a")).isInstanceOf(AccessException.class);
        assertThatThrownBy(() -> none.renew("a", "b")).isInstanceOf(AccessException.class);
    }
}
