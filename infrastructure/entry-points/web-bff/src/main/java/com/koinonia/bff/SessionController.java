package com.koinonia.bff;

import java.security.Principal;
import org.springframework.beans.factory.annotation.Value;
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
    SessionResponse session(Principal principal, CsrfToken csrf) {
        return new SessionResponse(principal != null, csrf.getParameterName(), csrf.getToken(),
                secondFactorHere);
    }

    /**
     * The CSRF pair is meant for the logout form, which must be a full page navigation.
     *
     * @param secondFactorHere the provider has no page to set up the authenticator app, so the web app shows its own
     */
    record SessionResponse(boolean authenticated, String csrfParameter, String csrfToken, boolean secondFactorHere) {
    }
}
