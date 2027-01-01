package com.koinonia.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.security.Principal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * For whoever signed in. One account cannot take the server from the others, and a session of the web ends some hours
 * after the password was written, although it never stopped being used: a stolen one does not last.
 */
@Component
class SignedInGuard implements HandlerInterceptor, WebMvcConfigurer {
    private static final Logger LOG = LoggerFactory.getLogger(SignedInGuard.class);
    private static final String WHO_IS_HERE = "/bff/session";

    private final AddressCounter counter;
    private final int limit;
    private final Duration longest;
    private final SecurityErrorHandlers errors;
    private final Clock clock;

    @Autowired
    SignedInGuard(@Value("${koinonia.account-requests-per-minute}") int limit,
                  @Value("${koinonia.longest-session}") Duration longest, SecurityErrorHandlers errors, Clock clock) {
        this(new AddressCounter(clock::millis), limit, longest, errors, clock);
    }

    SignedInGuard(AddressCounter counter, int limit, Duration longest, SecurityErrorHandlers errors, Clock clock) {
        this.counter = counter;
        this.limit = limit;
        this.longest = longest;
        this.errors = errors;
        this.clock = clock;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/**", "/bff/**").order(Ordered.HIGHEST_PRECEDENCE);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        final Principal person = request.getUserPrincipal();
        if (person == null) {
            return true;
        }
        if (isOld(person)) {
            final HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            if (WHO_IS_HERE.equals(request.getRequestURI())) {
                // Asked again, without the session, it says that nobody is there.
                response.sendRedirect(WHO_IS_HERE);
            } else {
                errors.commence(request, response, null);
            }
            return false;
        }
        final int made = counter.add(person.getName());
        if (made == limit + 1) {
            LOG.warn("Limit exceeded: requests of the account {}", person.getName());
        }
        if (made > limit) {
            errors.tooMany(response, counter.secondsLeft());
            return false;
        }
        return true;
    }

    /** Only in the web: the app renews its own with the provider, which can end them. */
    private boolean isOld(Principal person) {
        if (!(person instanceof Authentication signedIn) || !(signedIn.getPrincipal() instanceof OidcUser user)) {
            return false;
        }
        final Instant since = user.getAuthenticatedAt() == null ? user.getIssuedAt() : user.getAuthenticatedAt();
        return since != null && since.plus(longest).isBefore(clock.instant());
    }
}
