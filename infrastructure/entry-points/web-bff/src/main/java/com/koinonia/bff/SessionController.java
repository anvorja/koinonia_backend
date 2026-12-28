package com.koinonia.bff;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Session state for the web app. OAuth tokens stay on the server and are never part of the answer. */
@RestController
class SessionController {
    private final boolean secondFactorHere;

    SessionController(@Value("${koinonia.identity.provider}") String provider) {
        this.secondFactorHere = "COGNITO".equals(provider);
    }

    @GetMapping("/bff/session")
    SessionResponse session(@AuthenticationPrincipal OidcUser user, CsrfToken csrf) {
        return new SessionResponse(user != null, user == null ? null : user.getEmail(),
                csrf.getParameterName(), csrf.getToken(), secondFactorHere);
    }

    /**
     * The CSRF pair is meant for the logout form, which must be a full page navigation.
     *
     * @param email            the one this person signs in with, as the provider tells it
     * @param secondFactorHere the provider has no page to set up the authenticator app, so the web app shows its own
     */
    record SessionResponse(boolean authenticated, String email, String csrfParameter, String csrfToken,
                           boolean secondFactorHere) {
    }
}
