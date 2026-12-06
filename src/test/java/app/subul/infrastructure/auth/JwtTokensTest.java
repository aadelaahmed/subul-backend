package app.subul.infrastructure.auth;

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
import app.subul.application.account.TokenIssuer;
import app.subul.domain.account.User;

/** Our own access tokens: what we issue is accepted, everything else is refused. */
class JwtTokensTest {

    final JwtConfig config = new JwtConfig();
    final SecretKey key = config.jwtSigningKey(TestFixtures.authProperties());

    static final User ADMIN = new User(7, "dev", "Admin", null, "admin");
    static final User USER = new User(8, "google", "Ali", "ali@example.com", "user");

    JwtTokenIssuer tokens(SecretKey signingKey, Clock clock) {
        return new JwtTokenIssuer(config.jwtEncoder(signingKey), TestFixtures.authProperties(), clock);
    }

    @Test
    void issuedTokenCarriesUserIdAndRoles() {
        TokenIssuer.IssuedToken token = tokens(key, Clock.systemUTC()).issue(ADMIN);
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
        SecretKey other = config.jwtSigningKey(TestFixtures.authProperties("another-secret-0123456789abcdef-xyz!"));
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
        assertThatThrownBy(() -> config.jwtSigningKey(TestFixtures.authProperties(null)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> config.jwtSigningKey(TestFixtures.authProperties("too-short")))
                .isInstanceOf(IllegalStateException.class);
    }
}
