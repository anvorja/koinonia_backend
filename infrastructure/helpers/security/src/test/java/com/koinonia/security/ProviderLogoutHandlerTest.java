package com.koinonia.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.security.IdentityProperties.Provider;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

class ProviderLogoutHandlerTest {
    private final Authentication signedIn = new TestingAuthenticationToken(new DefaultOidcUser(List.of(),
            new OidcIdToken("id-token", Instant.EPOCH, Instant.MAX, Map.of("sub", "ana"))), null);

    @Test
    void keycloakReceivesTheReturnAddressAndTheHint() throws IOException {
        assertThat(redirect(Provider.KEYCLOAK, signedIn)).isEqualTo("https://id.test/logout?client_id=web"
                + "&post_logout_redirect_uri=https%3A%2F%2Fapp.test&id_token_hint=id-token");
    }

    @Test
    void keycloakWorksWithoutAnOidcUser() throws IOException {
        assertThat(redirect(Provider.KEYCLOAK, new TestingAuthenticationToken("ana", null)))
                .doesNotContain("id_token_hint").contains("client_id=web");
    }

    @Test
    void cognitoUsesItsOwnParameters() throws IOException {
        assertThat(redirect(Provider.COGNITO, signedIn))
                .isEqualTo("https://id.test/logout?client_id=web&logout_uri=https%3A%2F%2Fapp.test");
    }

    @Test
    void withoutASessionItJustReturnsToTheWebApp() throws IOException {
        assertThat(redirect(Provider.KEYCLOAK, null)).isEqualTo("https://app.test");
    }

    private static String redirect(Provider provider, Authentication authentication) throws IOException {
        final IdentityProperties identity = new IdentityProperties(provider, "https://id.test", List.of("mobile"),
                "https://app.test", "https://id.test/logout");
        final MockHttpServletResponse response = new MockHttpServletResponse();
        new ProviderLogoutHandler(identity, new ProviderLogout(identity, "web"))
                .onLogoutSuccess(new MockHttpServletRequest(), response, authentication);
        return response.getRedirectedUrl();
    }
}
