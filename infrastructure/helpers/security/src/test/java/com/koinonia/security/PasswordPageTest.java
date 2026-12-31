package com.koinonia.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.security.IdentityProperties.Provider;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

class PasswordPageTest {
    private final InMemoryClientRegistrationRepository clients = new InMemoryClientRegistrationRepository(
            ClientRegistration.withRegistrationId("koinonia").clientId("web").clientSecret("secret")
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .redirectUri("https://app.test/back").scope("openid")
                    .authorizationUri("https://id.test/oauth2/authorize").tokenUri("https://id.test/token").build());

    @Test
    void cognitoHasAPageAndComingBackIsStillASafeSignIn() {
        assertThat(address(Provider.COGNITO, "password")).startsWith("https://id.test/forgotPassword?")
                .contains("client_id=web", "state=", "nonce=", "redirect_uri=https://app.test/back", "lang=es");
        assertThat(address(Provider.COGNITO, "other")).startsWith("https://id.test/oauth2/authorize?")
                .contains("prompt=login");
    }

    @Test
    void keycloakReceivesAnAction() {
        assertThat(address(Provider.KEYCLOAK, "password")).startsWith("https://id.test/oauth2/authorize?")
                .contains("kc_action=UPDATE_PASSWORD");
        assertThat(address(Provider.KEYCLOAK, "other")).doesNotContain("kc_action");
    }

    private String address(Provider provider, String parameter) {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/koinonia");
        request.setServletPath("/oauth2/authorization/koinonia");
        request.addParameter(parameter, "");
        return new SecondFactorRequestResolver(clients, provider).resolve(request).getAuthorizationRequestUri();
    }
}
