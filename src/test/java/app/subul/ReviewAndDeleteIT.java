package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * NEXT-TASKS N14 (doc 39): deleting many abwab and clips at once; the review list newest first with pictures; one
 * suggestion opened for review; the user editing a pending suggestion, and the admin's decision refused when it was
 * taken on an older version.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
class ReviewAndDeleteIT extends IntegrationTest {

    Map body(long babId, String url, Integer start, Integer end, String reason) {
        Map<String, Object> b = new HashMap<>();
        b.put("url", url);
        b.put("babId", babId);
        b.put("startSec", start);
        b.put("endSec", end);
        b.put("reason", reason);
        return b;
    }

    static Map submission(Res r) {
        return (Map) r.get("submission");
    }

    // ---------- Deleting many ----------

    @Test
    void deletingSeveralAbwab_aDryRunFirst_thenForReal() {
        String admin = newAdmin();
        long a = newBab(admin, false);
        long b = newBab(admin, false);
        long keep = newBab(admin, false);
        newClip(admin, youtube(newVideoId()), 0, a);
        newClip(admin, youtube(newVideoId()), 0, a, b);      // only in a and b: goes
        long shared = newClip(admin, youtube(newVideoId()), 0, b, keep);  // also in keep: stays

        Res dry = post("/api/v1/admin/babs/delete", Map.of("ids", List.of(a, b), "dryRun", true), admin);
        assertThat(dry.status()).as(dry.toString()).isEqualTo(200);
        assertThat(dry.map()).containsEntry("babs", 2).containsEntry("clips", 2);
        assertThat(get("/api/v1/admin/babs/" + a, admin).status()).isEqualTo(200);

        Res done = post("/api/v1/admin/babs/delete", Map.of("ids", List.of(a, b)), admin);
        assertThat(done.map()).containsEntry("babs", 2).containsEntry("clips", 2);
        assertThat(get("/api/v1/admin/babs/" + a, admin).status()).isEqualTo(404);
        assertThat(get("/api/v1/admin/babs/" + b, admin).status()).isEqualTo(404);
        assertThat((List) get("/api/v1/admin/clips/" + shared, admin).get("babIds")).containsExactly((int) keep);

        assertThat(post("/api/v1/admin/babs/delete", Map.of("ids", List.of(keep, 999999999L)), admin).status()).isEqualTo(404);
        assertThat(get("/api/v1/admin/babs/" + keep, admin).status()).as("all or nothing").isEqualTo(200);
        assertThat(post("/api/v1/admin/babs/delete", Map.of("ids", List.of()), admin).status()).isEqualTo(400);
        assertThat(post("/api/v1/admin/babs/delete", Map.of("ids", List.of(keep)), newUser()).status()).isEqualTo(403);
    }

    @Test
    void deletingSeveralClips_allOrNothing() {
        String admin = newAdmin();
        long bab = newBab(admin, false);
        long one = newClip(admin, youtube(newVideoId()), 0, bab);
        long two = newClip(admin, youtube(newVideoId()), 0, bab);
        long three = newClip(admin, youtube(newVideoId()), 0, bab);

        assertThat(post("/api/v1/admin/clips/delete", Map.of("ids", List.of(one, 999999999L)), admin).status()).isEqualTo(404);
        assertThat(get("/api/v1/admin/clips/" + one, admin).status()).isEqualTo(200);

        Res done = post("/api/v1/admin/clips/delete", Map.of("ids", List.of(one, two)), admin);
        assertThat(done.map()).containsEntry("clips", 2);
        List<Object> left = (List) get("/api/v1/admin/babs/" + bab + "/clips", admin).body();
        assertThat(ids(left.stream().map(r -> ((Map) r).get("clip")).toList())).containsExactly(three);
    }

    // ---------- The review list and one suggestion ----------

    @Test
    void theReviewList_isNewestFirst_oneRowEach_withPicturesAndHowManyShareTheLink() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String video = newVideoId();
        long first = submit(newUser(), youtube(video), bab);
        long second = submit(newUser(), "https://www.youtube.com/watch?v=" + video, bab);
        long third = submit(newUser(), youtube(newVideoId()), bab);

