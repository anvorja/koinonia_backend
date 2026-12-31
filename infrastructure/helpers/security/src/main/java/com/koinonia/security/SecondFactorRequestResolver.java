package com.koinonia.security;

import com.koinonia.security.IdentityProperties.Provider;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Asks the provider for the second factor when the web app opens the sign in address with {@code ?mfa}.
 * Cognito always asks for it when the person has one, and fails without saying why when a level is requested for
 * someone who has none. So there it is enough to sign in again.
 *
 * <p>With {@code ?password} it opens the page of the provider that changes the password. Coming back is signing in.
 */
class SecondFactorRequestResolver implements OAuth2AuthorizationRequestResolver {
    private final OAuth2AuthorizationRequestResolver standard;
    private final Provider provider;

    SecondFactorRequestResolver(ClientRegistrationRepository clients, Provider provider) {
        this.standard = new DefaultOAuth2AuthorizationRequestResolver(clients, "/oauth2/authorization");
        this.provider = provider;
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
        return withLevel(request, standard.resolve(request));
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String registrationId) {
        return withLevel(request, standard.resolve(request, registrationId));
    }

    private OAuth2AuthorizationRequest withLevel(HttpServletRequest request,
                                                 OAuth2AuthorizationRequest authorization) {
        if (authorization == null) {
            return null;
        }
        final boolean secondFactor = request.getParameterMap().containsKey("mfa");
        final Map<String, Object> extra = new HashMap<>();
        if (provider == Provider.COGNITO) {
            extra.put("lang", "es");
            // Cognito remembers for an hour who was in this browser, also after closing every session of theirs.
            extra.put("prompt", "login");
        } else if (secondFactor) {
            extra.put("acr_values", SecondFactor.KEYCLOAK_LEVEL);
        }
        final OAuth2AuthorizationRequest.Builder changed = OAuth2AuthorizationRequest.from(authorization);
        if (request.getParameterMap().containsKey("password")) {
            if (provider == Provider.COGNITO) {
                changed.authorizationUri(UriComponentsBuilder.fromUriString(authorization.getAuthorizationUri())
                        .replacePath("/forgotPassword").toUriString());
            } else {
                extra.put("kc_action", "UPDATE_PASSWORD");
            }
        }
        return changed.additionalParameters(parameters -> parameters.putAll(extra)).build();
    }
}
