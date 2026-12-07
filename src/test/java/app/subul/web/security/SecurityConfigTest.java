package app.subul.web.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Which requests ignore a token entirely (a stale token must never break browsing or signing in). */
class SecurityConfigTest {

    @Test
    void publicReadsAndSignInIgnoreTokens() {
        assertThat(SecurityConfig.isPublic("GET", "/api/v1/babs")).isTrue();
        assertThat(SecurityConfig.isPublic("GET", "/api/v1/babs/tawba/clips")).isTrue();
        assertThat(SecurityConfig.isPublic("GET", "/api/v1/clips/3")).isTrue();
        assertThat(SecurityConfig.isPublic("GET", "/api/v1/clip-lengths")).isTrue();
        assertThat(SecurityConfig.isPublic("GET", "/api/v1/link-sites")).isTrue();
        assertThat(SecurityConfig.isPublic("GET", "/api/v1/sources/1/clips")).isTrue();
        assertThat(SecurityConfig.isPublic("POST", "/api/v1/auth/google")).isTrue();
        assertThat(SecurityConfig.isPublic("GET", "/api/v1/reminders")).isTrue();

        assertThat(SecurityConfig.isPublic("GET", "/api/v1/me")).isFalse();
        assertThat(SecurityConfig.isPublic("GET", "/api/v1/admin/babs")).isFalse();
        assertThat(SecurityConfig.isPublic("POST", "/api/v1/submissions")).isFalse();
        assertThat(SecurityConfig.isPublic("PUT", "/api/v1/babs")).isFalse();
    }
}