        List<Map> rows = (List) get("/api/v1/admin/submissions/list", admin).body();
        List<Long> order = rows.stream().map(r -> ((Number) ((Map) r.get("submission")).get("id")).longValue())
                .filter(id -> id == first || id == second || id == third).toList();
        assertThat(order).containsExactly(third, second, first);
        Map secondRow = rows.stream().filter(r -> ((Number) ((Map) r.get("submission")).get("id")).longValue() == second)
                .findFirst().orElseThrow();
        assertThat(secondRow).containsEntry("sameLinkCount", 2);
        assertThat((String) secondRow.get("picture")).isEqualTo("https://i.ytimg.com/vi/" + video + "/hqdefault.jpg");

        Res item = get("/api/v1/admin/submissions/" + second, admin);
        assertThat(item.status()).isEqualTo(200);
        assertThat(item.map()).containsEntry("sameLinkCount", 2).containsKey("existingClips");
        assertThat(submission(item)).containsEntry("version", 1);
        assertThat(get("/api/v1/admin/submissions/999999999", admin).status()).isEqualTo(404);
        assertThat(get("/api/v1/admin/submissions/list", newUser()).status()).isEqualTo(403);
    }

    // ---------- The user edits; the admin's decision checks the version ----------

    @Test
    void aUserEditsTheirPendingSuggestion_andAnAdminWhoOpenedTheOldOneIsStopped() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long other = newBab(admin, true);
        String user = newUser();
        long id = submit(user, youtube(newVideoId()), bab);
        Map opened = submission(get("/api/v1/admin/submissions/" + id, admin));
        String expires = (String) opened.get("expiresAt");

        String newLink = youtube(newVideoId());
        Res edited = put("/api/v1/me/submissions/" + id, body(other, newLink, 60, 120, "أوضح الآن"), user);
        assertThat(edited.status()).as(edited.toString()).isEqualTo(200);
        assertThat(edited.map()).containsEntry("version", 2).containsEntry("babId", (int) other)
                .containsEntry("startSec", 60).containsEntry("reason", "أوضح الآن");
        assertThat(edited.get("editedAt")).isNotNull();
        assertThat(edited.get("expiresAt")).as("the review window keeps its end").isEqualTo(expires);

        // The admin decides on version 1: refused, told to look again.
        Res stale = post("/api/v1/admin/submissions/" + id + "/accept",
                Map.of("title", "T", "length", "short", "version", 1), admin);
        assertThat(stale.status()).isEqualTo(409);
        assertThat((Map) stale.get("errors")).containsKey("version");
        Res staleReject = post("/api/v1/admin/submissions/" + id + "/reject", Map.of("version", 1), admin);
        assertThat(staleReject.status()).isEqualTo(409);

        // Opened again: version 2 with the changes; deciding on it works.
        Map now = submission(get("/api/v1/admin/submissions/" + id, admin));
        assertThat(now).containsEntry("version", 2).containsEntry("url", newLink.replace("youtu.be/", "youtu.be/"));
        Res accepted = post("/api/v1/admin/submissions/" + id + "/accept",
                Map.of("title", "T", "length", "short", "version", 2), admin);
        assertThat(accepted.status()).as(accepted.toString()).isEqualTo(200);

        // Decided: no more edits.
        assertThat(put("/api/v1/me/submissions/" + id, body(bab, newLink, null, null, null), user).status()).isEqualTo(409);
    }

    @Test
    void onlyTheOwner_onlyValidChanges() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String user = newUser();
        long id = submit(user, youtube(newVideoId()), bab);

        assertThat(put("/api/v1/me/submissions/" + id, body(bab, youtube(newVideoId()), null, null, null), newUser())
                .status()).as("someone else's").isEqualTo(404);
        assertThat(put("/api/v1/me/submissions/" + id, body(bab, youtube(newVideoId()), null, null, null), null)
                .status()).isEqualTo(401);
        assertFieldError(put("/api/v1/me/submissions/" + id, body(bab, "not a link", null, null, null), user), "url");
        assertFieldError(put("/api/v1/me/submissions/" + id, body(bab, youtube(newVideoId()), 90, 30, null), user), "endSec");
        assertFieldError(put("/api/v1/me/submissions/" + id, body(999999999L, youtube(newVideoId()), null, null, null), user), "babId");
        assertThat(submission(get("/api/v1/admin/submissions/" + id, admin))).as("nothing changed").containsEntry("version", 1);
    }
}
