package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** Who can call what, and what happens with missing, bad or stale tokens. */
class SecurityIT extends IntegrationTest {

    @ParameterizedTest
    @CsvSource({
            "GET, /api/v1/me",
            "GET, /api/v1/me/submissions",
            "DELETE, /api/v1/me",
            "POST, /api/v1/submissions",
            "GET, /api/v1/admin/babs",
            "POST, /api/v1/admin/clips",
            "POST, /api/v1/admin/videos/resolve",
            "PUT, /api/v1/admin/clips/1/published",
            "GET, /api/v1/admin/submissions",
            "GET, /api/v1/admin/submissions/count"})
    void signedInEndpointsNeedAToken(String method, String path) {
        assertThat(call(method, path, method.equals("POST") ? Map.of() : null, null).status()).isEqualTo(401);
    }

    @ParameterizedTest
    @CsvSource({
            "GET, /api/v1/admin/babs",
            "GET, /api/v1/admin/babs/1",
            "GET, /api/v1/admin/babs/1/clips",
            "POST, /api/v1/admin/babs",
            "PUT, /api/v1/admin/babs/1",
            "DELETE, /api/v1/admin/babs/1",
            "PUT, /api/v1/admin/babs/1/clips/order",
            "POST, /api/v1/admin/sources",
            "PUT, /api/v1/admin/sources/1",
            "DELETE, /api/v1/admin/sources/1",
            "GET, /api/v1/admin/clips/1",
            "POST, /api/v1/admin/clips",
            "PUT, /api/v1/admin/clips/1",
            "PUT, /api/v1/admin/clips/1/published",
            "DELETE, /api/v1/admin/clips/1",
            "POST, /api/v1/admin/videos/resolve",
            "GET, /api/v1/admin/submissions",
            "GET, /api/v1/admin/submissions/count",
            "POST, /api/v1/admin/submissions/1/accept",
            "POST, /api/v1/admin/submissions/1/reject"})
    void normalUsersCannotUseAdminEndpoints(String method, String path) {
        String user = newUser();
        Object body = method.equals("GET") || method.equals("DELETE") ? null : Map.of();
        assertThat(call(method, path, body, user).status()).isEqualTo(403);
    }

    @Test
    void meReturnsTheSignedInUser() {
        String name = unique("Me");
        Res me = get("/api/v1/me", login(name, false));
        assertThat(me.status()).isEqualTo(200);
        assertThat(me.get("displayName")).isEqualTo(name);
        assertThat(me.get("role")).isEqualTo("user");
    }

    @Test
    void signingInAgainNeverDemotesAnAdmin() {
        String name = unique("Boss");
        login(name, true);
        String again = login(name, false);
        assertThat(get("/api/v1/me", again).get("role")).isEqualTo("admin");
        assertThat(get("/api/v1/admin/babs", again).status()).isEqualTo(200);
    }

    @Test
    void garbageOrForeignTokensAreRejected() {
        assertThat(get("/api/v1/me", "garbage").status()).isEqualTo(401);
        assertThat(get("/api/v1/me", tokenSignedWith("some-other-secret-0123456789abcdef", "subul")).status()).isEqualTo(401);
        assertThat(get("/api/v1/me", tokenSignedWith("integration-test-secret-0123456789abcdef", "evil")).status()).isEqualTo(401);
    }

    @Test
    void aStaleTokenDoesNotBreakPublicReadsOrSignIn() {
        assertThat(get("/api/v1/babs", "garbage").status()).isEqualTo(200);
        assertThat(get("/api/v1/sources", "garbage").status()).isEqualTo(200);
        assertThat(get("/api/v1/reminders", "garbage").status()).isEqualTo(200);
        assertThat(get("/api/v1/reminders").status()).isEqualTo(200);
        assertThat(post("/api/v1/auth/dev", Map.of("name", unique("again"), "admin", false), "garbage").status())
                .isEqualTo(200);
    }

    @Test
    void tokenOfADeletedUserNoLongerWorksForThatUser() {
        String name = unique("Gone");
        String token = login(name, false);
        jdbc.sql("DELETE FROM users WHERE provider = 'dev' AND provider_sub = :sub")
                .param("sub", name.toLowerCase()).update();

        assertThat(get("/api/v1/me", token).status()).isEqualTo(401);
        String admin = newAdmin();
        long bab = newBab(admin, true);
        Res submit = post("/api/v1/submissions", Map.of("url", youtube(newVideoId()), "babId", bab,
                "reason", "A good reason for this clip."), token);
        assertThat(submit.status()).isEqualTo(401);
    }

    @Test
    void googleAndAppleAreOffUntilConfigured() {
        assertThat(post("/api/v1/auth/google", Map.of("idToken", "x"), null).status()).isEqualTo(503);
        assertThat(post("/api/v1/auth/apple", Map.of("idToken", "x"), null).status()).isEqualTo(503);
        assertThat(post("/api/v1/auth/google", Map.of(), null).status()).isEqualTo(400);
    }

    @Test
    void signInIsLimitedPerClientAddressAndAnswers429WithRetryAfter() {
        clientAddress = "203.0.113.77";
        int allowed = 0;
        ResponseEntity<String> refused = null;
        for (int i = 0; i < 30 && refused == null; i++) {
            ResponseEntity<String> r = http.post().uri("/api/v1/auth/google")
                    .header("CF-Connecting-IP", clientAddress)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("idToken", "x"))
                    .retrieve()
                    .onStatus(status -> true, (request, res) -> { })
                    .toEntity(String.class);
            if (r.getStatusCode().value() == 429) {
                refused = r;
            } else {
                assertThat(r.getStatusCode().value()).isEqualTo(503);  // reached the controller: Google is off here
                allowed++;
            }
        }

