package com.koinonia.security;

import com.koinonia.security.IdentityProperties.Provider;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.ClaimAccessor;

/**
 * Reads from the token of the provider whether the person used a second factor, and turns it into an authority.
 * Keycloak answers with the level of the sign in ({@code acr}). Cognito says nothing about it in its tokens, so for
 * now nobody has a second factor there and the privileged roles stay closed.
 */
public final class SecondFactor {
    public static final String AUTHORITY = "SECOND_FACTOR";
    /** Level that the sign in flow of the provider gives to a password plus a code. */
    static final String LEVEL = "2";

    private SecondFactor() {
    }

    static Set<GrantedAuthority> add(Provider provider, ClaimAccessor token,
                                     Collection<? extends GrantedAuthority> authorities) {
        final Set<GrantedAuthority> all = new HashSet<>(authorities);
        if (provider == Provider.KEYCLOAK && LEVEL.equals(token.getClaimAsString("acr"))) {
            all.add(new SimpleGrantedAuthority(AUTHORITY));
        }
        return all;
    }
}
