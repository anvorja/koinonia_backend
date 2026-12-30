package com.koinonia.access.bff;

import com.koinonia.access.usecase.EndSessionsUseCase;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Closes everything before the page of the provider changes the password, which never passes through here. */
@RestController
@RequestMapping("/bff/password")
class PasswordController {
    private final EndSessionsUseCase sessions;

    PasswordController(EndSessionsUseCase sessions) {
        this.sessions = sessions;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void begin(@RegisteredOAuth2AuthorizedClient("koinonia") OAuth2AuthorizedClient client,
               Authentication person, HttpSession session) {
        sessions.endAll(person.getName(), client.getAccessToken().getTokenValue());
        session.invalidate();
    }
}
