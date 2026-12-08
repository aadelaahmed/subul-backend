package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Curating content: abwab, sources, videos, clips and their order. */
@SuppressWarnings({"rawtypes", "unchecked"})
class AdminApiIT extends IntegrationTest {

    // ---------- Abwab ----------

    @Test
    void createBabDefaultsToUnpublishedAtTheTop() {
        String admin = newAdmin();
        String slug = unique("defaults");
        Res created = post("/api/v1/admin/babs", Map.of("slug", slug, "name", "  الصبر  "), admin);

        assertThat(created.status()).isEqualTo(201);
        assertThat(created.get("published")).isEqualTo(false);
        assertThat(created.get("sortOrder")).isEqualTo(0);
        assertThat(created.get("name")).isEqualTo("الصبر");
        assertThat(get("/api/v1/admin/babs/" + created.id(), admin).get("slug")).isEqualTo(slug);
    }

    @Test
    void babValidationAndConflicts() {
        String admin = newAdmin();
        String slug = unique("taken");
        newBab(admin, slug, false, 0);

        assertThat(post("/api/v1/admin/babs", Map.of("slug", slug, "name", "Dup"), admin).status()).isEqualTo(409);
        assertThat(post("/api/v1/admin/babs", Map.of("slug", "Not A Slug", "name", "X"), admin).status()).isEqualTo(400);
        assertThat(post("/api/v1/admin/babs", Map.of("slug", "double--dash", "name", "X"), admin).status()).isEqualTo(400);
        assertThat(post("/api/v1/admin/babs", Map.of("slug", unique("ok"), "name", " "), admin).status()).isEqualTo(400);
        assertThat(post("/api/v1/admin/babs", Map.of("name", "No slug"), admin).status()).isEqualTo(400);
    }

    @Test
    void putReplacesEveryFieldAndRequiresThem() {
        String admin = newAdmin();
        long bab = newBab(admin, false);
        String slug = slugOf(bab);

        // Leaving out published or sortOrder must not silently reset them.
        assertThat(put("/api/v1/admin/babs/" + bab, Map.of("slug", slug, "name", "N", "sortOrder", 1), admin).status())
                .isEqualTo(400);
        assertThat(put("/api/v1/admin/babs/" + bab, Map.of("slug", slug, "name", "N", "published", true), admin).status())
                .isEqualTo(400);

        Res ok = put("/api/v1/admin/babs/" + bab, Map.of("slug", slug, "name", "New name", "description", "d",
                "sortOrder", 7, "published", true), admin);
        assertThat(ok.status()).isEqualTo(200);
        assertThat(ok.map()).containsEntry("name", "New name").containsEntry("sortOrder", 7).containsEntry("published", true);

        assertThat(put("/api/v1/admin/babs/999999999", Map.of("slug", unique("x"), "name", "N", "sortOrder", 1,
                "published", true), admin).status()).isEqualTo(404);
        assertThat(get("/api/v1/admin/babs/999999999", admin).status()).isEqualTo(404);
    }

    @Test
    void deletingABab() {
        String admin = newAdmin();
        long unused = newBab(admin, false);
        assertThat(delete("/api/v1/admin/babs/" + unused, admin).status()).isEqualTo(204);
        assertThat(delete("/api/v1/admin/babs/" + unused, admin).status()).isEqualTo(404);

        // A bab suggestions were sent for can go too (doc 39): the suggestion keeps the bab's name.
        long withSuggestion = newBab(admin, true);
        String user = newUser();
        long suggestion = submit(user, youtube(newVideoId()), withSuggestion);
        String name = (String) get("/api/v1/admin/babs/" + withSuggestion, admin).get("name");
        assertThat(delete("/api/v1/admin/babs/" + withSuggestion, admin).status()).isEqualTo(204);
        Map mine = find((List) get("/api/v1/me/submissions", user).get("items"), "id", (int) suggestion);
        assertThat(mine).containsEntry("babName", name);
        assertThat(mine.get("babId")).isNull();
    }

