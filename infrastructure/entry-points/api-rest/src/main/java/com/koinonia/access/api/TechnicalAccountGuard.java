package com.koinonia.access.api;

import com.koinonia.access.usecase.KeepTechnicalAccountsOutUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Says what a technical account may use. Everything else is closed to it, also what is added later, so nobody has to
 * remember this rule in a new module.
 */
@Component
class TechnicalAccountGuard implements HandlerInterceptor, WebMvcConfigurer {
    private static final List<PathPattern> ALLOWED = patterns("/admin/**", "/scopes/**", "/areas", "/safety/**",
            "/privacy/**", "/welcome/**", "/me", "/me/profile", "/me/manual", "/me/notices/**", "/me/notice-choices/**",
            "/me/device/**", "/me/assistant", "/me/assistant/questions",
            "/me/privacy/**", "/me/data-requests", "/me/sessions/closure");
    /** What the community sees, to look at it and correct it. Here nothing is asked, offered nor answered. */
    private static final List<PathPattern> READABLE = patterns("/events", "/supplies/wanted", "/me/data", "/me/hymnal",
            "/community/talents", "/community/people/{id}", "/community/people/{id}/talents", "/community/groups",
            "/community/services", "/community/learning", "/community/market", "/community/trips",
            "/community/sharing", "/community/emergencies");

    private final KeepTechnicalAccountsOutUseCase keepOut;

    TechnicalAccountGuard(KeepTechnicalAccountsOutUseCase keepOut) {
        this.keepOut = keepOut;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/v1/**");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        final Principal person = request.getUserPrincipal();
        if (person != null && !isAllowed(request)) {
            keepOut.check(person.getName());
        }
        return true;
    }

    /** What an account left in the community before being technical can always be taken away. */
    private static boolean isAllowed(HttpServletRequest request) {
        final PathContainer path = PathContainer.parsePath(request.getRequestURI());
        return HttpMethod.DELETE.matches(request.getMethod()) || matches(ALLOWED, path)
                || HttpMethod.GET.matches(request.getMethod()) && matches(READABLE, path);
    }

    private static boolean matches(List<PathPattern> patterns, PathContainer path) {
        return patterns.stream().anyMatch(pattern -> pattern.matches(path));
    }

    private static List<PathPattern> patterns(String... paths) {
        return List.of(paths).stream().map(path -> PathPatternParser.defaultInstance.parse("/api/v1" + path)).toList();
    }
}
