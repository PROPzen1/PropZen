package com.propzen.shared.security;

import com.propzen.shared.web.ApiExceptionHandler;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

/**
 * Who may call what (customers and dealers). Everything needs a valid access token except the endpoints listed as
 * public below. Admin endpoints ({@code /api/v1/admin/**}) have their own rules and token secret, in the Admin module.
 *
 * <p>Tokens travel in the {@code Authorization: Bearer} header, never in cookies, so browsers never send them
 * on their own; that is why CSRF protection (which defends cookie-based logins) is switched off.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class SecurityConfiguration {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthenticationEntryPoint entryPoint,
                                            AccessDeniedHandler accessDenied) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .authorizeHttpRequests(requests -> requests
                        // Public: signing up, logging in, refreshing and resetting a password, reference data for those screens,
                        // and customer search and listing pages.
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/signup/**", "/api/v1/auth/login/**", "/api/v1/auth/refresh",
                                "/api/v1/auth/password-reset/**", "/api/v1/listings/search").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/countries", "/api/v1/cities", "/api/v1/localities/**",
                                "/api/v1/policies/**", "/api/v1/listings/*", "/actuator/health").permitAll()
                        .requestMatchers("/error").permitAll()
                        // A dealer's own business details; whether they're approved is checked separately.
                        .requestMatchers("/api/v1/dealer/**").hasRole("DEALER")
                        // A customer's own profile and enquiries, and contacting a dealer.
                        .requestMatchers("/api/v1/customer/**").hasRole("CUSTOMER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/listings/*/leads").hasRole("CUSTOMER")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(rolesFromToken()))
                        .authenticationEntryPoint(entryPoint))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDenied));
        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(SecurityProperties properties) {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(properties.corsAllowedOrigins());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cors.setExposedHeaders(List.of("Retry-After"));
        cors.setMaxAge(3600L);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }

    /** Missing, invalid or expired token, or a session that has ended. */
    @Bean
    AuthenticationEntryPoint authenticationEntryPoint(JsonMapper json) {
        return (request, response, exception) -> write(json, response,
                ApiExceptionHandler.problem(HttpStatus.UNAUTHORIZED, "unauthenticated", "Please log in to continue."));
    }

    /** Logged in, but not allowed to do this. */
    @Bean
    AccessDeniedHandler accessDeniedHandler(JsonMapper json) {
        return (request, response, exception) -> write(json, response,
                ApiExceptionHandler.problem(HttpStatus.FORBIDDEN, "forbidden", "You don't have access to this."));
    }

    // Roles in the token ("customer", "dealer") become Spring Security roles (ROLE_CUSTOMER, ROLE_DEALER).
    private static JwtAuthenticationConverter rolesFromToken() {
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            List<String> roles = jwt.getClaimAsStringList(CurrentUser.ROLES_CLAIM);
            return roles == null ? List.<GrantedAuthority>of() : roles.stream()
                    .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role.toUpperCase(Locale.ROOT)))
                    .toList();
        });
        return converter;
    }

    private static void write(JsonMapper json, HttpServletResponse response, ProblemDetail problem) throws IOException {
        response.setStatus(problem.getStatus());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), problem);
    }
}
