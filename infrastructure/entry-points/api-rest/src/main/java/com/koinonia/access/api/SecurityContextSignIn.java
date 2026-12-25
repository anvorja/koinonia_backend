package com.koinonia.access.api;

import com.koinonia.access.model.gateways.SignIn;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** The security configuration already turned the answer of the provider into an authority. */
@Component
class SecurityContextSignIn implements SignIn {
    private static final String SECOND_FACTOR = "SECOND_FACTOR";

    @Override
    public boolean hasSecondFactor() {
        final Authentication current = SecurityContextHolder.getContext().getAuthentication();
        return current != null && current.getAuthorities().stream()
                .anyMatch(authority -> SECOND_FACTOR.equals(authority.getAuthority()));
    }
}
