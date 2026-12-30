package com.koinonia.api;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Many accounts from one address also have a limit when they ask the assistant. It completes the one of each account,
 * and the addresses are never written in the database.
 */
@Component
class AssistantAddressFilter extends OncePerRequestFilter {
    private static final Logger LOG = LoggerFactory.getLogger(AssistantAddressFilter.class);

    private final AddressCounter counter;
    private final int limit;
    private final SecurityErrorHandlers errors;

    @Autowired
    AssistantAddressFilter(@Value("${koinonia.assistant.questions-per-address-minute}") int limit,
                           SecurityErrorHandlers errors) {
        this(new AddressCounter(System::currentTimeMillis), limit, errors);
    }

    AssistantAddressFilter(AddressCounter counter, int limit, SecurityErrorHandlers errors) {
        if (limit < 1) {
            throw new IllegalArgumentException("The limit of questions must be positive");
        }
        this.counter = counter;
        this.limit = limit;
        this.errors = errors;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !HttpMethod.POST.matches(request.getMethod())
                || !request.getRequestURI().endsWith("/me/assistant/questions");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        final int made = counter.add(request.getRemoteAddr());
        if (made > limit) {
            if (made == limit + 1) {
                LOG.warn("Limit exceeded: questions to the assistant from one address");
            }
            errors.tooMany(response, counter.secondsLeft());
            return;
        }
        chain.doFilter(request, response);
    }
}
