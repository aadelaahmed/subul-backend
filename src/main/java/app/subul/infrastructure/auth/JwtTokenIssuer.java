package app.subul.infrastructure.auth;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import app.subul.application.account.TokenIssuer;
import app.subul.domain.account.User;

/** Issues the JWTs the app sends back as {@code Authorization: Bearer ...}. */
@Service
public class JwtTokenIssuer implements TokenIssuer {

    static final String ISSUER = "subul";
    static final String ROLES_CLAIM = "roles";

    private final JwtEncoder encoder;
    private final AuthProperties config;
    private final Clock clock;

    public JwtTokenIssuer(JwtEncoder encoder, AuthProperties config, Clock clock) {
        this.encoder = encoder;
        this.config = config;
        this.clock = clock;
    }

    @Override
    public IssuedToken issue(User user) {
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
