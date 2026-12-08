package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import app.subul.application.submission.SubmissionService;

/** Suggestions from users, and the admin review that turns them into clips. */
@SuppressWarnings({"rawtypes", "unchecked"})
class SubmissionIT extends IntegrationTest {

    static final String REASON = "بيشرح الموضوع بطريقة قريبة للشباب";

    @Autowired
    SubmissionService submissions;

    // ---------- Sending ----------

    @Test
    void submitTakesTheStartFromTheLinkAndWaitsAWeek() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        String video = newVideoId();

        Res r = post("/api/v1/submissions", Map.of("url", "https://youtu.be/" + video + "?t=2m",
                "babId", bab, "reason", REASON), user);

        assertThat(r.status()).isEqualTo(201);
        assertThat(r.map()).containsEntry("status", "pending").containsEntry("startSec", 120)
                .containsEntry("babName", "Bab " + slugOf(bab)).doesNotContainKey("userId");
        String key = jdbc.sql("SELECT video_key FROM submissions WHERE id = :id").param("id", r.id())
                .query(String.class).single();
        assertThat(key).isEqualTo("youtube:" + video);
        Boolean aboutAWeek = jdbc.sql("""
                        SELECT expires_at BETWEEN now() + interval '6 days 23 hours' AND now() + interval '7 days 1 hour'
                        FROM submissions WHERE id = :id""")
                .param("id", r.id()).query(Boolean.class).single();
        assertThat(aboutAWeek).isTrue();
    }

    @Test
    void submitValidation() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        long hidden = newBab(admin, false);
        String url = youtube(newVideoId());

        assertThat(post("/api/v1/submissions", Map.of("url", "not a link", "babId", bab, "reason", REASON), user).status()).isEqualTo(400);
        assertThat(post("/api/v1/submissions", Map.of("url", url, "babId", hidden, "reason", REASON), user).status()).isEqualTo(400);
        assertThat(post("/api/v1/submissions", Map.of("url", url, "babId", 999999999L, "reason", REASON), user).status()).isEqualTo(400);
        assertThat(post("/api/v1/submissions", Map.of("url", url, "reason", REASON), user).status()).isEqualTo(400);
        assertThat(post("/api/v1/submissions", Map.of("url", url, "babId", bab, "reason", REASON, "startSec", 100,
                "endSec", 50), user).status()).isEqualTo(400);
        assertThat(post("/api/v1/submissions", Map.of("url", url, "babId", bab, "reason", REASON, "startSec", -5), user)
                .status()).isEqualTo(400);
    }

    @Test
    void theReasonIsOptional() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        Res none = post("/api/v1/submissions", Map.of("url", youtube(newVideoId()), "babId", bab), user);
        assertThat(none.status()).isEqualTo(201);
        assertThat(none.map()).containsEntry("reason", null);
        Res blank = post("/api/v1/submissions", Map.of("url", youtube(newVideoId()), "babId", bab, "reason", "   "), user);
        assertThat(blank.status()).isEqualTo(201);
        assertThat(blank.map()).containsEntry("reason", null);
        assertThat(post("/api/v1/submissions", Map.of("url", youtube(newVideoId()), "babId", bab, "reason", "short"), user)
                .map()).containsEntry("reason", "short");
    }

    @Test
    void validationErrorsNameTheBadField() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        Res res = post("/api/v1/submissions", Map.of("url", youtube(newVideoId()), "babId", bab, "reason", "x".repeat(1001)), user);
        assertThat(res.status()).isEqualTo(400);
        assertThat((Map) res.get("errors")).containsKey("reason");
        assertThat((String) res.get("detail")).startsWith("reason: ");
    }

    @Test
    void dailyLimitPerUser() {
        String admin = newAdmin(), user = newUser(), other = newUser();
        long bab = newBab(admin, true);
        for (int i = 0; i < 5; i++) {
            submit(user, youtube(newVideoId()), bab);
        }
        Res sixth = post("/api/v1/submissions", Map.of("url", youtube(newVideoId()), "babId", bab, "reason", REASON), user);
        assertThat(sixth.status()).isEqualTo(429);
        assertThat(submit(other, youtube(newVideoId()), bab)).isPositive();  // the limit is per person
    }

    @Test
    void mySubmissionsAreMineOnlyNewestFirstAndPaginated() {
        String admin = newAdmin(), me = newUser(), someoneElse = newUser();
        long bab = newBab(admin, true);
        long s1 = submit(me, youtube(newVideoId()), bab);
        long s2 = submit(me, youtube(newVideoId()), bab);
        long s3 = submit(me, youtube(newVideoId()), bab);
        submit(someoneElse, youtube(newVideoId()), bab);

        Res p1 = get("/api/v1/me/submissions?limit=2", me);
        assertThat(ids((List) p1.get("items"))).containsExactly(s3, s2);
        Res p2 = get("/api/v1/me/submissions?limit=2&cursor=" + p1.get("nextCursor"), me);
        assertThat(ids((List) p2.get("items"))).containsExactly(s1);
        assertThat(p2.get("nextCursor")).isNull();
    }

    // ---------- Review queue ----------

    @Test
    void queueGroupsTheSameVideoAcrossLinkFormsAndShowsExistingClips() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String video = newVideoId();
        long clip = newClip(admin, youtube(video), 0, bab);
        long a = submit(newUser(), "https://youtu.be/" + video, bab);
        long b = submit(newUser(), "https://m.youtube.com/watch?v=" + video + "&feature=share", bab);

        Map group = find(get("/api/v1/admin/submissions", admin).list(), "videoKey", "youtube:" + video);
        assertThat(group.get("count")).isEqualTo(2);
        assertThat(ids((List) group.get("items"))).containsExactlyInAnyOrder(a, b);
        List existing = (List) group.get("existingClips");
        assertThat(((Number) ((Map) existing.get(0)).get("clipId")).longValue()).isEqualTo(clip);
        Map item = (Map) ((List) group.get("items")).get(0);
        assertThat(item).containsKeys("userName", "reason", "babName", "expiresAt");
    }

    @Test
    void pendingCountGoesUpWithEachSuggestionAndDownWhenReviewed() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        int before = ((Number) get("/api/v1/admin/submissions/count", admin).get("pending")).intValue();

        long first = submit(newUser(), youtube(newVideoId()), bab);
        submit(newUser(), youtube(newVideoId()), bab);
        assertThat(((Number) get("/api/v1/admin/submissions/count", admin).get("pending")).intValue())
                .isEqualTo(before + 2);

        assertThat(post("/api/v1/admin/submissions/" + first + "/reject", Map.of(), admin).status()).isEqualTo(200);
        assertThat(((Number) get("/api/v1/admin/submissions/count", admin).get("pending")).intValue())
                .isEqualTo(before + 1);
    }

    @Test
    void queueStatusFilter() {
        String admin = newAdmin();
        assertThat(get("/api/v1/admin/submissions?status=accepted", admin).status()).isEqualTo(200);
        assertThat(get("/api/v1/admin/submissions?status=rejected", admin).status()).isEqualTo(200);
        assertThat(get("/api/v1/admin/submissions?status=expired", admin).status()).isEqualTo(200);
        assertThat(get("/api/v1/admin/submissions?status=done", admin).status()).isEqualTo(400);
    }

    // ---------- Accept ----------

    @Test
    void acceptAsANewClipUsesTheUsersTimesAndBab() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        String video = newVideoId();
        long id = submit(user, "https://youtu.be/" + video + "?t=90", bab);

        Res r = post("/api/v1/admin/submissions/" + id + "/accept", Map.of("title", "مقطع جديد", "endSec", 300,
                "note", "جزاك الله خيرا"), admin);

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.get("status")).isEqualTo("accepted");
        long clipId = ((Number) r.get("clipId")).longValue();
        Map clip = get("/api/v1/clips/" + clipId).map();
        assertThat(clip).containsEntry("startSec", 90).containsEntry("endSec", 300).containsEntry("title", "مقطع جديد");
        assertThat(ids((List) get("/api/v1/babs/" + slugOf(bab) + "/clips").get("items"))).containsExactly(clipId);

        Map mine = (Map) ((List) get("/api/v1/me/submissions", user).get("items")).get(0);
        assertThat(mine).containsEntry("status", "accepted").containsEntry("reviewNote", "جزاك الله خيرا");
        assertThat(((Number) mine.get("clipId")).longValue()).isEqualTo(clipId);
    }

    @Test
    void acceptOntoAnExistingClipAddsItToTheSuggestedBab() {
        String admin = newAdmin();
        long original = newBab(admin, true);
        long suggested = newBab(admin, true);
        String video = newVideoId();
        long clip = newClip(admin, youtube(video), 0, original);
        long id = submit(newUser(), "https://youtu.be/" + video, suggested);
        int clipsBefore = clipCount();

        Res r = post("/api/v1/admin/submissions/" + id + "/accept", Map.of("existingClipId", clip), admin);

        assertThat(r.status()).isEqualTo(200);
        assertThat(clipCount()).isEqualTo(clipsBefore);
        assertThat((List) get("/api/v1/admin/clips/" + clip, admin).get("babIds"))
                .containsExactlyInAnyOrder((int) original, (int) suggested);
    }

    @Test
    void aFailedAcceptChangesNothing() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long otherVideoClip = newClip(admin, youtube(newVideoId()), 0, bab);
        long id = submit(newUser(), youtube(newVideoId()), bab);
        int clipsBefore = clipCount();
        String url = "/api/v1/admin/submissions/" + id + "/accept";

        assertThat(post(url, Map.of(), admin).status()).isEqualTo(400);                                    // no title
        assertThat(post(url, Map.of("title", "T", "babIds", List.of(999999999L)), admin).status()).isEqualTo(400);
        assertThat(post(url, Map.of("existingClipId", otherVideoClip), admin).status()).isEqualTo(400);     // other video
        assertThat(post(url, Map.of("existingClipId", 999999999L), admin).status()).isEqualTo(404);
        assertThat(post(url, Map.of("title", "T", "sourceId", 999999999L), admin).status()).isEqualTo(400);

        assertThat(clipCount()).isEqualTo(clipsBefore);
        assertThat(statusOf(id)).isEqualTo("pending");
        assertThat(post(url, Map.of("title", "Now it works", "length", "long"), admin).status()).isEqualTo(200);
    }

    @Test
    void aSuggestionIsReviewedOnlyOnce() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long id = submit(newUser(), youtube(newVideoId()), bab);

        assertThat(post("/api/v1/admin/submissions/" + id + "/reject", Map.of("note", "مكرر"), admin).status()).isEqualTo(200);
        assertThat(post("/api/v1/admin/submissions/" + id + "/reject", null, admin).status()).isEqualTo(409);
        assertThat(post("/api/v1/admin/submissions/" + id + "/accept", Map.of("title", "T"), admin).status()).isEqualTo(409);
        assertThat(post("/api/v1/admin/submissions/999999999/reject", null, admin).status()).isEqualTo(404);
    }

    @Test
    void rejectWithoutABodyWorks() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        long id = submit(user, youtube(newVideoId()), bab);

        assertThat(post("/api/v1/admin/submissions/" + id + "/reject", null, admin).status()).isEqualTo(200);
        Map mine = (Map) ((List) get("/api/v1/me/submissions", user).get("items")).get(0);
        assertThat(mine).containsEntry("status", "rejected").containsEntry("reviewNote", null);
    }

    @Test
    void anAcceptedSuggestionsClipCanBeDeleted_theSuggestionStaysWithoutIt(/* doc 39 */) {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String user = newUser();
        long id = submit(user, youtube(newVideoId()), bab);
        long clip = ((Number) post("/api/v1/admin/submissions/" + id + "/accept", Map.of("title", "T", "length", "long"), admin)
                .get("clipId")).longValue();

        assertThat(delete("/api/v1/admin/clips/" + clip, admin).status()).isEqualTo(204);
        Map mine = find((List) get("/api/v1/me/submissions", user).get("items"), "id", (int) id);
        assertThat(mine).containsEntry("status", "accepted");
        assertThat(mine.get("clipId")).isNull();
    }

    // ---------- Expiry ----------

    @Test
    void overdueSuggestionsDisappearFromTheQueueAndCannotBeReviewed() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String video = newVideoId();
        long id = submit(newUser(), youtube(video), bab);
        jdbc.sql("UPDATE submissions SET expires_at = now() - interval '1 minute' WHERE id = :id").param("id", id).update();

        assertThat(find(get("/api/v1/admin/submissions", admin).list(), "videoKey", "youtube:" + video)).isNull();
        assertThat(post("/api/v1/admin/submissions/" + id + "/accept", Map.of("title", "T"), admin).status()).isEqualTo(409);

        assertThat(submissions.expireDue()).isGreaterThanOrEqualTo(1);
        assertThat(statusOf(id)).isEqualTo("expired");
        assertThat(find(get("/api/v1/admin/submissions?status=expired", admin).list(), "videoKey", "youtube:" + video))
                .isNotNull();
    }

    // ---------- helpers ----------

    private int clipCount() {
        return jdbc.sql("SELECT COUNT(*) FROM clips").query(Integer.class).single();
    }

    private String statusOf(long submissionId) {
        return jdbc.sql("SELECT status FROM submissions WHERE id = :id").param("id", submissionId)
                .query(String.class).single();
    }

    // ---------- Field errors and names (QA audit P0-1, P0-2, P1-4) ----------

    @Test
    void businessRuleErrorsNameTheBadFieldToo() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        long hidden = newBab(admin, false);
        String url = youtube(newVideoId());

        assertFieldError(post("/api/v1/submissions", Map.of("url", "not a link", "babId", bab, "reason", REASON), user), "url");
        assertFieldError(post("/api/v1/submissions", Map.of("url", url, "babId", hidden, "reason", REASON), user), "babId");
        assertFieldError(post("/api/v1/submissions", Map.of("url", url, "babId", bab, "reason", REASON,
                "startSec", 100, "endSec", 50), user), "endSec");
        assertFieldError(post("/api/v1/admin/clips", Map.of("length", "long", "url", url, "title", "T", "babIds", List.of()), admin), "babIds");
        assertFieldError(post("/api/v1/admin/clips", Map.of("length", "long", "url", "nope", "title", "T", "babIds", List.of(bab)), admin), "url");
        assertFieldError(get("/api/v1/me/submissions?cursor=not-a-cursor!!", user), "cursor");
    }

    @Test
    void aUserWithoutANameStillHasOneInMeAndInTheReviewQueue() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        long userId = ((Number) get("/api/v1/me", user).get("id")).longValue();
        jdbc.sql("UPDATE users SET display_name = NULL, email = NULL WHERE id = :id").param("id", userId).update();
        String video = newVideoId();
        long id = submit(user, youtube(video), bab);

        assertThat(get("/api/v1/me", user).get("displayName")).isEqualTo("مستخدم");
        Map group = find(get("/api/v1/admin/submissions", admin).list(), "videoKey", "youtube:" + video);
        Map item = (Map) ((List) group.get("items")).get(0);
        assertThat(((Number) item.get("id")).longValue()).isEqualTo(id);
        assertThat(item.get("userName")).isEqualTo("مستخدم");

        jdbc.sql("UPDATE users SET email = 'nour.h@example.com' WHERE id = :id").param("id", userId).update();
        assertThat(get("/api/v1/me", user).get("displayName")).isEqualTo("nour.h");
    }

    @Test
    void reviewErrorsNameTheBadField() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long otherVideoClip = newClip(admin, youtube(newVideoId()), 0, bab);
        long s = submit(newUser(), youtube(newVideoId()), bab);
        String accept = "/api/v1/admin/submissions/" + s + "/accept";

        assertFieldError(post(accept, Map.of("existingClipId", otherVideoClip), admin), "existingClipId");
        assertFieldError(post(accept, Map.of(), admin), "title");
        assertFieldError(post(accept, Map.of("title", "T", "babIds", List.of(999999999L)), admin), "babIds");
        assertFieldError(post(accept, Map.of("title", "T", "startSec", 50, "endSec", 10), admin), "endSec");
        // None of that touched the suggestion: it can still be accepted.
        assertThat(post(accept, Map.of("title", "T", "length", "long"), admin).status()).isEqualTo(200);
    }

    @Test
    void aHiddenBabCannotReceiveSuggestionsEvenIfItHadThemBefore() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        submit(newUser(), youtube(newVideoId()), bab);
        Res hide = put("/api/v1/admin/babs/" + bab, Map.of("slug", slugOf(bab), "name", "Hidden now",
                "sortOrder", 0, "published", false), admin);
        assertThat(hide.status()).as(hide.toString()).isEqualTo(200);

        assertFieldError(post("/api/v1/submissions", Map.of("url", youtube(newVideoId()), "babId", bab,
                "reason", REASON), newUser()), "babId");
    }
}
