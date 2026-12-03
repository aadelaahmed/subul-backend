package app.subul.auth;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import app.subul.auth.UserRepository.UserRow;
import app.subul.config.AppProperties;

/** Issues the JWTs the app sends back as {@code Authorization: Bearer ...}. */
@Service
public class TokenService {

    static final String ISSUER = "subul";
    static final String ROLES_CLAIM = "roles";

    private final JwtEncoder encoder;
    private final AppProperties.Auth config;
    private final Clock clock;

    public TokenService(JwtEncoder encoder, AppProperties props, Clock clock) {
        this.encoder = encoder;
        this.config = props.auth();
        this.clock = clock;
    }

    public record IssuedToken(String accessToken, Instant expiresAt) {
    }

    public IssuedToken issue(UserRow user) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(config.tokenTtl());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(Long.toString(user.id()))
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(ROLES_CLAIM, user.isAdmin() ? List.of("USER", "ADMIN") : List.of("USER"))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedToken(token, expiresAt);
    }
}
