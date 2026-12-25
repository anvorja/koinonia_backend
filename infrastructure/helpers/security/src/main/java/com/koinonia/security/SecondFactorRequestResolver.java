package com.koinonia.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

/** Asks the provider for the second factor when the web app opens the sign in address with {@code ?mfa}. */
class SecondFactorRequestResolver implements OAuth2AuthorizationRequestResolver {
    private final OAuth2AuthorizationRequestResolver standard;

    SecondFactorRequestResolver(ClientRegistrationRepository clients) {
        this.standard = new DefaultOAuth2AuthorizationRequestResolver(clients, "/oauth2/authorization");
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
        return withLevel(request, standard.resolve(request));
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String registrationId) {
        return withLevel(request, standard.resolve(request, registrationId));
    }

    private static OAuth2AuthorizationRequest withLevel(HttpServletRequest request,
                                                        OAuth2AuthorizationRequest authorization) {
        if (authorization == null || !request.getParameterMap().containsKey("mfa")) {
            return authorization;
        }
        return OAuth2AuthorizationRequest.from(authorization)
                .additionalParameters(parameters -> parameters.put("acr_values", SecondFactor.LEVEL)).build();
    }
}
