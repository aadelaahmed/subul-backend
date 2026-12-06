package app.subul.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;

import app.subul.TestFixtures;
import app.subul.auth.TokenService;
import app.subul.auth.UserRepository.UserRow;

/** Our own access tokens: what we issue is accepted, everything else is refused. */
class JwtTokensTest {

    final SecurityConfig config = new SecurityConfig();
    final SecretKey key = config.jwtSigningKey(TestFixtures.props());

    static final UserRow ADMIN = new UserRow(7, "dev", "Admin", null, "admin");
    static final UserRow USER = new UserRow(8, "google", "Ali", "ali@example.com", "user");

    TokenService tokens(SecretKey signingKey, Clock clock) {
        return new TokenService(config.jwtEncoder(signingKey), TestFixtures.props(), clock);
    }

    @Test
    void issuedTokenCarriesUserIdAndRoles() {
        TokenService.IssuedToken token = tokens(key, Clock.systemUTC()).issue(ADMIN);
        Jwt jwt = config.jwtDecoder(key).decode(token.accessToken());

        assertThat(jwt.getSubject()).isEqualTo("7");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("USER", "ADMIN");
        assertThat(token.expiresAt()).isAfter(Instant.now().plus(Duration.ofDays(13)));
    }

    @Test
    void normalUserHasNoAdminRole() {
        Jwt jwt = config.jwtDecoder(key).decode(tokens(key, Clock.systemUTC()).issue(USER).accessToken());
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("USER");
    }

    @Test
    void expiredTokenIsRejected() {
        Clock monthAgo = Clock.fixed(Instant.now().minus(Duration.ofDays(30)), ZoneOffset.UTC);
        String token = tokens(key, monthAgo).issue(ADMIN).accessToken();
        assertThatThrownBy(() -> config.jwtDecoder(key).decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        SecretKey other = config.jwtSigningKey(TestFixtures.props("another-secret-0123456789abcdef-xyz!", 20, null));
        String token = tokens(other, Clock.systemUTC()).issue(ADMIN).accessToken();
        assertThatThrownBy(() -> config.jwtDecoder(key).decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenFromAnotherIssuerIsRejected() {
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("someone-else").subject("7")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600)).build();
        String token = config.jwtEncoder(key)
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        assertThatThrownBy(() -> config.jwtDecoder(key).decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void garbageIsRejected() {
        assertThatThrownBy(() -> config.jwtDecoder(key).decode("not.a.token")).isInstanceOf(JwtException.class);
    }

    @Test
    void missingOrShortSecretStopsStartup() {
        assertThatThrownBy(() -> config.jwtSigningKey(TestFixtures.props(null, 20, null)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> config.jwtSigningKey(TestFixtures.props("too-short", 20, null)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void publicReadsAndSignInIgnoreTokens() {
        assertThat(SecurityConfig.isPublic("GET", "/api/v1/babs")).isTrue();
        assertThat(SecurityConfig.isPublic("GET", "/api/v1/babs/tawba/clips")).isTrue();
        assertThat(SecurityConfig.isPublic("GET", "/api/v1/clips/3")).isTrue();
        assertThat(SecurityConfig.isPublic("GET", "/api/v1/clip-lengths")).isTrue();
        assertThat(SecurityConfig.isPublic("GET", "/api/v1/sources/1/clips")).isTrue();
        assertThat(SecurityConfig.isPublic("POST", "/api/v1/auth/google")).isTrue();
        assertThat(SecurityConfig.isPublic("GET", "/api/v1/reminders")).isTrue();

        assertThat(SecurityConfig.isPublic("GET", "/api/v1/me")).isFalse();
        assertThat(SecurityConfig.isPublic("GET", "/api/v1/admin/babs")).isFalse();
        assertThat(SecurityConfig.isPublic("POST", "/api/v1/submissions")).isFalse();
        assertThat(SecurityConfig.isPublic("PUT", "/api/v1/babs")).isFalse();
    }
}
