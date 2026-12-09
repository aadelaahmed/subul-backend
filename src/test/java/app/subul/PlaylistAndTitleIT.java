package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * NEXT-TASKS N17: a playlist link is a whole playlist (no times, long), and a suggestion may carry the user's title for
 * the clip, which the admin sees (and still has to give when accepting).
 */
@SuppressWarnings({"rawtypes", "unchecked"})
class PlaylistAndTitleIT extends IntegrationTest {

    static final String PLAYLIST = "https://www.youtube.com/playlist?list=PLOBi4uttOqkM";

    Map suggestion(long babId, String url, Integer start, Integer end, String title) {
        Map<String, Object> b = new HashMap<>();
        b.put("url", url);
        b.put("babId", babId);
        b.put("startSec", start);
        b.put("endSec", end);
        b.put("title", title);
        return b;
    }

    @Test
    void theUsersTitle_isKept_shownToTheAdmin_andChangedWithAnEdit() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String user = newUser();

        Res sent = post("/api/v1/submissions", suggestion(bab, youtube(newVideoId()), null, null, "  معنى التوبة  "), user);
        assertThat(sent.status()).as(sent.toString()).isEqualTo(201);
        assertThat(sent.map()).containsEntry("title", "معنى التوبة");
        long id = ((Number) sent.get("id")).longValue();

        Res page = get("/api/v1/admin/submissions/" + id, admin);
        assertThat((Map) page.get("submission")).containsEntry("title", "معنى التوبة");

        Res edited = put("/api/v1/me/submissions/" + id, suggestion(bab, youtube(newVideoId()), null, null, " "), user);
        assertThat(edited.status()).as(edited.toString()).isEqualTo(200);
        assertThat(edited.map()).containsEntry("title", null);  // blank: none

        Map tooLong = suggestion(bab, youtube(newVideoId()), null, null, "ب".repeat(201));
        assertThat(post("/api/v1/submissions", tooLong, user).status()).isEqualTo(400);

        // The admin still gives the title when accepting a new clip.
        Res noTitle = post("/api/v1/admin/submissions/" + id + "/accept", Map.of("length", "long"), admin);
        assertThat(noTitle.status()).isEqualTo(400);
    }

    @Test
    void aPlaylist_hasNoTimes_andIsLong() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String user = newUser();

        Res sent = post("/api/v1/submissions", suggestion(bab, PLAYLIST, 60, 300, null), user);
        assertThat(sent.status()).as(sent.toString()).isEqualTo(201);
        assertThat(sent.map()).containsEntry("startSec", null).containsEntry("endSec", null).containsEntry("length", "long");

        Res clip = post("/api/v1/admin/clips", Map.of("url", PLAYLIST + "&si=x", "startSec", 90, "endSec", 600,
                "title", "قائمة", "babIds", List.of(bab)), admin);
        assertThat(clip.status()).as(clip.toString()).isEqualTo(201);
        Map c = (Map) clip.get("clip");
        assertThat(c).containsEntry("startSec", 0).containsEntry("endSec", null).containsEntry("length", "long");
    }
}
