package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** Deleting your own account (Google Play requires it), and the public pages that explain it. */
@SuppressWarnings({"rawtypes", "unchecked"})
class AccountIT extends IntegrationTest {

    @Test
    void deletingMyAccountRemovesMeAndMySuggestionsButKeepsAcceptedClips() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        long accepted = submit(user, youtube(newVideoId()), bab);
        long waiting = submit(user, youtube(newVideoId()), bab);
        Res accept = post("/api/v1/admin/submissions/" + accepted + "/accept", Map.of("title", "Kept clip", "length", "long"), admin);
        assertThat(accept.status()).isEqualTo(200);
        long clipId = ((Number) accept.get("clipId")).longValue();
        long userId = ((Number) get("/api/v1/me", user).get("id")).longValue();

        assertThat(delete("/api/v1/me", user).status()).isEqualTo(204);

        assertThat(get("/api/v1/me", user).status()).isEqualTo(401);
        assertThat(post("/api/v1/submissions", Map.of("url", youtube(newVideoId()), "babId", bab,
                "reason", "This clip explains the topic clearly."), user).status()).isEqualTo(401);
        assertThat(count("SELECT count(*) FROM users WHERE id = :id", userId)).isZero();
        assertThat(count("SELECT count(*) FROM submissions WHERE user_id = :id", userId)).isZero();
        assertThat(count("SELECT count(*) FROM submissions WHERE id = :id", waiting)).isZero();
        assertThat(get("/api/v1/clips/" + clipId).status()).isEqualTo(200);  // the content stays
        // The token died with the account, so even repeating the delete is 401 (roles are checked in the
        // database on every call since audit P1-1). The app treats this as "already deleted".
        assertThat(delete("/api/v1/me", user).status()).isEqualTo(401);
    }

    @Test
    void deletingNeedsASignIn() {
        assertThat(delete("/api/v1/me", null).status()).isEqualTo(401);
    }

    @Test
    void privacyAndDeletionPagesArePublicHtml() {
        for (String path : new String[] {"/privacy", "/delete-account"}) {
            ResponseEntity<String> page = http.get().uri(path).accept(MediaType.TEXT_HTML).retrieve().toEntity(String.class);
            assertThat(page.getStatusCode().value()).isEqualTo(200);
            assertThat(page.getHeaders().getContentType().isCompatibleWith(MediaType.TEXT_HTML)).isTrue();
            assertThat(page.getBody()).contains("سُبُل").doesNotContain("{{email}}").doesNotContain("mailto:");
        }
    }

    private long count(String sql, long id) {
        return jdbc.sql(sql).param("id", id).query(Long.class).single();
    }
}
