package com.koinonia.access.bff;

import com.koinonia.access.usecase.EndSessionsUseCase;
import com.koinonia.security.ProviderLogout;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Closes everything before the page of the provider changes the password, which never passes through here. */
@RestController
@RequestMapping("/bff/password")
class PasswordController {
    private final EndSessionsUseCase sessions;
    private final ProviderLogout provider;

    PasswordController(EndSessionsUseCase sessions, ProviderLogout provider) {
        this.sessions = sessions;
        this.provider = provider;
    }

    @PostMapping
    LeaveResponse begin(Authentication person, HttpSession session) {
        final String address = provider.address(person);
        sessions.endAll(person.getName());
        session.invalidate();
        return new LeaveResponse(address);
    }

    /** @param address where the browser goes first, so that the provider forgets them too */
    record LeaveResponse(String address) {
    }
}
