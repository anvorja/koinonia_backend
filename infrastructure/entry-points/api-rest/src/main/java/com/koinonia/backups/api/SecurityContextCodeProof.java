package com.koinonia.backups.api;

import com.koinonia.backups.model.gateways.CodeProof;
import java.time.Instant;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.ClaimAccessor;
import org.springframework.stereotype.Component;

/**
 * The provider asks for the password and the code in the same sign in, and says when it was. Renewing a session does
 * not change it.
 */
@Component
class SecurityContextCodeProof implements CodeProof {
    private static final String SECOND_FACTOR = "SECOND_FACTOR";

    @Override
    public Optional<Instant> writtenAt() {
        final Authentication current = SecurityContextHolder.getContext().getAuthentication();
        if (current == null || current.getAuthorities().stream()
                .noneMatch(authority -> SECOND_FACTOR.equals(authority.getAuthority()))
                || !(current.getPrincipal() instanceof ClaimAccessor token)) {
            return Optional.empty();
        }
        return Optional.ofNullable(token.getClaimAsInstant("auth_time"));
    }
}
