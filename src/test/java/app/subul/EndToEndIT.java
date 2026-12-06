package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * The whole story in one test, in the order it happens in real life: an admin prepares a bab, the app
 * reads it, a user suggests a clip, and the admin accepts it. The other *IT classes cover each step's
 * edge cases.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
class EndToEndIT extends IntegrationTest {

    @Test
    void fromEmptyBabToAcceptedSuggestion() {
        String admin = newAdmin();
        String user = newUser();
        String slug = unique("tawba");
        String video = newVideoId();

        // 1. Admin creates a bab (unpublished by default), fills it, then publishes it.
        long bab = post("/api/v1/admin/babs", Map.of("slug", slug, "name", "التوبة"), admin).id();
        assertThat(find(get("/api/v1/babs").list(), "slug", slug)).isNull();
        Res clip = post("/api/v1/admin/clips", Map.of("length", "long", "url", "https://youtu.be/" + video + "?si=share",
                "startSec", 2040, "endSec", 3130, "title", "إزاي تسيبها على ربنا", "babIds", List.of(bab)), admin);
        long clipId = ((Number) ((Map) clip.get("clip")).get("id")).longValue();
        put("/api/v1/admin/babs/" + bab, Map.of("slug", slug, "name", "التوبة", "sortOrder", 1, "published", true), admin);

        // 2. The app shows it.
        assertThat(find(get("/api/v1/babs").list(), "slug", slug).get("clipCount")).isEqualTo(1);
        Map first = (Map) ((List) get("/api/v1/babs/" + slug + "/clips").get("items")).get(0);
        assertThat(first.get("openUrl")).isEqualTo("https://www.youtube.com/watch?v=" + video + "&t=2040s");

        // 3. A user suggests the same video with another link form.
        long suggestion = post("/api/v1/submissions", Map.of("url", "https://www.youtube.com/watch?v=" + video + "&t=90",
                "babId", bab, "reason", "بيشرح التوبة بطريقة جميلة"), user).id();

        // 4. The admin sees it grouped with the clip that already exists, and attaches it.
        Map group = find(get("/api/v1/admin/submissions", admin).list(), "videoKey", "youtube:" + video);
        assertThat((List) group.get("existingClips")).hasSize(1);
        assertThat(post("/api/v1/admin/submissions/" + suggestion + "/accept", Map.of("existingClipId", clipId), admin)
                .get("status")).isEqualTo("accepted");

        // 5. The user sees the outcome.
        Map mine = (Map) ((List) get("/api/v1/me/submissions", user).get("items")).get(0);
        assertThat(mine.get("status")).isEqualTo("accepted");
        assertThat(((Number) mine.get("clipId")).longValue()).isEqualTo(clipId);
    }
}
