package app.subul.auth;

import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

import app.subul.common.ApiException;
import app.subul.config.AppProperties;

/**
 * Verifies the ID tokens the mobile app gets from "Sign in with Google" and "Sign in with Apple".
 * <p>
 * Checks the signature against the provider's public keys (JWKS), the issuer, the expiry, and that the
 * token was issued for one of OUR app ids (audience). Without the audience check, a token issued to
 * any other app could be replayed here.
 * <p>
 * These decoders are deliberately not Spring beans: the only {@code JwtDecoder} bean is the one for our
 * own tokens, used by the resource server.
 */
@Component
public class IdTokenVerifier {

    static final String GOOGLE_JWKS = "https://www.googleapis.com/oauth2/v3/certs";
    static final String APPLE_JWKS = "https://appleid.apple.com/auth/keys";
    static final Set<String> GOOGLE_ISSUERS = Set.of("https://accounts.google.com", "accounts.google.com");
    static final Set<String> APPLE_ISSUERS = Set.of("https://appleid.apple.com");

    private final JwtDecoder google;
    private final JwtDecoder apple;

    public IdTokenVerifier(AppProperties props) {
        this.google = decoder(GOOGLE_JWKS, GOOGLE_ISSUERS, props.auth().googleClientIds());
        this.apple = decoder(APPLE_JWKS, APPLE_ISSUERS, props.auth().appleAudiences());
    }

    /** The parts of a verified ID token we keep. {@code email} is null unless the provider verified it. */
    public record Identity(String subject, String email, String name) {
    }

    public Identity verifyGoogle(String idToken) {
        return verify(google, idToken, "Google");
    }

    public Identity verifyApple(String idToken) {
        return verify(apple, idToken, "Apple");
    }

    private static Identity verify(JwtDecoder decoder, String idToken, String provider) {
        if (decoder == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, provider + " sign-in is not configured on this server");
        }
        Jwt jwt;
        try {
            jwt = decoder.decode(idToken);
        } catch (JwtException e) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid " + provider + " ID token");
        }
        return identityOf(jwt);
    }

    /** Accepts a token only if its issuer is one of {@code issuers} and its audience includes one of ours. */
    static OAuth2TokenValidator<Jwt> issuerAndAudience(Set<String> issuers, List<String> allowedAudiences) {
        return jwt -> {
            String iss = jwt.getClaimAsString("iss");
            if (iss == null || !issuers.contains(iss)) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Unexpected issuer", null));
            }
            List<String> aud = jwt.getAudience();
            if (aud == null || aud.stream().noneMatch(allowedAudiences::contains)) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Token not issued for this app", null));
            }
            return OAuth2TokenValidatorResult.success();
        };
    }

    /** Reads the identity from an already verified token. Email only counts when the provider verified it. */
    static Identity identityOf(Jwt jwt) {
        boolean emailVerified = "true".equalsIgnoreCase(String.valueOf(jwt.getClaims().get("email_verified")));
        String email = emailVerified ? jwt.getClaimAsString("email") : null;
        return new Identity(jwt.getSubject(), email, jwt.getClaimAsString("name"));
    }

    private static JwtDecoder decoder(String jwksUri, Set<String> issuers, List<String> audiences) {
        List<String> allowed = audiences == null ? List.of()
                : audiences.stream().filter(a -> a != null && !a.isBlank()).map(String::strip).toList();
        if (allowed.isEmpty()) {
            return null;  // provider not configured; sign-in with it is refused with 503
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwksUri).build();
        OAuth2TokenValidator<Jwt> issuerAndAudience = issuerAndAudience(issuers, allowed);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(new JwtTimestampValidator(), issuerAndAudience));
        return decoder;
    }
}
