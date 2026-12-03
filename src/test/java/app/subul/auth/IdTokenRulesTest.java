package app.subul.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;

import app.subul.TestFixtures;
import app.subul.config.AppProperties;

/** The checks applied to Google and Apple ID tokens after their signature is verified. */
class IdTokenRulesTest {

    static final List<String> OUR_APPS = List.of("android-client-id", "ios-client-id");
    final OAuth2TokenValidator<Jwt> google = IdTokenVerifier.issuerAndAudience(IdTokenVerifier.GOOGLE_ISSUERS, OUR_APPS);
    final OAuth2TokenValidator<Jwt> apple = IdTokenVerifier.issuerAndAudience(IdTokenVerifier.APPLE_ISSUERS, OUR_APPS);

    static Jwt token(String issuer, List<String> audience, Map<String, Object> claims) {
        Jwt.Builder b = Jwt.withTokenValue("token").header("alg", "RS256").subject("provider-user-1")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600));
        if (issuer != null) {
            b.issuer(issuer);
        }
        if (audience != null) {
            b.audience(audience);
        }
        claims.forEach(b::claim);
        return b.build();
    }

    @Test
    void acceptsBothGoogleIssuerForms() {
        assertThat(google.validate(token("https://accounts.google.com", List.of("ios-client-id"), Map.of())).hasErrors()).isFalse();
        assertThat(google.validate(token("accounts.google.com", List.of("android-client-id"), Map.of())).hasErrors()).isFalse();
    }

    @Test
    void acceptsAppleIssuer() {
        assertThat(apple.validate(token("https://appleid.apple.com", List.of("ios-client-id"), Map.of())).hasErrors()).isFalse();
    }

    @Test
    void rejectsWrongIssuer() {
        assertThat(google.validate(token("https://appleid.apple.com", OUR_APPS, Map.of())).hasErrors()).isTrue();
        assertThat(apple.validate(token("https://accounts.google.com", OUR_APPS, Map.of())).hasErrors()).isTrue();
        assertThat(google.validate(token(null, OUR_APPS, Map.of())).hasErrors()).isTrue();
    }

    @Test
    void rejectsTokenIssuedToAnotherApp() {
        assertThat(google.validate(token("https://accounts.google.com", List.of("someone-elses-app"), Map.of())).hasErrors()).isTrue();
        assertThat(google.validate(token("https://accounts.google.com", null, Map.of())).hasErrors()).isTrue();
    }

    @Test
    void acceptsWhenOneOfSeveralAudiencesIsOurs() {
        assertThat(google.validate(token("https://accounts.google.com", List.of("other", "ios-client-id"), Map.of())).hasErrors()).isFalse();
    }

    @Test
    void emailCountsOnlyWhenVerified() {
        Jwt verified = token("x", null, Map.of("email", "a@b.com", "email_verified", true, "name", "Ali"));
        Jwt appleStyle = token("x", null, Map.of("email", "a@b.com", "email_verified", "true"));
        Jwt unverified = token("x", null, Map.of("email", "a@b.com", "email_verified", false));
        Jwt unknown = token("x", null, Map.of("email", "a@b.com"));

        assertThat(IdTokenVerifier.identityOf(verified)).isEqualTo(new IdTokenVerifier.Identity("provider-user-1", "a@b.com", "Ali"));
        assertThat(IdTokenVerifier.identityOf(appleStyle).email()).isEqualTo("a@b.com");
        assertThat(IdTokenVerifier.identityOf(unverified).email()).isNull();
        assertThat(IdTokenVerifier.identityOf(unknown).email()).isNull();
    }

    @Test
    void providerWithoutConfiguredAppIdsIsSwitchedOff() {
        IdTokenVerifier verifier = new IdTokenVerifier(TestFixtures.props());
        TestFixtures.assertApiError(() -> verifier.verifyGoogle("anything"), HttpStatus.SERVICE_UNAVAILABLE);
        TestFixtures.assertApiError(() -> verifier.verifyApple("anything"), HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void malformedTokenIsUnauthorized() {
        AppProperties props = new AppProperties(
                new AppProperties.Auth(TestFixtures.SECRET, java.time.Duration.ofDays(1), OUR_APPS, OUR_APPS, List.of(), false),
                TestFixtures.props().submissions(), TestFixtures.props().youtube(), TestFixtures.props().videos());
        IdTokenVerifier verifier = new IdTokenVerifier(props);
        // Parsing fails before any key download, so this needs no network.
        TestFixtures.assertApiError(() -> verifier.verifyGoogle("not-a-jwt"), HttpStatus.UNAUTHORIZED);
        TestFixtures.assertApiError(() -> verifier.verifyApple("not-a-jwt"), HttpStatus.UNAUTHORIZED);
    }

    @Test
    void issuerSetsAreExact() {
        assertThat(IdTokenVerifier.GOOGLE_ISSUERS).isEqualTo(Set.of("https://accounts.google.com", "accounts.google.com"));
        assertThat(IdTokenVerifier.APPLE_ISSUERS).isEqualTo(Set.of("https://appleid.apple.com"));
    }
}
