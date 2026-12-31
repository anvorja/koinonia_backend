package com.koinonia.security;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.SupplierJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Two ways in, one API: the mobile app sends an access token and the web app a session cookie.
 * Everything is denied unless it is listed here. Business permissions are decided by the use cases.
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(IdentityProperties.class)
public class SecurityConfig {
    private static final String[] PUBLIC_READS = {
        "/api/v1/events", "/api/v1/welcome/**", "/api/v1/privacy/policy", "/api/v1/supplies/wanted",
        "/bff/session"};
    private static final RequestMatcher HAS_BEARER_TOKEN = request -> {
        final String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        return header != null && header.toLowerCase(Locale.ROOT).startsWith("bearer ");
    };

    private final AuthenticationEntryPoint unauthenticated;
    private final AccessDeniedHandler denied;

    public SecurityConfig(AuthenticationEntryPoint unauthenticated, AccessDeniedHandler denied) {
        this.unauthenticated = unauthenticated;
        this.denied = denied;
    }

    @Bean
    @Order(1)
    SecurityFilterChain mobileApi(HttpSecurity http, IdentityProperties identity) throws Exception {
        return http.securityMatcher(HAS_BEARER_TOKEN)
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/api/v1/**").authenticated()
                        .anyRequest().denyAll())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // A well formed token exempts the call, since other sites cannot send it. The rest is refused.
                .csrf(csrf -> csrf.csrfTokenRepository(new CookieCsrfTokenRepository()))
                .oauth2ResourceServer(server -> server
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(token -> new JwtAuthenticationToken(token,
                                SecondFactor.add(identity.provider(), token, List.of()))))
                        .authenticationEntryPoint(unauthenticated).accessDeniedHandler(denied))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(unauthenticated).accessDeniedHandler(denied))
                .build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain webSession(HttpSecurity http, IdentityProperties identity,
                                   ClientRegistrationRepository clients, ProviderLogout provider,
                                   @Value("${springdoc.api-docs.enabled:false}") boolean docsEnabled)
            throws Exception {
        return http
                .authorizeHttpRequests(requests -> {
                    requests.requestMatchers(HttpMethod.GET, PUBLIC_READS).permitAll()
                            .requestMatchers("/actuator/health/**").permitAll()
                            .requestMatchers("/api/v1/**", "/bff/second-factor", "/bff/password")
                            .authenticated();
                    if (docsEnabled) {
                        requests.requestMatchers("/v3/api-docs/**", "/swagger-ui/**").permitAll();
                    }
                    requests.anyRequest().denyAll();
                })
                .csrf(CsrfConfigurer::spa)
                // After signing in people always go to the start page. Without this, each refused call saves a session.
                .requestCache(RequestCacheConfigurer::disable)
                .oauth2Login(login -> login
                        .authorizationEndpoint(start -> start
                                .authorizationRequestResolver(new SecondFactorRequestResolver(clients,
                                        identity.provider())))
                        .userInfoEndpoint(user -> user.userAuthoritiesMapper(granted -> granted.stream()
                                .filter(OidcUserAuthority.class::isInstance).map(OidcUserAuthority.class::cast)
                                .findFirst().map(OidcUserAuthority::getIdToken)
                                .map(token -> SecondFactor.add(identity.provider(), token, granted))
                                .orElseGet(() -> new HashSet<>(granted))))
                        .defaultSuccessUrl(identity.webBaseUrl() + "/inicio", true)
                        .failureUrl(identity.webBaseUrl() + "/ingresar?error"))
                .logout(logout -> logout
                        .deleteCookies("KOINONIA_SESSION")
                        .logoutSuccessHandler(new ProviderLogoutHandler(identity, provider)))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(unauthenticated).accessDeniedHandler(denied))
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                docsEnabled
                                        ? "default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:"
                                        : "default-src 'none'; frame-ancestors 'none'")))
                .build();
    }

    @Bean
    ProviderLogout providerLogout(IdentityProperties identity,
                                  @Value("${spring.security.oauth2.client.registration.koinonia.client-id}")
                                  String webClientId) {
        return new ProviderLogout(identity, webClientId);
    }

    /** Lazy: the provider is contacted with the first token, not at startup. */
    @Bean
    JwtDecoder jwtDecoder(IdentityProperties identity) {
        return new SupplierJwtDecoder(() -> {
            final NimbusJwtDecoder decoder = NimbusJwtDecoder.withIssuerLocation(identity.issuerUri()).build();
            decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                    JwtValidators.createDefaultWithIssuer(identity.issuerUri()),
                    new AccessTokenValidator(identity.provider(), identity.apiClientIds())));
            return decoder;
        });
    }
}
