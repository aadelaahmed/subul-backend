package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Short or long: chosen when suggesting, changed by admins, and used to filter a bab's clips. */
@SuppressWarnings({"rawtypes", "unchecked"})
class ClipLengthIT extends IntegrationTest {

    static final String REASON = "This clip explains the topic clearly.";

    private long clip(String admin, String url, Integer endSec, String length, long bab) {
        Map<String, Object> body = new HashMap<>(Map.of("url", url, "title", "Clip", "babIds", List.of(bab)));
        if (endSec != null) {
            body.put("endSec", endSec);
        }
        if (length != null) {
            body.put("length", length);
        }
        Res r = post("/api/v1/admin/clips", body, admin);
        assertThat(r.status()).as(r.toString()).isEqualTo(201);
        return ((Number) ((Map) r.get("clip")).get("id")).longValue();
    }

    private String lengthOf(long clipId) {
        return (String) get("/api/v1/clips/" + clipId).get("length");
    }

    @Test
    void anAdminClipIsGuessedUnlessTheAdminChooses() {
        String admin = newAdmin();
        long bab = newBab(admin, true);

        assertThat(lengthOf(clip(admin, youtube(newVideoId()), null, null, bab))).isEqualTo("long");
        assertThat(lengthOf(clip(admin, youtube(newVideoId()), 90, null, bab))).isEqualTo("short");
        assertThat(lengthOf(clip(admin, "https://www.youtube.com/shorts/" + newVideoId(), null, null, bab)))
                .isEqualTo("short");
        assertThat(lengthOf(clip(admin, youtube(newVideoId()), 90, "long", bab))).isEqualTo("long");
        assertFieldError(post("/api/v1/admin/clips", Map.of("url", youtube(newVideoId()), "title", "Clip",
                "length", "medium", "babIds", List.of(bab)), admin), "length");
    }

    @Test
    void theBabPageFiltersByLengthAndCountsEach() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long long1 = clip(admin, youtube(newVideoId()), null, "long", bab);
        long short1 = clip(admin, youtube(newVideoId()), null, "short", bab);
        long long2 = clip(admin, youtube(newVideoId()), null, "long", bab);
        long short2 = clip(admin, youtube(newVideoId()), null, "short", bab);
        String path = "/api/v1/babs/" + slugOf(bab) + "/clips";

        Res all = get(path);
        assertThat(ids((List) all.get("items"))).containsExactly(long1, short1, long2, short2);
        assertThat((Map) all.get("bab")).containsEntry("clipCount", 4).containsEntry("shortCount", 2)
                .containsEntry("longCount", 2);
        assertThat(ids((List) get(path + "?length=short").get("items"))).containsExactly(short1, short2);
        assertThat(ids((List) get(path + "?length=long").get("items"))).containsExactly(long1, long2);
        assertThat(find(get("/api/v1/babs").list(), "slug", slugOf(bab))).containsEntry("shortCount", 2);

        // Paging keeps the filter: one short clip per page.
        Res first = get(path + "?length=short&limit=1");
        assertThat(ids((List) first.get("items"))).containsExactly(short1);
        Res second = get(path + "?length=short&limit=1&cursor=" + first.get("nextCursor"));
        assertThat(ids((List) second.get("items"))).containsExactly(short2);

        assertFieldError(get(path + "?length=medium"), "length");
    }

    @Test
    void theAdminSwitchChangesOnlyTheLength() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long id = clip(admin, youtube(newVideoId()), null, "long", bab);

        Res r = put("/api/v1/admin/clips/" + id + "/length", Map.of("length", "short"), admin);

        assertThat(r.status()).isEqualTo(200);
        assertThat((Map) r.get("clip")).containsEntry("length", "short").containsEntry("title", "Clip");
        assertThat(lengthOf(id)).isEqualTo("short");
        assertFieldError(put("/api/v1/admin/clips/" + id + "/length", Map.of(), admin), "length");
        assertFieldError(put("/api/v1/admin/clips/" + id + "/length", Map.of("length", "x"), admin), "length");
        assertThat(put("/api/v1/admin/clips/999999999/length", Map.of("length", "long"), admin).status())
                .isEqualTo(404);
        assertThat(put("/api/v1/admin/clips/" + id + "/length", Map.of("length", "long"), newUser()).status())
                .isEqualTo(403);
    }

    @Test
    void editingAClipWithoutALengthKeepsIt() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long id = clip(admin, youtube(newVideoId()), null, "short", bab);

        put("/api/v1/admin/clips/" + id, Map.of("startSec", 0, "title", "Edited", "published", true,
                "babIds", List.of(bab)), admin);
        assertThat(lengthOf(id)).isEqualTo("short");

        put("/api/v1/admin/clips/" + id, Map.of("startSec", 0, "title", "Edited", "published", true,
                "length", "long", "babIds", List.of(bab)), admin);
        assertThat(lengthOf(id)).isEqualTo("long");
    }

    @Test
    void theUsersChoiceTravelsFromTheSuggestionToTheClip() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);

        Res sent = post("/api/v1/submissions", Map.of("url", youtube(newVideoId()), "babId", bab,
                "length", "short", "reason", REASON), user);
        assertThat(sent.status()).isEqualTo(201);
        assertThat(sent.map()).containsEntry("length", "short");
        assertThat((Map) ((List) get("/api/v1/me/submissions", user).get("items")).get(0))
                .containsEntry("length", "short");

        Res accepted = post("/api/v1/admin/submissions/" + sent.id() + "/accept", Map.of("title", "T"), admin);
        assertThat(lengthOf(((Number) accepted.get("clipId")).longValue())).isEqualTo("short");
    }

    @Test
    void theAdminCanCorrectTheLengthWhileAccepting() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        long id = submit(user, "https://www.youtube.com/shorts/" + newVideoId(), bab);

        Map item = null;
        for (Object group : get("/api/v1/admin/submissions", admin).list()) {
            for (Object i : (List) ((Map) group).get("items")) {
                if (((Number) ((Map) i).get("id")).longValue() == id) {
                    item = (Map) i;
                }
            }
        }
        assertThat(item).isNotNull();
        assertThat(item).containsEntry("length", "short");  // guessed: the app did not send one

        Res accepted = post("/api/v1/admin/submissions/" + id + "/accept",
                Map.of("title", "T", "length", "long"), admin);
        assertThat(lengthOf(((Number) accepted.get("clipId")).longValue())).isEqualTo("long");
    }

    @Test
    void aSuggestionWithABadLengthIsRefused() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        assertFieldError(post("/api/v1/submissions", Map.of("url", youtube(newVideoId()), "babId", bab,
                "length", "medium", "reason", REASON), user), "length");
    }
}
