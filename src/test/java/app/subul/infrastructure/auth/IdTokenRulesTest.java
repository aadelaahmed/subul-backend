package app.subul.infrastructure.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;

import app.subul.TestFixtures;
import app.subul.application.account.IdentityVerifier;
import app.subul.domain.DomainException.Reason;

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

        assertThat(IdTokenVerifier.identityOf(verified)).isEqualTo(new IdentityVerifier.Identity("provider-user-1", "a@b.com", "Ali"));
        assertThat(IdTokenVerifier.identityOf(appleStyle).email()).isEqualTo("a@b.com");
        assertThat(IdTokenVerifier.identityOf(unverified).email()).isNull();
        assertThat(IdTokenVerifier.identityOf(unknown).email()).isNull();
    }

    @Test
    void providerWithoutConfiguredAppIdsIsSwitchedOff() {
        IdTokenVerifier verifier = new IdTokenVerifier(TestFixtures.authProperties());
        TestFixtures.assertDomainError(() -> verifier.verifyGoogle("anything"), Reason.UNAVAILABLE);
        TestFixtures.assertDomainError(() -> verifier.verifyApple("anything"), Reason.UNAVAILABLE);
    }

    @Test
    void malformedTokenIsUnauthorized() {
        AuthProperties props = new AuthProperties(TestFixtures.SECRET, java.time.Duration.ofDays(1), OUR_APPS, OUR_APPS);
        IdTokenVerifier verifier = new IdTokenVerifier(props);
        // Parsing fails before any key download, so this needs no network.
        TestFixtures.assertDomainError(() -> verifier.verifyGoogle("not-a-jwt"), Reason.UNAUTHENTICATED);
        TestFixtures.assertDomainError(() -> verifier.verifyApple("not-a-jwt"), Reason.UNAUTHENTICATED);
    }

    @Test
    void issuerSetsAreExact() {
        assertThat(IdTokenVerifier.GOOGLE_ISSUERS).isEqualTo(Set.of("https://accounts.google.com", "accounts.google.com"));
        assertThat(IdTokenVerifier.APPLE_ISSUERS).isEqualTo(Set.of("https://appleid.apple.com"));
    }
}
