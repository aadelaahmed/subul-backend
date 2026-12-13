package app.subul.web.security;

import java.time.Duration;
import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import app.subul.application.account.AccountService;

/**
 * Stateless API security.
 * <ul>
 *   <li>Reading abwab, clips, sources and the reminder settings is public.</li>
 *   <li>Signing in is public; everything else needs our JWT.</li>
 *   <li>{@code /api/v1/admin/**} needs the ADMIN role, read from the database on each request
 *       ({@link UserRoles}), so a demoted or deleted admin loses access at once.</li>
 *   <li>Browsers may call the API only from the origins in {@code app.cors.allowed-origins}.</li>
 * </ul>
 * Our tokens are checked with the {@code JwtDecoder} bean from {@code infrastructure.auth.JwtConfig}.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    @Bean
    SecurityFilterChain api(HttpSecurity http, AccountService accounts) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)  // no cookies or sessions, so no CSRF surface
                .cors(Customizer.withDefaults())         // uses the corsConfigurationSource bean below
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/v1/babs/**", "/api/v1/clips/**", "/api/v1/sources/**",
                                "/api/v1/videos/*/picture",
                                "/api/v1/reminders", "/api/v1/clip-lengths", "/api/v1/link-sites", "/api/v1/announcement").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/**").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers(HttpMethod.GET, "/privacy", "/delete-account").permitAll()
                        // The web app (N25): its page and files; it signs in like the phone app, through the API.
                        .requestMatchers(HttpMethod.GET, "/app", "/app/**", "/admin").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o.jwt(jwt -> jwt.jwtAuthenticationConverter(new UserRoles(accounts))));
        return http.build();
    }

    /**
     * CORS for browser clients. Bearer tokens travel in the Authorization header, never cookies, so
     * credentials stay off. Preflight answers are cached for an hour.
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource(CorsProperties cors) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(cors.allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        config.setAllowCredentials(false);
        config.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    /**
     * Public reads and sign-in ignore any Authorization header. Otherwise an app that attaches a stale
     * token to every call would get 401 on the home screen, or be unable to sign in again.
     */
    @Bean
    BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver standard = new DefaultBearerTokenResolver();
        return request -> isPublic(request.getMethod(), request.getRequestURI()) ? null : standard.resolve(request);
    }

    static boolean isPublic(String method, String path) {
        if ("GET".equals(method)) {
            return path.startsWith("/api/v1/babs") || path.startsWith("/api/v1/clips")
                    || path.startsWith("/api/v1/sources") || path.equals("/api/v1/reminders")
                    || path.equals("/api/v1/clip-lengths") || path.equals("/api/v1/link-sites");
        }
        return "POST".equals(method) && path.startsWith("/api/v1/auth/");
    }
}
