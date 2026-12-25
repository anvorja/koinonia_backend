package com.koinonia.bff;

import java.security.Principal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Session state for the web app. OAuth tokens stay on the server and are never part of the answer. */
@RestController
class SessionController {

    @GetMapping("/bff/session")
    SessionResponse session(Principal principal, CsrfToken csrf) {
        return new SessionResponse(principal != null, csrf.getParameterName(), csrf.getToken());
    }

    /** The CSRF pair is meant for the logout form, which must be a full page navigation. */
    record SessionResponse(boolean authenticated, String csrfParameter, String csrfToken) {
    }
}