        // 20 at once (the default burst); a slow machine may earn one or two more while the loop runs.
        assertThat(allowed).isBetween(20, 25);
        assertThat(refused).isNotNull();
        assertThat(refused.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).matches("[1-9][0-9]*");
        assertThat(refused.getHeaders().getContentType().toString()).startsWith("application/problem+json");
        assertThat(refused.getBody()).contains("Too many sign-in attempts");

        // The rest of the API, and other addresses, are not affected.
        assertThat(get("/api/v1/babs").status()).isEqualTo(200);
        clientAddress = "203.0.113.78";
        assertThat(post("/api/v1/auth/google", Map.of("idToken", "x"), null).status()).isEqualTo(503);
    }

    @Test
    void healthIsPublic() {
        assertThat(get("/actuator/health").status()).isEqualTo(200);
    }

    @Test
    void apiDocsAreOffUnlessEnabled() {
        // They list every admin endpoint; SUBUL_API_DOCS_ENABLED / the dev profile turn them on (audit P2-2).
        assertThat(get("/v3/api-docs").status()).isEqualTo(404);
        assertThat(get("/swagger-ui.html").status()).isEqualTo(404);
    }

    // ---------- Roles come from the database, not the token (audit P1-1) ----------

    @Test
    void aDemotedAdminLosesAdminAccessAtOnce() {
        String name = unique("Demoted");
        String token = login(name, true);
        assertThat(get("/api/v1/admin/babs", token).status()).isEqualTo(200);

        setRole(name, "user");

        assertThat(get("/api/v1/admin/babs", token).status()).isEqualTo(403);
        assertThat(post("/api/v1/admin/babs", Map.of("slug", unique("x").toLowerCase(), "name", "X"), token).status())
                .isEqualTo(403);
        assertThat(get("/api/v1/me", token).get("role")).isEqualTo("user");
    }

    @Test
    void aPromotedUserGetsAdminAccessWithoutSigningInAgain() {
        String name = unique("Promoted");
        String token = login(name, false);
        assertThat(get("/api/v1/admin/babs", token).status()).isEqualTo(403);

        setRole(name, "admin");

        assertThat(get("/api/v1/admin/babs", token).status()).isEqualTo(200);
    }

    @Test
    void aDeletedAdminsTokenIsRejectedEverywhere() {
        String name = unique("GoneAdmin");
        String token = login(name, true);
        jdbc.sql("DELETE FROM users WHERE provider = 'dev' AND provider_sub = :sub")
                .param("sub", name.toLowerCase()).update();

        assertThat(get("/api/v1/admin/babs", token).status()).isEqualTo(401);
        assertThat(get("/api/v1/admin/submissions", token).status()).isEqualTo(401);
        assertThat(get("/api/v1/me/submissions", token).status()).isEqualTo(401);
        assertThat(get("/api/v1/babs", token).status()).isEqualTo(200); // public reads ignore the token
    }

    @Test
    void aValidTokenClaimingAdminForANormalUserIsNotEnough() {
        // Even with the signing secret, writing "ADMIN" into the token does not make a user an admin.
        String user = newUser();
        long userId = ((Number) get("/api/v1/me", user).get("id")).longValue();
        String forged = tokenSignedWith("integration-test-secret-0123456789abcdef", "subul", String.valueOf(userId));
        assertThat(get("/api/v1/me", forged).status()).isEqualTo(200);
        assertThat(get("/api/v1/admin/babs", forged).status()).isEqualTo(403);
    }

    private void setRole(String devName, String role) {
        int updated = jdbc.sql("UPDATE users SET role = :role WHERE provider = 'dev' AND provider_sub = :sub")
                .param("role", role).param("sub", devName.toLowerCase()).update();
        assertThat(updated).isEqualTo(1);
    }

    @Test
    void devLoginValidatesItsBody() {
        assertThat(post("/api/v1/auth/dev", Map.of("name", " "), null).status()).isEqualTo(400);
        assertThat(post("/api/v1/auth/dev", List.of(), null).status()).isEqualTo(400);
    }

    @Test
    void browsersFromAllowedOriginsPassThePreflight() {
        // Public read, signed-in write and admin write: a web client needs all three.
        for (String[] c : new String[][] {{"/api/v1/babs", "GET"}, {"/api/v1/submissions", "POST"},
                {"/api/v1/admin/clips/1", "PUT"}}) {
            Map<String, Object> res = preflight(c[0], "http://localhost:5173", c[1]);
            assertThat(res.get("status")).as(c[0]).isEqualTo(200);
            assertThat(res.get("allowOrigin")).as(c[0]).isEqualTo("http://localhost:5173");
        }
    }

    @Test
    void browsersFromOtherOriginsAreRefused() {
        Map<String, Object> res = preflight("/api/v1/babs", "https://evil.example", "GET");
        assertThat(res.get("status")).isEqualTo(403);
        assertThat(res.get("allowOrigin")).isEqualTo("");
    }

    private static String tokenSignedWith(String secret, String issuer) {
        return tokenSignedWith(secret, issuer, "1");
    }

    private static String tokenSignedWith(String secret, String issuer, String subject) {
        var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(key));
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(issuer).subject(subject)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600))
                .claim("roles", List.of("USER", "ADMIN")).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