    @Test
    void deletingABabTakesItsClipsOutOfItButKeepsTheClips() {
        String admin = newAdmin();
        long doomed = newBab(admin, false);
        long other = newBab(admin, false);
        long clip = newClip(admin, youtube(newVideoId()), 0, doomed, other);

        assertThat(delete("/api/v1/admin/babs/" + doomed, admin).status()).isEqualTo(204);
        assertThat((List) get("/api/v1/admin/clips/" + clip, admin).get("babIds")).containsExactly((int) other);
    }

    // ---------- Ordering ----------

    @Test
    void reorderClipsInABab() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long a = newClip(admin, youtube(newVideoId()), 0, bab);
        long b = newClip(admin, youtube(newVideoId()), 0, bab);
        long c = newClip(admin, youtube(newVideoId()), 0, bab);
        String url = "/api/v1/admin/babs/" + bab + "/clips/order";

        Res ok = put(url, Map.of("clipIds", List.of(c, a, b)), admin);
        assertThat(ok.status()).isEqualTo(200);
        assertThat(ids((List) get("/api/v1/babs/" + slugOf(bab) + "/clips").get("items"))).containsExactly(c, a, b);
        assertThat(adminClipIds(bab, admin)).containsExactly(c, a, b);

        assertThat(put(url, Map.of("clipIds", List.of(c, a)), admin).status()).isEqualTo(400);
        assertThat(put(url, Map.of("clipIds", List.of(c, a, b, b)), admin).status()).isEqualTo(400);
        assertThat(put(url, Map.of("clipIds", List.of(c, a, 999999999L)), admin).status()).isEqualTo(400);
        assertThat(put(url, Map.of(), admin).status()).isEqualTo(400);
        assertThat(put("/api/v1/admin/babs/999999999/clips/order", Map.of("clipIds", List.of()), admin).status())
                .isEqualTo(404);
    }

    // ---------- Sources ----------

    @Test
    void sourceCrudAndValidation() {
        String admin = newAdmin();
        Res created = post("/api/v1/admin/sources", Map.of("name", "بودكاست وعي",
                "url", "https://www.youtube.com/@waey", "imageUrl", "https://example.com/logo.png"), admin);
        assertThat(created.status()).isEqualTo(201);
        long id = created.id();

        assertThat(put("/api/v1/admin/sources/" + id, Map.of("name", "Wa'y"), admin).get("url")).isNull();
        assertThat(post("/api/v1/admin/sources", Map.of("name", "X", "url", "javascript:alert(1)"), admin).status())
                .isEqualTo(400);
        assertThat(post("/api/v1/admin/sources", Map.of("name", " "), admin).status()).isEqualTo(400);
        assertThat(put("/api/v1/admin/sources/999999999", Map.of("name", "X"), admin).status()).isEqualTo(404);
        assertThat(delete("/api/v1/admin/sources/999999999", admin).status()).isEqualTo(404);
    }

    @Test
    void deletingASourceKeepsItsVideosAndClips() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long source = newSource(admin);
        String video = newVideoId();
        post("/api/v1/admin/videos/resolve", Map.of("url", youtube(video), "sourceId", source), admin);
        long clip = newClip(admin, youtube(video), 0, bab);

        assertThat(delete("/api/v1/admin/sources/" + source, admin).status()).isEqualTo(204);
        Res after = get("/api/v1/clips/" + clip);
        assertThat(after.status()).isEqualTo(200);
        assertThat(after.get("source")).isNull();
    }

    // ---------- Videos ----------

    @Test
    void resolveFindsOrCreatesOneRowPerVideo() {
        String admin = newAdmin();
        String video = newVideoId();
        Res first = post("/api/v1/admin/videos/resolve", Map.of("url", "https://youtu.be/" + video + "?t=1m30s"), admin);
        Res again = post("/api/v1/admin/videos/resolve", Map.of("url", "https://m.youtube.com/watch?v=" + video), admin);

        assertThat(first.status()).isEqualTo(200);
        assertThat(first.get("startSecInLink")).isEqualTo(90);
        Map v1 = (Map) first.get("video"), v2 = (Map) again.get("video");
        assertThat(v1.get("id")).isEqualTo(v2.get("id"));
        assertThat(v1.get("externalId")).isEqualTo(video);
        assertThat(v1.get("title")).isNull();  // no YouTube key in tests

        assertThat(post("/api/v1/admin/videos/resolve", Map.of("url", "not a link"), admin).status()).isEqualTo(400);
        assertThat(post("/api/v1/admin/videos/resolve", Map.of("url", youtube(video), "sourceId", 999999999L), admin)
                .status()).isEqualTo(400);
    }

    // ---------- Clips ----------

    @Test
    void createClipFromALinkOrAnExistingVideo() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String video = newVideoId();

        Res fromLink = post("/api/v1/admin/clips", Map.of("length", "long", "url", youtube(video), "title", "  أول مقطع ",
                "babIds", List.of(bab)), admin);
        assertThat(fromLink.status()).isEqualTo(201);
        Map clip = (Map) fromLink.get("clip");
        assertThat(clip.get("title")).isEqualTo("أول مقطع");
        assertThat(clip.get("startSec")).isEqualTo(0);          // defaults
        assertThat(fromLink.get("published")).isEqualTo(true);
        assertThat((List) fromLink.get("babIds")).containsExactly((int) bab);

        long videoId = ((Number) ((Map) clip.get("video")).get("id")).longValue();
        Res fromVideo = post("/api/v1/admin/clips", Map.of("length", "long", "videoId", videoId, "startSec", 120, "endSec", 240,
                "title", "Second", "published", false, "babIds", List.of(bab)), admin);
        assertThat(fromVideo.status()).isEqualTo(201);
        assertThat(fromVideo.get("published")).isEqualTo(false);

        // A time in the link is the start, unless startSec says otherwise.
        Res timed = post("/api/v1/admin/clips", Map.of("length", "long", "url", youtube(newVideoId()) + "&t=75", "title", "Timed",
                "babIds", List.of(bab)), admin);
        assertThat(((Map) timed.get("clip")).get("startSec")).isEqualTo(75);
        Res overridden = post("/api/v1/admin/clips", Map.of("length", "long", "url", youtube(newVideoId()) + "&t=75", "startSec", 5,
                "title", "Overridden", "babIds", List.of(bab)), admin);
        assertThat(((Map) overridden.get("clip")).get("startSec")).isEqualTo(5);
    }

    @Test
    void clipValidation() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String url = youtube(newVideoId());
        Map<String, Object> ok = Map.of("url", url, "title", "T", "length", "long", "babIds", List.of(bab));

        assertThat(post("/api/v1/admin/clips", with(ok, "videoId", 1), admin).status()).isEqualTo(400);   // both
        assertThat(post("/api/v1/admin/clips", without(ok, "url"), admin).status()).isEqualTo(400);       // neither
        assertThat(post("/api/v1/admin/clips", with(ok, "babIds", List.of()), admin).status()).isEqualTo(400);
        assertThat(post("/api/v1/admin/clips", with(ok, "babIds", List.of(999999999L)), admin).status()).isEqualTo(400);
        assertThat(post("/api/v1/admin/clips", with(ok, "startSec", -1), admin).status()).isEqualTo(400);
        assertThat(post("/api/v1/admin/clips", with(with(ok, "startSec", 50), "endSec", 40), admin).status()).isEqualTo(400);
        assertThat(post("/api/v1/admin/clips", with(ok, "title", " "), admin).status()).isEqualTo(400);
        assertThat(post("/api/v1/admin/clips", with(ok, "url", "not a link"), admin).status()).isEqualTo(400);
        assertThat(post("/api/v1/admin/clips", with(ok, "sourceId", 999999999L), admin).status()).isEqualTo(400);
        assertThat(post("/api/v1/admin/clips", with(without(ok, "url"), "videoId", 999999999L), admin).status())
                .isEqualTo(404);
    }

    @Test
    void updateReplacesFieldsAndAbwabButKeepsOrderWhereItStays() {
        String admin = newAdmin();
        long keep = newBab(admin, true);
        long drop = newBab(admin, true);
        long add = newBab(admin, true);
        long first = newClip(admin, youtube(newVideoId()), 0, keep);
        long moving = newClip(admin, youtube(newVideoId()), 0, keep, drop);
        long last = newClip(admin, youtube(newVideoId()), 0, keep);

        Res r = put("/api/v1/admin/clips/" + moving, Map.of("startSec", 10, "endSec", 20, "title", "Edited",
                "summary", "s", "published", true, "babIds", List.of(keep, add)), admin);

        assertThat(r.status()).isEqualTo(200);
        assertThat((List) r.get("babIds")).containsExactlyInAnyOrder((int) keep, (int) add);
        assertThat(ids((List) get("/api/v1/babs/" + slugOf(keep) + "/clips").get("items"))).containsExactly(first, moving, last);
        assertThat((List) get("/api/v1/babs/" + slugOf(drop) + "/clips").get("items")).isEmpty();
        assertThat(ids((List) get("/api/v1/babs/" + slugOf(add) + "/clips").get("items"))).containsExactly(moving);
        Map clip = (Map) r.get("clip");
        assertThat(clip).containsEntry("title", "Edited").containsEntry("startSec", 10).containsEntry("endSec", 20);
    }

    @Test
    void updateRequiresEveryField() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long clip = newClip(admin, youtube(newVideoId()), 0, bab);
        String url = "/api/v1/admin/clips/" + clip;

        assertThat(put(url, Map.of("startSec", 0, "title", "T", "babIds", List.of(bab)), admin).status()).isEqualTo(400);
        assertThat(put(url, Map.of("title", "T", "published", true, "babIds", List.of(bab)), admin).status()).isEqualTo(400);
        assertThat(put(url, Map.of("startSec", 0, "title", "T", "published", true), admin).status()).isEqualTo(400);
        assertThat(put("/api/v1/admin/clips/999999999", Map.of("startSec", 0, "title", "T", "published", true,
                "babIds", List.of(bab)), admin).status()).isEqualTo(404);
    }

    @Test
    void deleteAClip() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long clip = newClip(admin, youtube(newVideoId()), 0, bab);

        assertThat(delete("/api/v1/admin/clips/" + clip, admin).status()).isEqualTo(204);
        assertThat(get("/api/v1/admin/clips/" + clip, admin).status()).isEqualTo(404);
        assertThat(delete("/api/v1/admin/clips/" + clip, admin).status()).isEqualTo(404);
        assertThat((List) get("/api/v1/babs/" + slugOf(bab) + "/clips").get("items")).isEmpty();
    }

    @Test
    void adminListsIncludeUnpublishedContent() {
        String admin = newAdmin();
        long hidden = newBab(admin, false);
        long clip = newClip(admin, youtube(newVideoId()), 0, hidden);

        assertThat(ids(get("/api/v1/admin/babs", admin).list())).contains(hidden);
        assertThat(adminClipIds(hidden, admin)).containsExactly(clip);
        assertThat(get("/api/v1/admin/babs/999999999/clips", admin).status()).isEqualTo(404);
    }

    @Test
    void hidingAClipTakesItOutOfTheAppAndShowingItPutsItBackInItsPlace() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long first = newClip(admin, youtube(newVideoId()), 0, bab);
        long middle = newClip(admin, youtube(newVideoId()), 0, bab);
        long last = newClip(admin, youtube(newVideoId()), 0, bab);
        String url = "/api/v1/admin/clips/" + middle + "/published";

        Res hidden = put(url, Map.of("published", false), admin);

        assertThat(hidden.status()).isEqualTo(200);
        assertThat(hidden.map()).containsEntry("published", false);
        assertThat((List) hidden.get("babIds")).containsExactly((int) bab);
        Res page = get("/api/v1/babs/" + slugOf(bab) + "/clips");
        assertThat(ids((List) page.get("items"))).containsExactly(first, last);
        assertThat(((Map) page.get("bab")).get("clipCount")).isEqualTo(2);
        assertThat(get("/api/v1/clips/" + middle).status()).isEqualTo(404);
        assertThat(adminClipIds(bab, admin)).containsExactly(first, middle, last);  // the admin still sees it
        assertThat(put(url, Map.of("published", false), admin).status()).isEqualTo(200);  // hiding twice is fine

        Res shown = put(url, Map.of("published", true), admin);

        assertThat(shown.map()).containsEntry("published", true);
        assertThat(ids((List) get("/api/v1/babs/" + slugOf(bab) + "/clips").get("items"))).containsExactly(first, middle, last);
        assertThat(get("/api/v1/clips/" + middle).status()).isEqualTo(200);
    }

    @Test
    void theShowHideSwitchValidatesItsInput() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long clip = newClip(admin, youtube(newVideoId()), 0, bab);

        assertFieldError(put("/api/v1/admin/clips/" + clip + "/published", Map.of(), admin), "published");
        assertThat(put("/api/v1/admin/clips/999999999/published", Map.of("published", false), admin).status())
                .isEqualTo(404);
    }

    // ---------- helpers ----------

    private List<Long> adminClipIds(long bab, String admin) {
        List items = get("/api/v1/admin/babs/" + bab + "/clips", admin).list();
        return items.stream().map(i -> ((Number) ((Map) ((Map) i).get("clip")).get("id")).longValue()).toList();
    }

    private static Map<String, Object> with(Map<String, Object> base, String key, Object value) {
        Map<String, Object> copy = new HashMap<>(base);
        copy.put(key, value);
        return copy;
    }

    private static Map<String, Object> without(Map<String, Object> base, String key) {
        Map<String, Object> copy = new HashMap<>(base);
        copy.remove(key);
        return copy;
    }

    @Test
    void adminFormErrorsNameTheBadField() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long a = newClip(admin, youtube(newVideoId()), 0, bab);
        String video = youtube(newVideoId());

        assertFieldError(put("/api/v1/admin/babs/" + bab + "/clips/order", Map.of("clipIds", List.of(a, a)), admin),
                "clipIds");
        assertFieldError(post("/api/v1/admin/videos/resolve", Map.of("url", video, "sourceId", 999999999L), admin),
                "sourceId");
        assertFieldError(post("/api/v1/admin/videos/resolve", Map.of("url", "not a link"), admin), "url");
        assertFieldError(post("/api/v1/admin/clips", Map.of("length", "long", "url", video, "videoId", 1, "title", "T",
                "babIds", List.of(bab)), admin), "url");
        assertFieldError(post("/api/v1/admin/clips", Map.of("length", "long", "url", video, "title", " ", "babIds", List.of(bab)), admin),
                "title");
        assertFieldError(post("/api/v1/admin/babs", Map.of("slug", "Not A Slug", "name", "X"), admin), "slug");
        // A conflict is about existing data, not a field: 409 without an errors map.
        Res duplicate = post("/api/v1/admin/babs", Map.of("slug", slugOf(bab), "name", "Again"), admin);
        assertThat(duplicate.status()).isEqualTo(409);
        assertThat(duplicate.map()).doesNotContainKey("errors");
    }

    @Test
    void deletingABab_deletesTheClipsOnlyInIt(/* Adel, 8 Dec 2026: doc 39 */) {
        String admin = newAdmin();
        long withClip = newBab(admin, true);
        long onlyHere = newClip(admin, youtube(newVideoId()), 0, withClip);
        long other = newBab(admin, true);
        long shared = newClip(admin, youtube(newVideoId()), 0, withClip, other);

        assertThat(delete("/api/v1/admin/babs/" + withClip, admin).status()).isEqualTo(204);
        assertThat(get("/api/v1/admin/babs/" + withClip, admin).status()).isEqualTo(404);
        assertThat(get("/api/v1/admin/clips/" + onlyHere, admin).status()).isEqualTo(404);
        assertThat((List) get("/api/v1/admin/clips/" + shared, admin).get("babIds")).containsExactly((int) other);
    }
}
