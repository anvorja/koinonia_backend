package com.koinonia.api;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Limits what one address may ask without signing in: public pages and the start of the sign in. Whoever signed in is
 * not counted, so a busy shared connection never closes the app to them. Runs before the security filters and right
 * after the one that reads the session from the database.
 */
@Component
@Order(AnonymousLimitFilter.AFTER_SESSION)
class AnonymousLimitFilter extends OncePerRequestFilter {
    /** Spring Session places its filter at {@code SessionRepositoryFilter.DEFAULT_ORDER}. */
    static final int AFTER_SESSION = Ordered.HIGHEST_PRECEDENCE + 51;
    private static final Logger LOG = LoggerFactory.getLogger(AnonymousLimitFilter.class);

    private final AddressCounter counter;
    private final AddressCounter refused = new AddressCounter(System::currentTimeMillis);
    private final int limit;
    private final String signInPage;
    private final SecurityErrorHandlers errors;

    @Autowired
    AnonymousLimitFilter(@Value("${koinonia.anonymous-requests-per-minute}") int limit,
                         @Value("${koinonia.identity.web-base-url}") String webBaseUrl, SecurityErrorHandlers errors) {
        this(new AddressCounter(System::currentTimeMillis), limit, webBaseUrl, errors);
    }

    AnonymousLimitFilter(AddressCounter counter, int limit, String webBaseUrl, SecurityErrorHandlers errors) {
        if (limit < 1) {
            throw new IllegalArgumentException("The limit of anonymous requests must be positive");
        }
        this.counter = counter;
        this.limit = limit;
        this.signInPage = webBaseUrl + "/ingresar?error";
        this.errors = errors;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        final HttpSession session = request.getSession(false);
        return request.getRequestURI().startsWith("/actuator/")
                || session != null && session.getAttribute(
                        HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY) != null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getHeader(HttpHeaders.AUTHORIZATION) != null) {
            chain.doFilter(request, response);
            watchRefusal(request, response);
            return;
        }
        final int made = counter.add(request.getRemoteAddr());
        if (made <= limit) {
            chain.doFilter(request, response);
            return;
        }
        if (made == limit + 1) {
            LOG.warn("Limit exceeded: anonymous requests from {}", request.getRemoteAddr());
        }
        if (request.getRequestURI().startsWith("/oauth2/")) {
            // The browser is leaving the web app: it goes back to a page instead of showing JSON.
            response.sendRedirect(signInPage);
        } else {
            errors.tooMany(response, counter.secondsLeft());
        }
    }

    /**
     * Whoever tries invented tokens only gets a 401, but their address is written down. It is not closed: the real
     * members of the church may share it.
     */
    private void watchRefusal(HttpServletRequest request, HttpServletResponse response) {
        if (response.getStatus() == HttpServletResponse.SC_UNAUTHORIZED
                && refused.add(request.getRemoteAddr()) == limit + 1) {
            LOG.warn("Many invalid tokens from {}", request.getRemoteAddr());
        }
    }
}
