package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Short, medium or long: computed from the times or the link, picked by the admin when it can't be, and used to filter a bab's clips. */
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
    void theMinutesForEachKindArePublicSettings() {
        Res r = get("/api/v1/clip-lengths", "not-a-valid-token");  // public: a stale token must not matter
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.map()).containsEntry("shortUnderMinutes", 8).containsEntry("longOverMinutes", 45);
    }

    @Test
    void aNewClipsLengthIsComputedFromItsTimes_orPickedWhenItCantBe() {
        String admin = newAdmin();
        long bab = newBab(admin, true);

        // The tests run without a YouTube key, so only the end time or the link can tell.
        assertThat(lengthOf(clip(admin, youtube(newVideoId()), 90, null, bab))).isEqualTo("short");
        assertThat(lengthOf(clip(admin, youtube(newVideoId()), 20 * 60, null, bab))).isEqualTo("medium");
        assertThat(lengthOf(clip(admin, youtube(newVideoId()), 2 * 3600, null, bab))).isEqualTo("long");
        assertThat(lengthOf(clip(admin, "https://www.youtube.com/shorts/" + newVideoId(), null, null, bab)))
                .isEqualTo("short");
        // The admin's pick wins.
        assertThat(lengthOf(clip(admin, youtube(newVideoId()), 90, "long", bab))).isEqualTo("long");
        // No end time and no length from the site: the admin must pick.
        assertFieldError(post("/api/v1/admin/clips", Map.of("url", youtube(newVideoId()), "title", "Clip",
                "babIds", List.of(bab)), admin), "length");
        String video = newVideoId();
        assertFieldError(post("/api/v1/admin/clips", Map.of("url", youtube(video), "title", "Clip",
                "length", "tiny", "babIds", List.of(bab)), admin), "length");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM videos WHERE external_id = :id").param("id", video)
                .query(Integer.class).single()).as("a bad value leaves no video behind").isZero();
    }

    @Test
    void theBabPageFiltersByLengthAndCountsEach() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long long1 = clip(admin, youtube(newVideoId()), null, "long", bab);
        long short1 = clip(admin, youtube(newVideoId()), null, "short", bab);
        long medium1 = clip(admin, youtube(newVideoId()), null, "medium", bab);
        long long2 = clip(admin, youtube(newVideoId()), null, "long", bab);
        long short2 = clip(admin, youtube(newVideoId()), null, "short", bab);
        String path = "/api/v1/babs/" + slugOf(bab) + "/clips";

        Res all = get(path);
        assertThat(ids((List) all.get("items"))).containsExactly(long1, short1, medium1, long2, short2);
        assertThat((Map) all.get("bab")).containsEntry("clipCount", 5).containsEntry("shortCount", 2)
                .containsEntry("mediumCount", 1).containsEntry("longCount", 2);
        assertThat(ids((List) get(path + "?length=short").get("items"))).containsExactly(short1, short2);
        assertThat(ids((List) get(path + "?length=medium").get("items"))).containsExactly(medium1);
        assertThat(ids((List) get(path + "?length=long").get("items"))).containsExactly(long1, long2);
        assertThat(find(get("/api/v1/babs").list(), "slug", slugOf(bab))).containsEntry("shortCount", 2);

        // Paging keeps the filter: one short clip per page.
        Res first = get(path + "?length=short&limit=1");
        assertThat(ids((List) first.get("items"))).containsExactly(short1);
        Res second = get(path + "?length=short&limit=1&cursor=" + first.get("nextCursor"));
        assertThat(ids((List) second.get("items"))).containsExactly(short2);

        assertFieldError(get(path + "?length=tiny"), "length");
    }

    @Test
    void theAdminSwitchChangesOnlyTheLength() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long id = clip(admin, youtube(newVideoId()), null, "long", bab);

        Res r = put("/api/v1/admin/clips/" + id + "/length", Map.of("length", "medium"), admin);

        assertThat(r.status()).isEqualTo(200);
        assertThat((Map) r.get("clip")).containsEntry("length", "medium").containsEntry("title", "Clip");
        assertThat(lengthOf(id)).isEqualTo("medium");
        assertFieldError(put("/api/v1/admin/clips/" + id + "/length", Map.of(), admin), "length");
        assertFieldError(put("/api/v1/admin/clips/" + id + "/length", Map.of("length", "x"), admin), "length");
        assertThat(put("/api/v1/admin/clips/999999999/length", Map.of("length", "long"), admin).status())
                .isEqualTo(404);
        assertThat(put("/api/v1/admin/clips/" + id + "/length", Map.of("length", "long"), newUser()).status())
                .isEqualTo(403);
    }

    @Test
    void newTimesRecomputeTheLength_unlessTheAdminPickedIt() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long id = clip(admin, youtube(newVideoId()), 90, null, bab);
        assertThat(lengthOf(id)).isEqualTo("short");

        put("/api/v1/admin/clips/" + id, Map.of("startSec", 0, "endSec", 3600, "title", "Edited",
                "published", true, "babIds", List.of(bab)), admin);
        assertThat(lengthOf(id)).isEqualTo("long");

        // Picked by hand: it stays when the times change again.
        put("/api/v1/admin/clips/" + id + "/length", Map.of("length", "medium"), admin);
        put("/api/v1/admin/clips/" + id, Map.of("startSec", 0, "endSec", 60, "title", "Edited",
                "published", true, "length", "medium", "babIds", List.of(bab)), admin);
        assertThat(lengthOf(id)).isEqualTo("medium");
    }

    @Test
    void theUserSendsNoLength_theServerComputesIt() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);

        // An older app that still sends one: ignored.
        Res sent = post("/api/v1/submissions", Map.of("url", youtube(newVideoId()), "babId", bab, "endSec", 120,
                "length", "long", "reason", REASON), user);
        assertThat(sent.status()).isEqualTo(201);
        assertThat(sent.map()).containsEntry("length", "short");
        assertThat((Map) ((List) get("/api/v1/me/submissions", user).get("items")).get(0))
                .containsEntry("length", "short");

        Res accepted = post("/api/v1/admin/submissions/" + sent.id() + "/accept", Map.of("title", "T"), admin);
        assertThat(lengthOf(((Number) accepted.get("clipId")).longValue())).isEqualTo("short");
    }

    @Test
    void anUnknownLengthIsPickedByTheAdminWhileAccepting() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        long id = post("/api/v1/submissions", Map.of("url", youtube(newVideoId()), "babId", bab,
                "reason", REASON), user).id();

        Map item = null;
        for (Object group : get("/api/v1/admin/submissions", admin).list()) {
            for (Object i : (List) ((Map) group).get("items")) {
                if (((Number) ((Map) i).get("id")).longValue() == id) {
                    item = (Map) i;
                }
            }
        }
        assertThat(item).isNotNull();
        assertThat(item.get("length")).isNull();  // no end time: suggesting never asks YouTube

        String accept = "/api/v1/admin/submissions/" + id + "/accept";
        assertFieldError(post(accept, Map.of("title", "T"), admin), "length");
        // The admin watched it and set where it ends: computed from that.
        Res accepted = post(accept, Map.of("title", "T", "endSec", 20 * 60), admin);
        assertThat(lengthOf(((Number) accepted.get("clipId")).longValue())).isEqualTo("medium");
    }

    @Test
    void orTheAdminPicksItWhileAccepting() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        long id = post("/api/v1/submissions", Map.of("url", youtube(newVideoId()), "babId", bab,
                "reason", REASON), user).id();
        Res accepted = post("/api/v1/admin/submissions/" + id + "/accept", Map.of("title", "T", "length", "long"), admin);
        assertThat(lengthOf(((Number) accepted.get("clipId")).longValue())).isEqualTo("long");
    }

    @Test
    void aShortsSuggestionIsShortWithoutAskingAnyone() {
        String user = newUser();
        long bab = newBab(newAdmin(), true);
        Res sent = post("/api/v1/submissions", Map.of("url", "https://www.youtube.com/shorts/" + newVideoId(),
                "babId", bab, "reason", REASON), user);
        assertThat(sent.map()).containsEntry("length", "short");
    }
}
