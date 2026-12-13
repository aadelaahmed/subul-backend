package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * The web app served by the server (NEXT-TASKS N25). The tests use a stand-in build ({@code src/test/resources/static/app}):
 * the real one is copied in by subul-app's build-web script.
 */
class WebAppIT extends IntegrationTest {

    private ResponseEntity<String> fetch(String path) {
        return http.get().uri(path).retrieve().onStatus(status -> true, (request, response) -> { }).toEntity(String.class);
    }

    @Test
    void thePageIsPublicHtmlAndNeverCached() {
        ResponseEntity<String> page = fetch("/app/");
        assertThat(page.getStatusCode().value()).isEqualTo(200);
        assertThat(page.getHeaders().getContentType().isCompatibleWith(MediaType.TEXT_HTML)).isTrue();
        assertThat(page.getHeaders().getCacheControl()).contains("no-cache");
        assertThat(page.getBody()).contains("<base href=\"/app/\">").contains("main.dart.js");
    }

    @Test
    void itsFilesArePublicToo() {
        ResponseEntity<String> script = fetch("/app/main.dart.js");
        assertThat(script.getStatusCode().value()).isEqualTo(200);
        assertThat(script.getBody()).contains("stand-in");
    }

    @Test
    void appAndAdminLeadToThePage() {
        for (String path : new String[] {"/app", "/admin"}) {
            ResponseEntity<String> answer = fetch(path);
            assertThat(answer.getStatusCode().value()).as(path).isEqualTo(302);
            assertThat(answer.getHeaders().getFirst(HttpHeaders.LOCATION)).as(path).isEqualTo("/app/");
        }
    }

    @Test
    void theApiStillNeedsItsSignIns() {
        // Opening /app/** must not open anything else: an admin path stays closed.
        assertThat(get("/api/v1/admin/babs").status()).isEqualTo(401);
        assertThat(fetch("/apps").getStatusCode().value()).isEqualTo(401);
    }
}
